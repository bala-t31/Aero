package app.aero.data

import android.content.Context
import app.aero.data.db.DayDao
import app.aero.data.db.DayRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Fetches, caches (one small file per place) and serves weather. Every successful fetch also
 * writes yesterday and today into the diary, and the first look at a place backfills a year
 * of past days from the Open-Meteo archive so the diary is never empty.
 */
class WeatherRepo(private val context: Context, private val days: DayDao) {
    private val dir = File(context.filesDir, "weather").apply { mkdirs() }
    private val _data = MutableStateFlow<Map<String, PlaceWeather>>(emptyMap())
    val data: StateFlow<Map<String, PlaceWeather>> = _data.asStateFlow()

    private val _loading = MutableStateFlow<Set<String>>(emptySet())
    val loading: StateFlow<Set<String>> = _loading.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    private val backfillLock = Mutex()
    private val prefs = context.getSharedPreferences("diary", Context.MODE_PRIVATE)

    fun get(placeId: String): PlaceWeather? = _data.value[placeId] ?: loadCached(placeId)

    /** Loads from disk once so the UI and widgets show something instantly. */
    fun loadCached(placeId: String): PlaceWeather? {
        _data.value[placeId]?.let { return it }
        val f = file(placeId)
        if (!f.exists()) return null
        val pw = runCatching { decode(placeId, f.readText()) }.getOrNull() ?: return null
        _data.update { it + (placeId to pw) }
        return pw
    }

    fun isStale(placeId: String, maxAgeMs: Long = 20 * 60_000L): Boolean {
        val pw = get(placeId) ?: return true
        return System.currentTimeMillis() - pw.fetchedAt > maxAgeMs
    }

    suspend fun refresh(place: Place, force: Boolean = false): Result<PlaceWeather> {
        if (!force && !isStale(place.id)) return Result.success(get(place.id)!!)
        _loading.update { it + place.id }
        return try {
            val result = runCatching {
                coroutineScope {
                    val f = async { OpenMeteo.forecastJson(place.lat, place.lon) }
                    val a = async { runCatching { OpenMeteo.airJson(place.lat, place.lon) }.getOrNull() }
                    val fText = f.await()
                    val aText = a.await()
                    val now = System.currentTimeMillis()
                    val pw = PlaceWeather(
                        placeId = place.id,
                        fetchedAt = now,
                        forecast = OpenMeteo.parseForecast(fText),
                        air = aText?.let { runCatching { OpenMeteo.parseAir(it) }.getOrNull() },
                    )
                    withContext(Dispatchers.IO) {
                        file(place.id).writeText(
                            JSONObject().put("t", now).put("f", fText).put("a", aText ?: "").toString(),
                        )
                    }
                    pw
                }
            }
            result.onSuccess { pw ->
                _data.update { it + (place.id to pw) }
                _errors.update { it - place.id }
                runCatching { logDiary(place, pw) }
            }.onFailure { e ->
                _errors.update { it + (place.id to (e.message ?: "Couldn't reach the weather service")) }
            }
            result
        } finally {
            _loading.update { it - place.id }
        }
    }

    fun forget(placeId: String) {
        file(placeId).delete()
        _data.update { it - placeId }
    }

    // ---------- Diary ----------

    private suspend fun logDiary(place: Place, pw: PlaceWeather) {
        val f = pw.forecast
        val today = f.today()?.date ?: return
        val todayAqi = pw.air?.usAqi
        val rows = f.days.filter { it.date <= today && it.date >= today.minusDays(1) }.map { d ->
            val existing = days.get(place.diaryKey, d.date.toEpochDay())
            val aqi = if (d.date == today) listOfNotNull(existing?.aqi, todayAqi).maxOrNull() else existing?.aqi
            DayRecord(
                place = place.diaryKey, day = d.date.toEpochDay(),
                high = d.max, low = d.min, rain = d.precip, code = d.code, windMax = d.windMax, aqi = aqi,
            )
        }
        days.upsert(rows)
    }

    /** Fills the diary with the past ~400 days the first time a place is seen. Safe to call often. */
    suspend fun backfill(place: Place) = backfillLock.withLock {
        val key = "backfilled_${place.diaryKey}"
        if (prefs.getBoolean(key, false)) return@withLock
        val end = LocalDate.now().minusDays(2)
        val start = end.minusDays(400)
        val past = runCatching { OpenMeteo.archive(place.lat, place.lon, start, end) }.getOrNull() ?: return@withLock
        val existing = days.rangeOnce(place.diaryKey, start.toEpochDay(), end.toEpochDay()).associateBy { it.day }
        days.upsert(
            past.filter { existing[it.date.toEpochDay()] == null }.map {
                DayRecord(place.diaryKey, it.date.toEpochDay(), it.max, it.min, it.rain, it.code, it.wind)
            },
        )
        prefs.edit().putBoolean(key, true).apply()
    }

    // ---------- Cache ----------

    private fun file(placeId: String) = File(dir, placeId.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json")

    private fun decode(placeId: String, text: String): PlaceWeather {
        val j = JSONObject(text)
        val a = j.optString("a", "")
        return PlaceWeather(
            placeId = placeId,
            fetchedAt = j.optLong("t"),
            forecast = OpenMeteo.parseForecast(j.getString("f")),
            air = a.takeIf { it.isNotBlank() }?.let { runCatching { OpenMeteo.parseAir(it) }.getOrNull() },
        )
    }
}
