package app.aero.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aero.R
import app.aero.data.Sky
import app.aero.data.WeatherCode
import app.aero.ui.theme.Aero
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Coloured weather icon resource for a WMO code. */
fun wxIcon(code: Int, isDay: Boolean): Int = when (WeatherCode.sky(code)) {
    Sky.Clear -> if (isDay) R.drawable.wx_clear_day else R.drawable.wx_clear_night
    Sky.PartlyCloudy -> if (isDay) R.drawable.wx_partly_day else R.drawable.wx_partly_night
    Sky.Cloudy -> R.drawable.wx_cloudy
    Sky.Fog -> R.drawable.wx_fog
    Sky.Drizzle -> R.drawable.wx_drizzle
    Sky.Rain -> R.drawable.wx_rain
    Sky.HeavyRain -> R.drawable.wx_heavy_rain
    Sky.Snow -> R.drawable.wx_snow
    Sky.Thunder -> R.drawable.wx_thunder
}

@Composable
fun WeatherIcon(code: Int, isDay: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(wxIcon(code, isDay)), contentDescription = WeatherCode.label(code), modifier = modifier.size(size))
}

/** Glass card for content that floats over the sky. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.glassSurface(RoundedCornerShape(26.dp)).padding(padding), content = content)
}

/** Gradient for the sky: top and bottom colours. */
fun skyColors(sky: Sky, isDay: Boolean, dusk: Float, darkTheme: Boolean): Pair<Color, Color> {
    val (top, bottom) = if (isDay) when (sky) {
        Sky.Clear -> Color(0xFF2B7BE0) to Color(0xFF8CC4FF)
        Sky.PartlyCloudy -> Color(0xFF4682D2) to Color(0xFFA6C6EC)
        Sky.Cloudy -> Color(0xFF6C7C92) to Color(0xFFA9B5C5)
        Sky.Fog -> Color(0xFF87919D) to Color(0xFFC2C8CF)
        Sky.Drizzle, Sky.Rain -> Color(0xFF4A5B71) to Color(0xFF7D8DA1)
        Sky.HeavyRain -> Color(0xFF323F4E) to Color(0xFF5C697A)
        Sky.Thunder -> Color(0xFF262B3D) to Color(0xFF4C5367)
        Sky.Snow -> Color(0xFF8BA1BD) to Color(0xFFD9E3EF)
    } else when (sky) {
        Sky.Clear -> Color(0xFF07112C) to Color(0xFF22335E)
        Sky.PartlyCloudy -> Color(0xFF0D1530) to Color(0xFF2C3A5C)
        Sky.Cloudy, Sky.Fog -> Color(0xFF151B28) to Color(0xFF323B4E)
        Sky.Drizzle, Sky.Rain, Sky.HeavyRain -> Color(0xFF10161F) to Color(0xFF2A3341)
        Sky.Thunder -> Color(0xFF0C0F18) to Color(0xFF262B3C)
        Sky.Snow -> Color(0xFF1C2537) to Color(0xFF46546C)
    }
    // Golden light near sunrise / sunset on clear-ish days.
    val warm = if (sky == Sky.Clear || sky == Sky.PartlyCloudy) dusk else dusk * 0.35f
    var b = lerp(bottom, Color(0xFFF2A26F), warm * 0.75f)
    var t = lerp(top, Color(0xFF4B5C9C), warm * 0.35f)
    if (darkTheme) {
        t = lerp(t, Color.Black, 0.22f)
        b = lerp(b, Color.Black, 0.22f)
    }
    return t to b
}

private class Particle(val x: Float, val y: Float, val speed: Float, val size: Float, val phase: Float)

/**
 * The living background: the sky's colour, plus rain streaks and beads sliding down the glass,
 * snow, drifting clouds, a soft sun glare, twinkling stars, fog bands or a lightning flash.
 */
