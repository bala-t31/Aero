package app.aero.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

data class Place(
    val id: String,
    val name: String,
    val region: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val isCurrent: Boolean = false,
) {
    val subtitle: String get() = listOf(region, country).filter { it.isNotBlank() && it != name }.joinToString(", ")

    /** ~10 km grid key so the diary doesn't split when "current location" jitters. */
    val diaryKey: String
        get() = String.format(Locale.US, "%.1f,%.1f", (lat * 10).roundToInt() / 10.0, (lon * 10).roundToInt() / 10.0)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("region", region).put("country", country)
        .put("lat", lat).put("lon", lon).put("cur", isCurrent)

    companion object {
        const val CURRENT_ID = "current"

        fun fromJson(o: JSONObject) = Place(
            id = o.optString("id"), name = o.optString("name"), region = o.optString("region"),
            country = o.optString("country"), lat = o.optDouble("lat"), lon = o.optDouble("lon"),
            isCurrent = o.optBoolean("cur"),
        )
    }
}

/** Saved cities plus the last known "current location". */
class PlacesStore(context: Context) {
    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    private val _saved = MutableStateFlow(loadSaved())
    val saved: StateFlow<List<Place>> = _saved.asStateFlow()

    private val _current = MutableStateFlow(loadCurrent())
    val current: StateFlow<Place?> = _current.asStateFlow()

    /** What the app shows, in order: current location first (when on), then saved cities. */
    fun visible(useLocation: Boolean): List<Place> =
        listOfNotNull(_current.value.takeIf { useLocation }) + _saved.value

    fun primary(useLocation: Boolean): Place? = visible(useLocation).firstOrNull()

    fun add(p: Place) {
        if (_saved.value.any { near(it, p) }) return
        save(_saved.value + p)
    }

    fun remove(id: String) = save(_saved.value.filterNot { it.id == id })

    fun moveToTop(id: String) {
        val p = _saved.value.firstOrNull { it.id == id } ?: return
        save(listOf(p) + _saved.value.filterNot { it.id == id })
    }

    fun setCurrent(p: Place) {
        val cur = p.copy(id = Place.CURRENT_ID, isCurrent = true)
        _current.value = cur
        prefs.edit().putString("current", cur.toJson().toString()).apply()
    }

    fun replaceAll(saved: List<Place>, current: Place?) {
        save(saved)
        if (current != null) setCurrent(current)
    }

    private fun near(a: Place, b: Place) = kotlin.math.abs(a.lat - b.lat) < 0.02 && kotlin.math.abs(a.lon - b.lon) < 0.02

    private fun save(list: List<Place>) {
        _saved.value = list
        prefs.edit().putString("saved", JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    private fun loadSaved(): List<Place> = runCatching {
        val arr = JSONArray(prefs.getString("saved", "[]"))
        (0 until arr.length()).map { Place.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun loadCurrent(): Place? = runCatching {
        prefs.getString("current", null)?.let { Place.fromJson(JSONObject(it)) }
    }.getOrNull()
}
