package app.aero.data

import app.aero.data.db.DayDao
import app.aero.util.Format
import java.time.Instant
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/** Small, plain-language readings of the forecast. */
object Insights {

    /** One short advice line: umbrella, mask, sunscreen, heat, wind. At most two parts. */
    fun advice(pw: PlaceWeather, s: AppSettings, now: Long = System.currentTimeMillis()): String {
        val f = pw.forecast
        val parts = mutableListOf<String>()
        val next = f.upcoming(now, 14)
        val wetNow = WeatherCode.isWet(f.current.code) || f.current.precip > 0.1
        val firstWet = next.firstOrNull { it.pop >= 50 || it.precip >= 0.4 || WeatherCode.isWet(it.code) && it.pop >= 35 }
        when {
            wetNow -> parts += "Umbrella — it's raining"
            firstWet != null -> {
                val mins = (firstWet.time - now) / 60_000
                parts += if (mins <= 60) "Umbrella — rain within the hour" else "Umbrella after ${Format.hour(firstWet.time, f.zone, s)}"
            }
        }
        val aqi = pw.air?.usAqi
        if (aqi != null && aqi > 150) parts += "Mask today · AQI $aqi"
        else if (aqi != null && aqi > 100 && parts.size < 2) parts += "Sensitive? Mask up · AQI $aqi"
        val uv = next.filter { it.isDay }.maxOfOrNull { it.uv } ?: 0.0
        if (uv >= 8 && parts.size < 2) parts += "Sunscreen · UV ${uv.roundToInt()}"
        val feels = maxOf(f.current.feels, f.today(now)?.feelsMax ?: f.current.feels)
        if (feels >= 40 && parts.size < 2) parts += "Very hot — drink water"
        val gust = next.take(8).maxOfOrNull { it.gust } ?: 0.0
        if (gust >= 50 && parts.size < 2) parts += "Windy · gusts ${Format.wind(gust, s)}"
        if (f.current.temp <= 8 && parts.size < 2) parts += "Wrap up warm"
        if (parts.isEmpty()) {
            parts += if (next.none { it.pop >= 30 }) "Dry for the next 12 hours" else "Small chance of a shower"
        }
        return parts.take(2).joinToString("  ·  ")
    }

    /** "Feels like" in words. */
    fun feelsLine(c: Current): String {
        val t = c.feels
        val humid = c.humidity >= 70 && t >= 26
        return when {
            t >= 40 -> "Scorching${if (humid) " and sticky" else ""}"
            t >= 34 -> if (humid) "Hot and sweaty" else "Hot"
            t >= 28 -> if (humid) "Warm and humid" else "Warm"
            t >= 20 -> "Pleasant"
            t >= 13 -> "A little cool"
            t >= 5 -> "Chilly"
            else -> "Cold"
        }
    }

    // ---------- Rain in the next two hours ----------

    data class Nowcast(val headline: String, val slots: List<Slot>, val anyRain: Boolean)

    fun nowcast(pw: PlaceWeather, s: AppSettings, now: Long = System.currentTimeMillis()): Nowcast {
        val f = pw.forecast
        val slots = f.upcomingSlots(now)
        val wet = slots.map { it.precip >= 0.1 }
        if (slots.isEmpty() || wet.none { it }) {
            val hourPop = f.upcoming(now, 2).maxOfOrNull { it.pop } ?: 0
            return Nowcast(
                if (hourPop >= 40) "Showers possible in the next 2 hours ($hourPop%)" else "No rain expected in the next 2 hours",
                slots, false,
            )
        }
        val first = wet.indexOfFirst { it }
        val headline = if (first == 0) {
            val stop = wet.indexOfFirst { !it }
            val heavy = slots.takeWhile { it.precip >= 0.1 }.maxOf { it.precip } >= 2.0
            val kind = if (heavy) "Heavy rain" else "Rain"
            if (stop < 0) "$kind for the next 2 hours"
            else "$kind easing by ${Format.time(slots[stop].time, f.zone, s)}"
        } else {
            val mins = ((slots[first].time - now) / 60_000L).coerceAtLeast(5)
            val rounded = ((mins + 4) / 5) * 5
            "Rain starting in ~$rounded min"
        }
        return Nowcast(headline, slots, true)
    }

    // ---------- Diary line on the main screen (only when interesting) ----------

