package app.aero.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aero.data.AppSettings
import app.aero.data.Hour
import app.aero.data.Slot
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroMotion
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import app.aero.util.rememberHaptics
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/** Colour for a temperature in °C — cool blues to hot reds. */
fun tempColor(c: Double): Color {
    val stops = listOf(
        -10.0 to Color(0xFF5E9BFF), 0.0 to Color(0xFF6FC3FF), 10.0 to Color(0xFF63DDC0), 18.0 to Color(0xFF9BE06A),
        24.0 to Color(0xFFFFD54A), 30.0 to Color(0xFFFFA043), 36.0 to Color(0xFFFF5E57), 44.0 to Color(0xFFD9387F),
    )
    if (c <= stops.first().first) return stops.first().second
    if (c >= stops.last().first) return stops.last().second
    for (i in 0 until stops.size - 1) {
        val (a, ca) = stops[i]
        val (b, cb) = stops[i + 1]
        if (c in a..b) return lerp(ca, cb, ((c - a) / (b - a)).toFloat())
    }
    return stops.last().second
}

val RainBlue = Color(0xFF4FA3FF)

/**
 * The hourly scrubber. Drag across it: each hour clicks with a light haptic tick and the
 * screen above follows the selected hour. Icons every 3 hours, rain chance as small bars.
 */
@Composable
fun HourlyScrubber(
    hours: List<Hour>,
    zone: ZoneId,
    settings: AppSettings,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (hours.size < 2) return
    val c = Aero.colors
    val haptics = rememberHaptics()
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val iconPainters: Map<Int, Painter> = hours.map { wxIcon(it.code, it.isDay) }.distinct().associateWith { painterResource(it) }
    val anim by animateFloatAsState((selected ?: 0).toFloat(), AeroMotion.snappy(), label = "scrub")

    val minT = hours.minOf { it.temp }
    val maxT = hours.maxOf { it.temp }
    val span = (maxT - minT).coerceAtLeast(4.0)

    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp)) {
            val widthPx = constraints.maxWidth.toFloat()
            fun indexAt(x: Float) = ((x / widthPx) * (hours.size - 1)).roundToInt().coerceIn(0, hours.size - 1)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .pointerInput(hours.size) {
                        detectTapGestures { pos ->
                            val i = indexAt(pos.x)
                            if (i != current) haptics.tick()
                            select(i)
                        }
                    }
                    .pointerInput(hours.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { pos ->
                                val i = indexAt(pos.x)
                                if (i != current) haptics.tick()
                                select(i)
                            },
                        ) { change, _ ->
                            val i = indexAt(change.position.x)
                            if (i != current) {
                                haptics.tick()
                                select(i)
                            }
                        }
                    },
            ) {
                val w = size.width
                val iconSize = 22.dp.toPx()
                val top = iconSize + 26.dp.toPx()
                val bottom = size.height - 26.dp.toPx()
                val step = w / (hours.size - 1)
                fun x(i: Int) = i * step
                fun y(t: Double) = (bottom - ((t - minT) / span) * (bottom - top) * 0.85 - (bottom - top) * 0.05).toFloat()

                // Rain-chance bars along the bottom.
                val barW = (step * 0.5f).coerceAtMost(6.dp.toPx())
                hours.forEachIndexed { i, h ->
                    if (h.pop >= 10) {
                        val bh = 20.dp.toPx() * h.pop / 100f
                        drawRoundRect(
                            RainBlue.copy(alpha = 0.35f + 0.5f * h.pop / 100f),
                            topLeft = Offset(x(i) - barW / 2, size.height - bh),
                            size = Size(barW, bh), cornerRadius = CornerRadius(barW / 2),
                        )
                    }
                }

                // Smooth temperature curve.
                val path = Path()
                hours.forEachIndexed { i, h ->
                    val px = x(i); val py = y(h.temp)
                    if (i == 0) path.moveTo(px, py) else {
                        val prevX = x(i - 1); val prevY = y(hours[i - 1].temp)
                        val mid = (prevX + px) / 2
                        path.cubicTo(mid, prevY, mid, py, px, py)
                    }
                }
                val fill = Path().apply {
                    addPath(path)
                    lineTo(x(hours.size - 1), bottom)
                    lineTo(0f, bottom)
                    close()
                }
                val colors = hours.map { tempColor(it.temp) }
                drawPath(fill, Brush.verticalGradient(listOf(tempColor(maxT).copy(alpha = 0.28f), Color.Transparent), startY = top, endY = bottom))
                drawPath(path, Brush.horizontalGradient(colors.ifEmpty { listOf(c.accent, c.accent) }), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))

                // Icons + temps every 3 hours.
                for (i in hours.indices step 3) {
                    val px = x(i).coerceIn(iconSize / 2, w - iconSize / 2)
                    iconPainters[wxIcon(hours[i].code, hours[i].isDay)]?.let { p ->
                        translate(px - iconSize / 2, 0f) { with(p) { draw(Size(iconSize, iconSize)) } }
                    }
                    drawCircle(c.textPrimary.copy(alpha = 0.55f), 2.dp.toPx(), Offset(x(i), y(hours[i].temp)))
                }

                // Selection.
                if (current != null) {
                    val sx = anim * step
                    drawLine(c.textPrimary.copy(alpha = 0.35f), Offset(sx, top - 6.dp.toPx()), Offset(sx, size.height), 1.5.dp.toPx())
                    val idx = anim.roundToInt().coerceIn(0, hours.size - 1)
                    val sy = y(hours[idx].temp)
                    drawCircle(Color.White, 7.dp.toPx(), Offset(sx, sy))
                    drawCircle(tempColor(hours[idx].temp), 5.dp.toPx(), Offset(sx, sy))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            val labels = hours.indices.filter { it % 3 == 0 }
            labels.forEachIndexed { n, i ->
                Text(
                    if (i == 0) "Now" else Format.hour(hours[i].time, zone, settings),
                    style = AeroType.caption, color = c.textSecondary,
                    modifier = Modifier.weight(1f),
                    textAlign = when (n) { 0 -> TextAlign.Start; labels.lastIndex -> TextAlign.End; else -> TextAlign.Center },
                    maxLines = 1,
                )
            }
        }
    }
}