@Composable
fun SkyBackground(
    sky: Sky,
    isDay: Boolean,
    dusk: Float,
    animated: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = Aero.colors.isDark
    val (top, bottom) = skyColors(sky, isDay, dusk, dark)
    val topC by animateColorAsState(top, tween(900), label = "skyTop")
    val bottomC by animateColorAsState(bottom, tween(900), label = "skyBottom")

    val time by produceState(0f, animated) {
        if (!animated) return@produceState
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { value = (it - start) / 1_000_000_000f }
        }
    }

    val rand = remember { Random(42) }
    val streaks = remember { List(150) { Particle(rand.nextFloat(), rand.nextFloat(), 0.8f + rand.nextFloat() * 0.6f, 0.6f + rand.nextFloat(), rand.nextFloat()) } }
    val beads = remember { List(22) { Particle(rand.nextFloat(), rand.nextFloat(), rand.nextFloat(), 0.4f + rand.nextFloat() * 0.6f, rand.nextFloat()) } }
    val flakes = remember { List(70) { Particle(rand.nextFloat(), rand.nextFloat(), 0.3f + rand.nextFloat() * 0.5f, 0.5f + rand.nextFloat(), rand.nextFloat() * 6f) } }
    val stars = remember { List(60) { Particle(rand.nextFloat(), rand.nextFloat() * 0.6f, 0f, 0.4f + rand.nextFloat(), rand.nextFloat() * 6f) } }
    val clouds = remember { List(5) { Particle(rand.nextFloat(), 0.05f + rand.nextFloat() * 0.35f, 0.006f + rand.nextFloat() * 0.01f, 0.5f + rand.nextFloat() * 0.5f, rand.nextFloat()) } }

    Box(
        modifier
            .background(Brush.verticalGradient(listOf(topC, bottomC)))
            .drawBehind {
                val t = time
                when (sky) {
                    Sky.Clear -> if (isDay) glare(t) else starsLayer(stars, t)
                    Sky.PartlyCloudy -> {
                        if (isDay) glare(t) else starsLayer(stars, t, 0.5f)
                        cloudsLayer(clouds.take(3), t, if (isDay) 0.16f else 0.07f)
                    }
                    Sky.Cloudy -> cloudsLayer(clouds, t, if (isDay) 0.14f else 0.06f)
                    Sky.Fog -> fogLayer(t)
                    Sky.Drizzle -> { cloudsLayer(clouds, t, 0.08f); rainLayer(streaks.take(40), t, 0.16f); beadsLayer(beads.take(10), t) }
                    Sky.Rain -> { cloudsLayer(clouds, t, 0.08f); rainLayer(streaks.take(90), t, 0.22f); beadsLayer(beads, t) }
                    Sky.HeavyRain -> { cloudsLayer(clouds, t, 0.06f); rainLayer(streaks, t, 0.28f); beadsLayer(beads, t) }
                    Sky.Thunder -> { rainLayer(streaks.take(110), t, 0.24f); beadsLayer(beads, t); flash(t) }
                    Sky.Snow -> { cloudsLayer(clouds, t, 0.08f); snowLayer(flakes, t) }
                }
            },
        content = content,
    )
}

private fun DrawScope.glare(t: Float) {
    val c = Offset(size.width * 0.86f, size.height * 0.07f)
    val pulse = 0.85f + 0.15f * sin(t * 0.6f)
    val r = size.width * 0.75f
    drawCircle(Brush.radialGradient(listOf(Color(0x66FFF4D6).copy(alpha = 0.40f * pulse), Color.Transparent), c, r), r, c)
    val r2 = size.width * 0.16f
    drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF8E6), Color.Transparent), c, r2), r2, c)
}

private fun DrawScope.starsLayer(stars: List<Particle>, t: Float, strength: Float = 1f) {
    for (s in stars) {
        val a = (0.35f + 0.45f * sin(t * (0.8f + s.size) + s.phase)) * strength
        drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), radius = 1.1.dp.toPx() * s.size, center = Offset(s.x * size.width, s.y * size.height))
    }
}

private fun DrawScope.cloudsLayer(clouds: List<Particle>, t: Float, alpha: Float) {
    for (c in clouds) {
        val w = size.width
        val x = ((c.x + t * c.speed) % 1.4f) * w * 1.0f - w * 0.2f
        val y = c.y * size.height
        val r = w * (0.35f + 0.3f * c.size)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
    }
}

