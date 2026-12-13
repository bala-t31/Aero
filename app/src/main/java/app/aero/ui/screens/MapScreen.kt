package app.aero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aero.AppContainer
import app.aero.R
import app.aero.data.AppSettings
import app.aero.data.Place
import app.aero.data.Radar
import app.aero.ui.components.AeroSlider
import app.aero.ui.components.GlassIconButton
import app.aero.ui.components.glassSurface
import app.aero.ui.components.pressable
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import app.aero.util.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/** OpenStreetMap turned into a calm dark map: inverted, greyed, with a hint of blue. */
private val DarkMap = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.21f, -0.42f, -0.08f, 0f, 200f,
            -0.21f, -0.42f, -0.08f, 0f, 204f,
            -0.20f, -0.40f, -0.08f, 0f, 214f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/** Light mode: softly desaturated so the radar colours stand out. */
private val LightMap = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) })

/** Web-Mercator, normalised to 0..1. */
private fun lonToX(lon: Double) = (lon + 180.0) / 360.0
private fun latToY(lat: Double): Double {
    val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    return (1 - ln(tan(r) + 1 / kotlin.math.cos(r)) / PI) / 2
}

@Composable
fun MapScreen(container: AppContainer, settings: AppSettings, place: Place?) {
    val c = Aero.colors
    val haptics = rememberHaptics()
    val radar = container.radar
    val density = LocalDensity.current
    val tilePx = with(density) { 192.dp.toPx() }
    val insets = WindowInsets.systemBars.asPaddingValues()

    var zoom by remember { mutableIntStateOf(6) }
    var cx by remember(place?.id) { mutableDoubleStateOf(lonToX(place?.lon ?: 78.0)) }
    var cy by remember(place?.id) { mutableDoubleStateOf(latToY(place?.lat ?: 22.0)) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var pinch by remember { mutableFloatStateOf(1f) }
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }

    val frames by produceState<Radar.Frames?>(null) { value = runCatching { radar.frames() }.getOrNull() }
    var frame by remember { mutableIntStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    val list = frames?.frames.orEmpty()
    val frameIndex = if (frame < 0) list.lastIndex else frame.coerceIn(0, (list.size - 1).coerceAtLeast(0))

    // Which tiles are on screen right now.
    fun visible(): List<Triple<Int, Int, Offset>> {
        if (viewport == IntSize.Zero) return emptyList()
        val n = 2.0.pow(zoom)
        val centerX = cx * n
        val centerY = cy * n
        val halfW = viewport.width / 2.0 / tilePx
        val halfH = viewport.height / 2.0 / tilePx
        val out = ArrayList<Triple<Int, Int, Offset>>()
        for (ty in floor(centerY - halfH).toInt()..floor(centerY + halfH).toInt()) {
            if (ty < 0 || ty >= n) continue
            for (tx in floor(centerX - halfW).toInt()..floor(centerX + halfW).toInt()) {
                val wrapped = ((tx % n.toInt()) + n.toInt()) % n.toInt()
                val left = ((tx - centerX) * tilePx + viewport.width / 2.0).toFloat()
                val top = ((ty - centerY) * tilePx + viewport.height / 2.0).toFloat()
                out += Triple(wrapped, ty, Offset(left, top))
            }
        }
        return out
    }

    val keyX = (cx * 2.0.pow(zoom) * 2).roundToInt()
    val keyY = (cy * 2.0.pow(zoom) * 2).roundToInt()
    LaunchedEffect(zoom, keyX, keyY, viewport, frameIndex, list.size, c.isDark, playing) {
        val vis = visible()
        val f = frames
        val wanted = mutableListOf<String>()
        vis.forEach { (x, y, _) ->
            for (dy in 0..1) for (dx in 0..1) wanted += radar.baseUrl(zoom + 1, x * 2 + dx, y * 2 + dy)
        }
        if (f != null && list.isNotEmpty()) {
            val frameSet = if (playing) list else listOf(list[frameIndex])
            frameSet.forEach { fr -> vis.forEach { (x, y, _) -> wanted += radar.radarUrl(f.host, fr, zoom, x, y) } }
        }
        if (tiles.size > 160) tiles.keys.retainAll(wanted.toSet())
        coroutineScope {
            wanted.filter { it !in tiles }.forEach { url ->
                launch { radar.load(url)?.let { tiles[url] = it.asImageBitmap() } }
            }
        }
    }

    LaunchedEffect(playing, list.size) {
        if (!playing || list.isEmpty()) return@LaunchedEffect
        var i = frameIndex
        while (true) {
            delay(if (i == list.lastIndex) 1400 else 650)
            i = (i + 1) % list.size
            frame = i
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (c.isDark) Color(0xFF0E0F12) else Color(0xFFE9ECEF))
            .onSizeChanged { viewport = it },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (zoom < Radar.MAX_ZOOM) { zoom++; haptics.tick() }
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val n = 2.0.pow(zoom)
                        cx = ((cx - pan.x / (tilePx * n)) % 1.0 + 1.0) % 1.0
                        cy = (cy - pan.y / (tilePx * n)).coerceIn(0.02, 0.98)
                        pinch *= gestureZoom
                        if (pinch > 1.6f && zoom < Radar.MAX_ZOOM) { zoom++; pinch = 1f; haptics.tick() }
                        if (pinch < 0.62f && zoom > Radar.MIN_ZOOM) { zoom--; pinch = 1f; haptics.tick() }
                    }
                },
        ) {
            val size = androidx.compose.ui.geometry.Size(tilePx, tilePx)
            val mapFilter = if (c.isDark) DarkMap else LightMap
            val f = frames
            val vis = visible()
            vis.forEach { (x, y, o) ->
                val half = tilePx / 2
                for (dy in 0..1) for (dx in 0..1) {
                    tiles[radar.baseUrl(zoom + 1, x * 2 + dx, y * 2 + dy)]?.let {
                        drawImage(
                            it,
                            dstOffset = IntOffset((o.x + dx * half).roundToInt(), (o.y + dy * half).roundToInt()),
                            dstSize = IntSize(half.roundToInt() + 1, half.roundToInt() + 1),
                            colorFilter = mapFilter,
                        )
                    }
                }
            }
            if (f != null && list.isNotEmpty()) {
                val fr = list[frameIndex]
                vis.forEach { (x, y, o) ->
                    tiles[radar.radarUrl(f.host, fr, zoom, x, y)]?.let {
                        drawImage(it, dstOffset = IntOffset(o.x.roundToInt(), o.y.roundToInt()), dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt() + 1, size.height.roundToInt() + 1), alpha = 0.85f)
                    }
                }
            }
            // You are here.
            if (place != null) {
                val n = 2.0.pow(zoom)
                var dx = (lonToX(place.lon) - cx)
                if (dx > 0.5) dx -= 1.0
                if (dx < -0.5) dx += 1.0
                val px = (dx * n * tilePx + this.size.width / 2).toFloat()
                val py = ((latToY(place.lat) - cy) * n * tilePx + this.size.height / 2).toFloat()
                drawCircle(c.accent.copy(alpha = 0.25f), 18.dp.toPx(), Offset(px, py))
                drawCircle(Color.White, 8.dp.toPx(), Offset(px, py))
                drawCircle(c.accent, 6.dp.toPx(), Offset(px, py))
            }
        }

        // Header
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = insets.calculateTopPadding() + 10.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .glassSurface(RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text("Rain radar", style = AeroType.bodyStrong, color = c.textPrimary)
                val label = when {
                    frames == null -> "Loading radar…"
                    list.isEmpty() -> "Radar unavailable right now"
                    else -> {
                        val t = list[frameIndex].time
                        val ago = ((System.currentTimeMillis() - t) / 60_000L).coerceAtLeast(0)
                        "${Format.time(t, ZoneId.systemDefault(), settings)} · ${if (ago < 12) "latest" else "$ago min ago"}"
                    }
                }
                Text(label, style = AeroType.caption, color = c.textSecondary)
            }
        }

        // Zoom + locate
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassIconButton(R.drawable.ic_add, "Zoom in", { if (zoom < Radar.MAX_ZOOM) zoom++ }, size = 46.dp)
            GlassIconButton(R.drawable.ic_remove, "Zoom out", { if (zoom > Radar.MIN_ZOOM) zoom-- }, size = 46.dp)
            GlassIconButton(R.drawable.ic_my_location, "Centre on place", {
                if (place != null) { cx = lonToX(place.lon); cy = latToY(place.lat) }
            }, size = 46.dp)
        }

        // Timeline
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = insets.calculateBottomPadding() + 92.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth()
                .glassSurface(RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .pressable(onPress = { haptics.click() }) { if (list.isNotEmpty()) playing = !playing },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), if (playing) "Pause" else "Play", tint = c.onAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (list.size > 1) {
                        AeroSlider(frameIndex, 0..list.lastIndex, 1, { playing = false; frame = it })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Light", style = AeroType.caption, color = c.textSecondary)
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF9BE7F5), Color(0xFF1FA0D8), Color(0xFF1355B4), Color(0xFFFFE14D), Color(0xFFFF6A2B), Color(0xFFE0204F)))),
                )
                Spacer(Modifier.width(8.dp))
                Text("Heavy", style = AeroType.caption, color = c.textSecondary)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Past 1 hour · Radar © RainViewer · Map © OpenStreetMap contributors",
                style = AeroType.caption.copy(fontSize = 10.sp, lineHeight = 13.sp),
                color = c.textTertiary,
            )
        }
    }
}