/** Rain for the next two hours in 15-minute bars. */
@Composable
fun NowcastBars(slots: List<Slot>, modifier: Modifier = Modifier) {
    val c = Aero.colors
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            if (slots.isEmpty()) return@Canvas
            val n = 8
            val gap = 6.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            for (i in 0 until n) {
                val p = slots.getOrNull(i)?.precip ?: 0.0
                // Log scale: 0.1 mm → small, 4 mm+ → full.
                val frac = if (p < 0.05) 0.04f else (ln(1 + p * 4) / ln(17.0)).toFloat().coerceIn(0.12f, 1f)
                val h = size.height * frac
                drawRoundRect(
                    if (p < 0.05) c.textTertiary.copy(alpha = 0.4f) else RainBlue.copy(alpha = 0.55f + 0.45f * frac),
                    topLeft = Offset(i * (bw + gap), size.height - h),
                    size = Size(bw, h), cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("Now", "30m", "1h", "1h 30m", "2h").forEachIndexed { i, l ->
                Text(l, style = AeroType.caption, color = c.textSecondary, modifier = Modifier.weight(1f),
                    textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
            }
        }
    }
}

/** iOS-style range capsule: where this day's low–high sits within the week's range. */
@Composable
fun TempRangeBar(min: Double, max: Double, weekMin: Double, weekMax: Double, modifier: Modifier = Modifier, now: Double? = null) {
    val c = Aero.colors
    Canvas(modifier.height(6.dp)) {
        val span = (weekMax - weekMin).coerceAtLeast(1.0)
        val r = size.height / 2
        drawRoundRect(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f), cornerRadius = CornerRadius(r))
        val x0 = ((min - weekMin) / span * size.width).toFloat()
        val x1 = ((max - weekMin) / span * size.width).toFloat().coerceAtLeast(x0 + size.height)
        drawRoundRect(
            Brush.horizontalGradient(listOf(tempColor(min), tempColor(max)), startX = x0, endX = x1),
            topLeft = Offset(x0, 0f), size = Size(x1 - x0, size.height), cornerRadius = CornerRadius(r),
        )
        if (now != null) {
            val xn = ((now - weekMin) / span * size.width).toFloat().coerceIn(r, size.width - r)
            drawCircle(Color.White, r + 1.5.dp.toPx(), Offset(xn, r))
            drawCircle(Color.Black.copy(alpha = 0.25f), r + 1.5.dp.toPx(), Offset(xn, r), style = Stroke(1.dp.toPx()))
        }
    }
}