private fun DrawScope.fogLayer(t: Float) {
    for (i in 0 until 4) {
        val y = size.height * (0.15f + i * 0.22f)
        val shift = sin(t * 0.15f + i) * size.width * 0.15f
        val h = size.height * 0.16f
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent), startY = y - h, endY = y + h),
            topLeft = Offset(shift - size.width * 0.2f, y - h),
            size = androidx.compose.ui.geometry.Size(size.width * 1.4f, h * 2),
        )
    }
}

private fun DrawScope.rainLayer(drops: List<Particle>, t: Float, alpha: Float) {
    val h = size.height
    val w = size.width
    val len = 26.dp.toPx()
    val slant = 0.18f
    for (d in drops) {
        val fall = 1.6f * d.speed
        val y = ((d.y + t * fall) % 1.1f) * h - len
        val x = d.x * w * 1.1f - y * slant * 0.3f
        drawLine(
            Color.White.copy(alpha = alpha * (0.6f + 0.4f * d.size)),
            Offset(x, y), Offset(x - len * slant, y + len * d.size),
            strokeWidth = 1.2.dp.toPx() * d.size, cap = StrokeCap.Round,
        )
    }
}

/** Beads of water on the glass — most rest, a few slide down and reset. */
private fun DrawScope.beadsLayer(beads: List<Particle>, t: Float) {
    for ((i, b) in beads.withIndex()) {
        val sliding = i % 3 == 0
        val r = (3.dp.toPx() + 5.dp.toPx() * b.size)
        val y = if (sliding) ((b.y + t * 0.03f * (0.5f + b.speed)) % 1.05f) * size.height else b.y * size.height
        val center = Offset(b.x * size.width, y)
        drawCircle(Color.White.copy(alpha = 0.10f), r, center)
        drawCircle(Color.Black.copy(alpha = 0.06f), r * 0.92f, center.copy(y = center.y + r * 0.12f))
        drawCircle(Color.White.copy(alpha = 0.45f), r * 0.28f, Offset(center.x - r * 0.35f, center.y - r * 0.38f))
        if (sliding) {
            drawLine(Color.White.copy(alpha = 0.06f), Offset(center.x, center.y - r * 6), Offset(center.x, center.y - r), strokeWidth = r * 0.6f, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.snowLayer(flakes: List<Particle>, t: Float) {
    for (f in flakes) {
        val y = ((f.y + t * 0.07f * f.speed) % 1.05f) * size.height
        val x = f.x * size.width + sin(t * 0.8f + f.phase) * 14.dp.toPx() * f.speed
        drawCircle(Color.White.copy(alpha = 0.75f), 1.6.dp.toPx() * f.size + 0.8.dp.toPx(), Offset(x, y))
    }
}

private fun DrawScope.flash(t: Float) {
    val cycle = t % 9f
    val a = when {
        cycle < 0.08f -> 0.35f
        cycle < 0.16f -> 0.05f
        cycle < 0.24f -> 0.25f
        cycle < 0.6f -> 0.25f * (1f - (cycle - 0.24f) / 0.36f)
        else -> 0f
    }
    if (a > 0f) drawRect(Color.White.copy(alpha = a))
}

/** 0 at midday/midnight, rising to 1 within an hour of sunrise or sunset. */
fun duskFactor(now: Long, sunrise: Long, sunset: Long): Float {
    if (sunrise == 0L || sunset == 0L) return 0f
    val window = 75 * 60_000f
    val d = minOf(kotlin.math.abs(now - sunrise), kotlin.math.abs(now - sunset)).toFloat()
    return (1f - d / window).coerceIn(0f, 1f)
}

@Suppress("unused")
private val TwoPi = (2 * PI).toFloat()

@Composable
fun SkyBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize(), content = content)

/** The Aero app icon (sky gradient + sun behind a cloud) as a rounded badge. */
@Composable
fun AppIconBadge(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.verticalGradient(listOf(Color(0xFF3D7BE0), Color(0xFF0E2557)))),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Aero", modifier = Modifier.size(size * 1.5f))
    }
}