    suspend fun diaryLine(pw: PlaceWeather, place: Place, days: DayDao, s: AppSettings): String? {
        val today = pw.forecast.today() ?: return null
        val lastYear = days.get(place.diaryKey, today.date.minusYears(1).toEpochDay())
        if (lastYear != null) {
            val diff = Format.tempDelta(today.max - lastYear.high, s)
            if (abs(diff) >= 2) return "${abs(diff)}° ${if (diff > 0) "warmer" else "cooler"} than this day last year"
        }
        val yearStart = LocalDate.of(today.date.year, 1, 1)
        if (today.date.dayOfYear > 30) {
            val year = days.rangeOnce(place.diaryKey, yearStart.toEpochDay(), today.date.minusDays(1).toEpochDay())
            if (year.size > 20) {
                if (today.max > year.maxOf { it.high } + 0.2) return "Hottest day of the year so far"
                if (today.min < year.minOf { it.low } - 0.2) return "Coldest night of the year so far"
            }
        }
        val monthStart = today.date.withDayOfMonth(1)
        if (today.date.dayOfMonth >= 10) {
            val month = days.rangeOnce(place.diaryKey, monthStart.toEpochDay(), today.date.toEpochDay())
            if (month.size >= 8 && month.all { it.rain < 0.2 }) return "Not a drop of rain this month"
        }
        return null
    }

    // ---------- Aero alerts (made from the forecast; not official warnings) ----------

    data class Alert(val key: String, val title: String, val text: String)

    fun alerts(pw: PlaceWeather, place: Place, s: AppSettings, now: Long = System.currentTimeMillis()): List<Alert> {
        val f = pw.forecast
        val out = mutableListOf<Alert>()
        val today = f.today(now)
        val next12 = f.upcoming(now, 12)
        if (today != null && (today.precip >= 25 || next12.any { it.precip >= 8 })) {
            out += Alert("heavy", "Heavy rain likely in ${place.name}", "Up to ${Format.rain(today.precip, s)} today. Roads may waterlog — plan ahead.")
        }
        val thunder = f.upcoming(now, 6).firstOrNull { WeatherCode.sky(it.code) == Sky.Thunder && it.pop >= 40 }
        val gust = next12.maxOfOrNull { it.gust } ?: 0.0
        if (thunder != null || gust >= 65) {
            out += Alert(
                "storm",
                if (thunder != null) "Thunderstorm around ${Format.hour(thunder.time, f.zone, s)}" else "Strong winds ahead",
                if (gust >= 50) "Gusts up to ${Format.wind(gust, s)}. Secure loose things outside." else "Stay indoors during lightning.",
            )
        }
        if (today != null && today.feelsMax >= 41) {
            out += Alert("heat", "Extreme heat today", "Feels like ${Format.temp(today.feelsMax, s)}. Avoid the midday sun and drink water.")
        }
        val aqi = pw.air?.usAqi
        if (aqi != null && aqi > 150) {
            out += Alert("air", "Unhealthy air · AQI $aqi", AirQuality.band(aqi).advice)
        }
        return out
    }
}

/** Moon phase, worked out locally. */
object Moon {
    private const val SYNODIC = 29.530588853
    private const val KNOWN_NEW_MOON = 947182440000L // 2000-01-06 18:14 UTC

    data class Phase(val name: String, val illumination: Int, val age: Double)

    fun phase(ms: Long = System.currentTimeMillis()): Phase {
        val days = (ms - KNOWN_NEW_MOON) / 86_400_000.0
        val age = ((days % SYNODIC) + SYNODIC) % SYNODIC
        val frac = age / SYNODIC
        val illum = ((1 - cos(2 * PI * frac)) / 2 * 100).roundToInt()
        val name = when (floor(frac * 8 + 0.5).toInt() % 8) {
            0 -> "New moon"
            1 -> "Waxing crescent"
            2 -> "First quarter"
            3 -> "Waxing gibbous"
            4 -> "Full moon"
            5 -> "Waning gibbous"
            6 -> "Last quarter"
            else -> "Waning crescent"
        }
        return Phase(name, illum, age)
    }

    fun nextFull(ms: Long = System.currentTimeMillis()): Long {
        val age = phase(ms).age
        val toFull = ((SYNODIC / 2 - age) + SYNODIC) % SYNODIC
        return ms + (toFull * 86_400_000).toLong()
    }

    @Suppress("unused")
    private fun instant(ms: Long) = Instant.ofEpochMilli(ms)
}
