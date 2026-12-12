package app.aero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * Open-Meteo (https://open-meteo.com) — free, no API key. Data is CC BY 4.0, credited in Settings.
 * Everything is requested in metric units; Aero converts on screen.
 */
object OpenMeteo {
    private const val FORECAST = "https://api.open-meteo.com/v1/forecast"
    private const val AIR = "https://air-quality-api.open-meteo.com/v1/air-quality"
    private const val GEO = "https://geocoding-api.open-meteo.com/v1/search"
    private const val ARCHIVE = "https://archive-api.open-meteo.com/v1/archive"

    private const val CURRENT = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code," +
        "cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,visibility,dew_point_2m"
    private const val HOURLY = "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code," +
        "wind_speed_10m,wind_gusts_10m,uv_index,relative_humidity_2m,is_day"
    private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,sunrise,sunset," +
        "uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,daylight_duration"

    private fun coord(v: Double) = String.format(Locale.US, "%.4f", v)

    /** Raw JSON text so it can be cached as-is. */
    suspend fun forecastJson(lat: Double, lon: Double): String = get(
        "$FORECAST?latitude=${coord(lat)}&longitude=${coord(lon)}&current=$CURRENT&hourly=$HOURLY&daily=$DAILY" +
            "&minutely_15=precipitation&forecast_minutely_15=12&past_minutely_15=1" +
            "&timezone=auto&timeformat=unixtime&forecast_days=10&past_days=1",
    )

    suspend fun airJson(lat: Double, lon: Double): String = get(
        "$AIR?latitude=${coord(lat)}&longitude=${coord(lon)}" +
            "&current=us_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone" +
            "&hourly=us_aqi&forecast_days=2&past_days=1&timezone=auto&timeformat=unixtime",
    )

    data class GeoResult(val name: String, val region: String, val country: String, val lat: Double, val lon: Double, val timezone: String)

    suspend fun search(query: String): List<GeoResult> {
        if (query.trim().length < 2) return emptyList()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val json = JSONObject(get("$GEO?name=$q&count=12&language=en&format=json"))
        val arr = json.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GeoResult(
                name = o.optString("name"),
                region = o.optString("admin1", ""),
                country = o.optString("country", ""),
                lat = o.getDouble("latitude"),
                lon = o.getDouble("longitude"),
                timezone = o.optString("timezone", ""),
            )
        }
    }

    /** Past daily weather for the diary (the archive runs ~5 days behind). */
    data class PastDay(val date: LocalDate, val code: Int, val max: Double, val min: Double, val rain: Double, val wind: Double)

    suspend fun archive(lat: Double, lon: Double, from: LocalDate, to: LocalDate): List<PastDay> {
        if (to < from) return emptyList()
        val json = JSONObject(
            get(
                "$ARCHIVE?latitude=${coord(lat)}&longitude=${coord(lon)}&start_date=$from&end_date=$to" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max&timezone=auto",
            ),
        )
        val d = json.optJSONObject("daily") ?: return emptyList()
        val time = d.optJSONArray("time") ?: return emptyList()
        val out = ArrayList<PastDay>(time.length())
        for (i in 0 until time.length()) {
            val max = d.optJSONArray("temperature_2m_max").num(i) ?: continue
            val min = d.optJSONArray("temperature_2m_min").num(i) ?: continue
            out += PastDay(
                date = LocalDate.parse(time.getString(i)),
                code = d.optJSONArray("weather_code").num(i)?.toInt() ?: 0,
                max = max, min = min,
                rain = d.optJSONArray("precipitation_sum").num(i) ?: 0.0,
                wind = d.optJSONArray("wind_speed_10m_max").num(i) ?: 0.0,
            )
        }
        return out
    }

    // ---------- Parsing ----------

    fun parseForecast(text: String): Forecast {
        val j = JSONObject(text)
        val offset = j.optInt("utc_offset_seconds", 0)
        val tz = j.optString("timezone", "UTC")
        val c = j.getJSONObject("current")
        val current = Current(
            time = c.optLong("time") * 1000,
            temp = c.optDouble("temperature_2m", 0.0),
            feels = c.optDouble("apparent_temperature", c.optDouble("temperature_2m", 0.0)),
            humidity = c.optInt("relative_humidity_2m", 0),
            isDay = c.optInt("is_day", 1) == 1,
            precip = c.optDouble("precipitation", 0.0).orZero(),
            code = c.optInt("weather_code", 0),
            cloud = c.optInt("cloud_cover", 0),
            pressure = c.optDouble("pressure_msl", 1013.0).orDefault(1013.0),
            wind = c.optDouble("wind_speed_10m", 0.0).orZero(),
            windDir = c.optInt("wind_direction_10m", 0),
            gust = c.optDouble("wind_gusts_10m", 0.0).orZero(),
            uv = c.optDouble("uv_index", 0.0).orZero(),
            visibility = c.optDouble("visibility", 10_000.0).orDefault(10_000.0),
            dew = c.optDouble("dew_point_2m", 0.0).orZero(),
        )

        val h = j.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        val hours = (0 until ht.length()).mapNotNull { i ->
            val temp = h.optJSONArray("temperature_2m").num(i) ?: return@mapNotNull null
            Hour(
                time = ht.getLong(i) * 1000,
                temp = temp,
                feels = h.optJSONArray("apparent_temperature").num(i) ?: temp,
                pop = h.optJSONArray("precipitation_probability").num(i)?.toInt() ?: 0,
                precip = h.optJSONArray("precipitation").num(i) ?: 0.0,
                code = h.optJSONArray("weather_code").num(i)?.toInt() ?: 0,
                wind = h.optJSONArray("wind_speed_10m").num(i) ?: 0.0,
                gust = h.optJSONArray("wind_gusts_10m").num(i) ?: 0.0,
                uv = h.optJSONArray("uv_index").num(i) ?: 0.0,
                humidity = h.optJSONArray("relative_humidity_2m").num(i)?.toInt() ?: 0,
                isDay = (h.optJSONArray("is_day").num(i) ?: 1.0) > 0.5,
            )
        }

        val d = j.getJSONObject("daily")
        val dt = d.getJSONArray("time")
        val days = (0 until dt.length()).mapNotNull { i ->
            val max = d.optJSONArray("temperature_2m_max").num(i) ?: return@mapNotNull null
            val min = d.optJSONArray("temperature_2m_min").num(i) ?: return@mapNotNull null
            Day(
                // Daily "time" is local midnight; shift by the offset so the date is right everywhere.
                date = Instant.ofEpochSecond(dt.getLong(i) + offset).atOffset(ZoneOffset.UTC).toLocalDate(),
                code = d.optJSONArray("weather_code").num(i)?.toInt() ?: 0,
                max = max,
                min = min,
                feelsMax = d.optJSONArray("apparent_temperature_max").num(i) ?: max,
                sunrise = (d.optJSONArray("sunrise").num(i)?.toLong() ?: 0L) * 1000,
                sunset = (d.optJSONArray("sunset").num(i)?.toLong() ?: 0L) * 1000,
                uvMax = d.optJSONArray("uv_index_max").num(i) ?: 0.0,
                precip = d.optJSONArray("precipitation_sum").num(i) ?: 0.0,
                pop = d.optJSONArray("precipitation_probability_max").num(i)?.toInt() ?: 0,
                windMax = d.optJSONArray("wind_speed_10m_max").num(i) ?: 0.0,
                gustMax = d.optJSONArray("wind_gusts_10m_max").num(i) ?: 0.0,
                daylight = d.optJSONArray("daylight_duration").num(i) ?: 0.0,
            )
        }

        val minutely = j.optJSONObject("minutely_15")?.let { m ->
            val mt = m.optJSONArray("time") ?: JSONArray()
            (0 until mt.length()).map { i ->
                Slot(mt.getLong(i) * 1000, m.optJSONArray("precipitation").num(i) ?: 0.0)
            }
        }.orEmpty()

        return Forecast(
            lat = j.optDouble("latitude"), lon = j.optDouble("longitude"),
            timezone = tz, utcOffsetSeconds = offset,
            current = current, hours = hours, days = days, minutely = minutely,
        )
    }

    fun parseAir(text: String, now: Long = System.currentTimeMillis()): Air {
        val j = JSONObject(text)
        val c = j.optJSONObject("current") ?: JSONObject()
        val hourly = j.optJSONObject("hourly")?.let { h ->
            val t = h.optJSONArray("time") ?: JSONArray()
            (0 until t.length()).mapNotNull { i ->
                val v = h.optJSONArray("us_aqi").num(i) ?: return@mapNotNull null
                (t.getLong(i) * 1000) to v.toInt()
            }.filter { it.first + 3_600_000L > now }.take(24)
        }.orEmpty()
        return Air(
            usAqi = c.numOrNull("us_aqi")?.toInt(),
            pm25 = c.numOrNull("pm2_5"),
            pm10 = c.numOrNull("pm10"),
            no2 = c.numOrNull("nitrogen_dioxide"),
            o3 = c.numOrNull("ozone"),
            so2 = c.numOrNull("sulphur_dioxide"),
            co = c.numOrNull("carbon_monoxide"),
            hourly = hourly,
        )
    }

    // ---------- HTTP ----------

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "Aero-Android")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("Weather service error $code ${err.take(120)}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

private fun JSONArray?.num(i: Int): Double? {
    if (this == null || i >= length() || isNull(i)) return null
    val v = optDouble(i)
    return if (v.isNaN()) null else v
}

private fun JSONObject.numOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val v = optDouble(key)
    return if (v.isNaN()) null else v
}

private fun Double.orZero() = if (isNaN()) 0.0 else this
private fun Double.orDefault(d: Double) = if (isNaN()) d else this
