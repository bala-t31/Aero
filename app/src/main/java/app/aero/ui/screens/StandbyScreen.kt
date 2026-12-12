package app.aero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aero.data.AppSettings
import app.aero.data.Insights
import app.aero.data.Place
import app.aero.data.PlaceWeather
import app.aero.data.WeatherCode
import app.aero.ui.components.SkyBackground
import app.aero.ui.components.WeatherIcon
import app.aero.ui.components.duskFactor
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A calm bedside / desk display: big clock, the weather, and the next thing worth knowing.
 * Keeps the screen on while open; tap anywhere to leave.
 */
@Composable
fun StandbyScreen(place: Place?, pw: PlaceWeather?, settings: AppSettings, onClose: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - (value % 1000))
        }
    }
    val f = pw?.forecast
    val today = f?.today(now)
    val code = f?.current?.code ?: 0
    val isDay = f?.current?.isDay ?: false
    val dusk = if (today != null) duskFactor(now, today.sunrise, today.sunset) else 0f
    val time = remember(now, settings.clock24) {
        DateTimeFormatter.ofPattern(if (settings.clock24) "HH:mm" else "h:mm", Locale.US).format(LocalDateTime.now())
    }
    val date = remember(now / 60_000) { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US).format(LocalDateTime.now()) }

    SkyBackground(WeatherCode.sky(code), isDay, dusk, settings.animatedSky, Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
                .safeDrawingPadding()
                .padding(28.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth > maxHeight
                val clockSize = if (wide) (maxHeight.value * 0.42f).sp else (maxWidth.value * 0.28f).sp
                if (wide) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1.3f)) {
                            Clock(time, date, clockSize)
                        }
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) { WeatherBlock(place, pw, settings) }
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                        Clock(time, date, clockSize)
                        Spacer(Modifier.height(40.dp))
                        WeatherBlock(place, pw, settings)
                    }
                }
                Text(
                    "Tap to close",
                    style = AeroType.caption, color = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun Clock(time: String, date: String, size: androidx.compose.ui.unit.TextUnit) {
    Text(time, style = AeroType.clock.copy(fontSize = size, lineHeight = size, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraLight), color = Color.White)
    Text(date, style = AeroType.title, color = Color.White.copy(alpha = 0.8f))
}

@Composable
private fun WeatherBlock(place: Place?, pw: PlaceWeather?, s: AppSettings) {
    if (pw == null || place == null) {
        Text("Weather loading…", style = AeroType.body, color = Color.White.copy(alpha = 0.7f))
        return
    }
    val f = pw.forecast
    val today = f.today()
    Row(verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(f.current.code, f.current.isDay, 64.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(Format.temp(f.current.temp, s), style = AeroType.bigValue.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Light), color = Color.White)
            Text("${WeatherCode.label(f.current.code)} · ${place.name}", style = AeroType.subhead, color = Color.White.copy(alpha = 0.85f))
        }
    }
    Spacer(Modifier.height(12.dp))
    if (today != null) {
        Text("H ${Format.temp(today.max, s)}  ·  L ${Format.temp(today.min, s)}", style = AeroType.subhead, color = Color.White.copy(alpha = 0.8f))
    }
    Spacer(Modifier.height(4.dp))
    Text(Insights.nowcast(pw, s).headline, style = AeroType.caption, color = Color.White.copy(alpha = 0.7f))
}
