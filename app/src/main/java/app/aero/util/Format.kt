package app.aero.util

import app.aero.data.AppSettings
import app.aero.data.PressureUnit
import app.aero.data.RainUnit
import app.aero.data.TempUnit
import app.aero.data.WindUnit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Unit conversion + display. Input is always metric (°C, km/h, mm, hPa, m). */
object Format {
    fun tempValue(c: Double, s: AppSettings): Int =
        (if (s.temp == TempUnit.F) c * 9 / 5 + 32 else c).roundToInt()

    /** "31°" */
    fun temp(c: Double, s: AppSettings): String = "${tempValue(c, s)}°"

    /** Temperature difference (no +32). */
    fun tempDelta(dc: Double, s: AppSettings): Int = (if (s.temp == TempUnit.F) dc * 9 / 5 else dc).roundToInt()

    fun wind(kmh: Double, s: AppSettings): String = "${windValue(kmh, s)} ${s.wind.label}"

    fun windValue(kmh: Double, s: AppSettings): Int = when (s.wind) {
        WindUnit.Kmh -> kmh
        WindUnit.Mph -> kmh / 1.609344
        WindUnit.Ms -> kmh / 3.6
        WindUnit.Kn -> kmh / 1.852
    }.roundToInt()

    fun pressure(hpa: Double, s: AppSettings): String = when (s.pressure) {
        PressureUnit.Hpa -> "${hpa.roundToInt()} hPa"
        PressureUnit.InHg -> String.format(Locale.US, "%.2f inHg", hpa * 0.02953)
        PressureUnit.MmHg -> "${(hpa * 0.750062).roundToInt()} mmHg"
    }

    fun rain(mm: Double, s: AppSettings): String = when (s.rain) {
        RainUnit.Mm -> if (mm < 10) String.format(Locale.US, "%.1f mm", mm) else "${mm.roundToInt()} mm"
        RainUnit.In -> String.format(Locale.US, "%.2f in", mm / 25.4)
    }

    fun visibility(m: Double, s: AppSettings): String {
        val imperial = s.wind == WindUnit.Mph
        return if (imperial) {
            val mi = m / 1609.344
            if (mi >= 10) "${mi.roundToInt()} mi" else String.format(Locale.US, "%.1f mi", mi)
        } else {
            val km = m / 1000
            if (km >= 10) "${km.roundToInt()} km" else String.format(Locale.US, "%.1f km", km)
        }
    }

    fun compass(deg: Int): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return dirs[(((deg % 360) + 360) % 360 + 22) / 45 % 8]
    }

    // ---------- Time (in the place's own time zone) ----------

    fun time(ms: Long, zone: ZoneId, s: AppSettings): String {
        val f = if (s.clock24) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(f, Locale.US).format(Instant.ofEpochMilli(ms).atZone(zone))
    }

    /** "3 PM" / "15" — compact hour label. */
    fun hour(ms: Long, zone: ZoneId, s: AppSettings): String {
        val f = if (s.clock24) "HH" else "h a"
        return DateTimeFormatter.ofPattern(f, Locale.US).format(Instant.ofEpochMilli(ms).atZone(zone))
    }

    fun weekday(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
    }

    fun longDate(date: LocalDate): String = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US).format(date)

    fun shortDate(date: LocalDate): String = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).format(date)

    fun month(date: LocalDate): String = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US).format(date)

    fun duration(seconds: Long): String {
        val h = abs(seconds) / 3600
        val m = (abs(seconds) % 3600) / 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
        val min = ((now - ms) / 60_000L).coerceAtLeast(0)
        return when {
            min < 1 -> "just now"
            min < 60 -> "$min min ago"
            min < 24 * 60 -> "${min / 60} h ago"
            else -> "${min / 1440} d ago"
        }
    }
}
