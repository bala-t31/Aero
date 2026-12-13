package app.aero.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Rain radar from RainViewer's free public API (past ~2 hours, max zoom 7, one colour scheme),
 * drawn over OpenStreetMap tiles (© OpenStreetMap contributors). Both are credited on the map.
 * OSM tiles are fetched one view at a time (no bulk prefetch) with an identifying User-Agent, per the OSM tile policy.
 */
class Radar {
    data class Frame(val time: Long, val path: String)
    data class Frames(val host: String, val frames: List<Frame>)

    private val cache = object : LruCache<String, Bitmap>(72 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val failed = HashSet<String>()
    private val gate = Semaphore(4)

    suspend fun frames(): Frames = withContext(Dispatchers.IO) {
        val j = JSONObject(fetchText("https://api.rainviewer.com/public/weather-maps.json"))
        val host = j.getString("host")
        val past = j.getJSONObject("radar").getJSONArray("past")
        val list = (0 until past.length()).map {
            val o = past.getJSONObject(it)
            Frame(o.getLong("time") * 1000, o.getString("path"))
        }
        Frames(host, list.takeLast(MAX_FRAMES))
    }

    /** OpenStreetMap standard tile (256 px). Dark mode is a colour filter applied when drawing. */
    fun baseUrl(z: Int, x: Int, y: Int): String = "https://tile.openstreetmap.org/$z/$x/$y.png"

    /** 512 px tiles, Universal Blue palette (2), smoothed, snow shown separately. */
    fun radarUrl(host: String, frame: Frame, z: Int, x: Int, y: Int) = "$host${frame.path}/512/$z/$x/$y/2/1_1.png"

    fun cached(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        synchronized(failed) { if (url in failed) return null }
        return gate.withPermit {
            withContext(Dispatchers.IO) {
                cache.get(url) ?: runCatching {
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.connectTimeout = 10_000
                    conn.readTimeout = 15_000
                    conn.setRequestProperty("User-Agent", USER_AGENT)
                    try {
                        if (conn.responseCode !in 200..299) null
                        else conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()?.also { cache.put(url, it) }
                    ?: run { synchronized(failed) { failed += url }; null }
            }
        }
    }

    private fun fetchText(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val MIN_ZOOM = 3
        const val MAX_ZOOM = 7
        const val MAX_FRAMES = 7
        const val USER_AGENT = "Aero/${app.aero.BuildConfig.VERSION_NAME} (Android weather app; +https://github.com/bala-t31/Aero)"
    }
}