/** The sun's path from sunrise to sunset with where it is now. */
@Composable
fun SunArc(sunrise: Long, sunset: Long, now: Long, modifier: Modifier = Modifier) {
    val c = Aero.colors
    val sun = Color(0xFFFFC93C)
    Canvas(modifier.fillMaxWidth().height(110.dp)) {
        val pad = 14.dp.toPx()
        val baseY = size.height - 14.dp.toPx()
        val cx = size.width / 2
        val rx = size.width / 2 - pad
        val ry = baseY - 10.dp.toPx()
        // Horizon.
        drawLine(c.textTertiary.copy(alpha = 0.6f), Offset(0f, baseY), Offset(size.width, baseY), 1.dp.toPx())
        // Full arc (dashed) and the part already travelled (solid).
        val arc = Path()
        val steps = 60
        for (i in 0..steps) {
            val a = PI * (1 - i / steps.toDouble())
            val px = (cx + rx * cos(a)).toFloat()
            val py = (baseY - ry * sin(a)).toFloat()
            if (i == 0) arc.moveTo(px, py) else arc.lineTo(px, py)
        }
        drawPath(arc, c.textSecondary.copy(alpha = 0.5f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
        val dayLen = (sunset - sunrise).coerceAtLeast(1L)
        val frac = ((now - sunrise).toDouble() / dayLen).coerceIn(0.0, 1.0)
        val done = Path()
        val doneSteps = (steps * frac).roundToInt()
        for (i in 0..doneSteps) {
            val a = PI * (1 - i / steps.toDouble())
            val px = (cx + rx * cos(a)).toFloat()
            val py = (baseY - ry * sin(a)).toFloat()
            if (i == 0) done.moveTo(px, py) else done.lineTo(px, py)
        }
        if (doneSteps > 0) drawPath(done, Brush.horizontalGradient(listOf(Color(0xFFFF9F43), sun)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val isDay = now in sunrise..sunset
        val a = PI * (1 - frac)
        val sx = (cx + rx * cos(a)).toFloat()
        val sy = if (isDay) (baseY - ry * sin(a)).toFloat() else baseY + 2.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(sun.copy(alpha = 0.5f), Color.Transparent), Offset(sx, sy), 20.dp.toPx()), 20.dp.toPx(), Offset(sx, sy))
        drawCircle(if (isDay) sun else c.textTertiary, 7.dp.toPx(), Offset(sx, sy))
    }
}

/** AQI scale bar with a marker. */
@Composable
fun AqiMeter(aqi: Int, modifier: Modifier = Modifier) {
    val c = Aero.colors
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val r = 3.dp.toPx()
        val barH = 6.dp.toPx()
        val y = (size.height - barH) / 2
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(Color(0xFF34C759), Color(0xFFFFCC00), Color(0xFFFF9500), Color(0xFFFF3B30), Color(0xFFAF52DE), Color(0xFF8E1B3A)),
            ),
            topLeft = Offset(0f, y), size = Size(size.width, barH), cornerRadius = CornerRadius(r),
        )
        val x = (aqi.coerceIn(0, 300) / 300f) * size.width
        drawCircle(Color.White, size.height / 2 + 1.dp.toPx(), Offset(x.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), size.height / 2))
        drawCircle(c.textPrimary.copy(alpha = 0.3f), size.height / 2 + 1.dp.toPx(), Offset(x.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), size.height / 2), style = Stroke(1.dp.toPx()))
    }
}

/** Simple vertical bars with labels underneath (rain per month, rain chance per day). */
@Composable
fun MiniBars(values: List<Double>, labels: List<String>, color: Color, modifier: Modifier = Modifier, height: Dp = 110.dp, highlight: Int = -1) {
    val c = Aero.colors
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(0.001)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val gap = 5.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            values.forEachIndexed { i, v ->
                val h = (v / max * size.height).toFloat().coerceAtLeast(if (v > 0) 3.dp.toPx() else 2.dp.toPx())
                drawRoundRect(
                    if (v <= 0) c.textTertiary.copy(alpha = 0.35f) else if (highlight == -1 || highlight == i) color else color.copy(alpha = 0.45f),
                    topLeft = Offset(i * (bw + gap), size.height - h), size = Size(bw, h),
                    cornerRadius = CornerRadius(minOf(bw / 2, 5.dp.toPx())),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l, style = AeroType.caption, color = c.textSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** Small round dot. */
@Composable
fun Dot(color: Color, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}
