package app.aero.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** All temperatures °C, wind km/h, precipitation mm, pressure hPa, visibility m. Times are epoch millis. */
data class Current(
    val time: Long,
    val temp: Double,
    val feels: Double,
    val humidity: Int,
    val isDay: Boolean,
    val precip: Double,
    val code: Int,
    val cloud: Int,
    val pressure: Double,
    val wind: Double,
    val windDir: Int,
    val gust: Double,
    val uv: Double,
    val visibility: Double,
    val dew: Double,
)

data class Hour(
    val time: Long,
    val temp: Double,
    val feels: Double,
    val pop: Int,
    val precip: Double,
    val code: Int,
    val wind: Double,
    val gust: Double,
    val uv: Double,
    val humidity: Int,
    val isDay: Boolean,
)

data class Day(
    val date: LocalDate,
    val code: Int,
    val max: Double,
    val min: Double,
    val feelsMax: Double,
    val sunrise: Long,
    val sunset: Long,
    val uvMax: Double,
    val precip: Double,
    val pop: Int,
    val windMax: Double,
    val gustMax: Double,
    val daylight: Double,
)

data class Slot(val time: Long, val precip: Double)

data class Forecast(
    val lat: Double,
    val lon: Double,
    val timezone: String,
    val utcOffsetSeconds: Int,
    val current: Current,
    val hours: List<Hour>,
    val days: List<Day>,
    val minutely: List<Slot>,
) {
    val zone: ZoneId
        get() = runCatching { ZoneId.of(timezone) }.getOrElse { ZoneOffset.ofTotalSeconds(utcOffsetSeconds) }

    fun today(now: Long = System.currentTimeMillis()): Day? {
        val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return days.firstOrNull { it.date == d } ?: days.firstOrNull { it.date > d }
    }

    /** Hours from the current hour onward. */
    fun upcoming(now: Long = System.currentTimeMillis(), count: Int = 24): List<Hour> {
        val start = hours.indexOfFirst { it.time + 3_600_000L > now }.coerceAtLeast(0)
        return hours.drop(start).take(count)
    }

    fun hoursOn(date: LocalDate): List<Hour> =
        hours.filter { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() == date }

    fun upcomingSlots(now: Long = System.currentTimeMillis()): List<Slot> {
        val start = minutely.indexOfFirst { it.time + 15 * 60_000L > now }.coerceAtLeast(0)
        return minutely.drop(start).take(8)
    }
}

data class Air(
    val usAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val no2: Double?,
    val o3: Double?,
    val so2: Double?,
    val co: Double?,
    /** Hourly US AQI, next ~24 h. */
    val hourly: List<Pair<Long, Int>>,
)

/** One place's latest weather. */
data class PlaceWeather(
    val placeId: String,
    val fetchedAt: Long,
    val forecast: Forecast,
    val air: Air?,
)

enum class Sky { Clear, PartlyCloudy, Cloudy, Fog, Drizzle, Rain, HeavyRain, Snow, Thunder }

/** WMO weather codes as used by Open-Meteo. */
object WeatherCode {
    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.Clear
        2 -> Sky.PartlyCloudy
        3 -> Sky.Cloudy
        45, 48 -> Sky.Fog
        51, 53, 55, 56, 57 -> Sky.Drizzle
        61, 63, 80, 81, 66 -> Sky.Rain
        65, 67, 82 -> Sky.HeavyRain
        71, 73, 75, 77, 85, 86 -> Sky.Snow
        95, 96, 99 -> Sky.Thunder
        else -> Sky.Cloudy
    }

    fun label(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45 -> "Fog"
        48 -> "Freezing fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Heavy drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Heavy showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm, hail"
        else -> "—"
    }

    fun isWet(code: Int): Boolean = sky(code).let {
        it == Sky.Drizzle || it == Sky.Rain || it == Sky.HeavyRain || it == Sky.Thunder || it == Sky.Snow
    }
}

/** US AQI bands. */
object AirQuality {
    data class Band(val label: String, val color: Long, val advice: String)

    fun band(aqi: Int): Band = when {
        aqi <= 50 -> Band("Good", 0xFF34C759, "Air is clean. Enjoy being outside.")
        aqi <= 100 -> Band("Moderate", 0xFFFFCC00, "Fine for most people. Very sensitive people may want to take it easy outdoors.")
        aqi <= 150 -> Band("Unhealthy for sensitive groups", 0xFFFF9500, "Children, older adults and people with asthma should cut down long outdoor activity.")
        aqi <= 200 -> Band("Unhealthy", 0xFFFF3B30, "Wear a mask outside and keep long outdoor exercise short.")
        aqi <= 300 -> Band("Very unhealthy", 0xFFAF52DE, "Stay indoors if you can. Wear a good mask (N95) outside.")
        else -> Band("Hazardous", 0xFF8E1B3A, "Avoid going outside. Keep windows closed.")
    }

    fun short(aqi: Int): String = when {
        aqi <= 50 -> "Good"
        aqi <= 100 -> "Moderate"
        aqi <= 150 -> "Poor"
        aqi <= 200 -> "Unhealthy"
        aqi <= 300 -> "Very poor"
        else -> "Hazardous"
    }
}
