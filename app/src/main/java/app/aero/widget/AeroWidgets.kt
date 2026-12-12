package app.aero.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.aero.MainActivity
import app.aero.aero
import app.aero.data.AppSettings
import app.aero.data.Insights
import app.aero.data.Place
import app.aero.data.PlaceWeather
import app.aero.data.WeatherCode
import app.aero.ui.components.duskFactor
import app.aero.ui.components.skyColors
import app.aero.ui.components.wxIcon
import app.aero.util.Format

object AeroWidgets {
    suspend fun refreshAll(context: Context) {
        WeatherWidget().updateAll(context)
    }
}

private val White = ColorProvider(Color.White)
private val Soft = ColorProvider(Color.White.copy(alpha = 0.78f))
private val Faint = ColorProvider(Color.White.copy(alpha = 0.6f))

/**
 * The Aero widget. Small: temperature and sky. Medium: + the next five hours.
 * Large: + the next five days and the advice line. Painted with the live sky's colours.
 */
class WeatherWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.aero
        val s = app.settings.settings.value
        val place = app.primaryPlace()
        val pw = place?.let { app.weather.get(it.id) }
        val bg = background(pw)
        provideContent { Body(place, pw, s, bg) }
    }

    private fun background(pw: PlaceWeather?): Bitmap {
        val now = System.currentTimeMillis()
        val f = pw?.forecast
        val today = f?.today(now)
        val (top, bottom) = skyColors(
            WeatherCode.sky(f?.current?.code ?: 2),
            f?.current?.isDay ?: true,
            if (today != null) duskFactor(now, today.sunrise, today.sunset) else 0f,
            darkTheme = false,
        )
        val w = 320
        val h = 320
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w * 0.3f, h.toFloat(), top.toArgb(), bottom.toArgb(), Shader.TileMode.CLAMP)
        Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        return bmp
    }

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 250.dp)
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

@Composable
private fun Body(place: Place?, pw: PlaceWeather?, s: AppSettings, bg: Bitmap) {
    val size = LocalSize.current
    val wide = size.width >= 250.dp
    val tall = size.height >= 250.dp
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(26.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Image(ImageProvider(bg), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize())
        Column(modifier = GlanceModifier.fillMaxSize().padding(14.dp)) {
            if (pw == null || place == null) {
                Text("Aero", style = TextStyle(color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.height(6.dp))
                Text("Open Aero to load the weather", style = TextStyle(color = Soft, fontSize = 12.sp))
                return@Column
            }
            val f = pw.forecast
            val c = f.current
            val today = f.today()
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(place.name, style = TextStyle(color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Text(Format.temp(c.temp, s), style = TextStyle(color = White, fontSize = if (wide) 40.sp else 36.sp, fontWeight = FontWeight.Normal))
                }
                Image(ImageProvider(wxIcon(c.code, c.isDay)), contentDescription = WeatherCode.label(c.code), modifier = GlanceModifier.size(if (wide) 40.dp else 30.dp))
            }
            if (!wide) {
                Spacer(GlanceModifier.defaultWeight())
                Text(WeatherCode.label(c.code), style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                if (today != null) Text("H ${Format.temp(today.max, s)} L ${Format.temp(today.min, s)}", style = TextStyle(color = Soft, fontSize = 11.sp), maxLines = 1)
            } else {
                Text(
                    "${WeatherCode.label(c.code)}${today?.let { " · H ${Format.temp(it.max, s)} L ${Format.temp(it.min, s)}" } ?: ""}",
                    style = TextStyle(color = Soft, fontSize = 12.sp), maxLines = 1,
                )
                Spacer(GlanceModifier.defaultWeight())
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    f.upcoming(count = 6).drop(1).take(5).forEach { h ->
                        Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Format.hour(h.time, f.zone, s), style = TextStyle(color = Faint, fontSize = 10.sp, textAlign = TextAlign.Center), maxLines = 1)
                            Image(ImageProvider(wxIcon(h.code, h.isDay)), contentDescription = null, modifier = GlanceModifier.size(22.dp).padding(vertical = 2.dp))
                            Text(Format.temp(h.temp, s), style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
                        }
                    }
                }
                if (tall) {
                    Spacer(GlanceModifier.height(10.dp))
                    val days = f.days.filter { today == null || it.date > today.date }.take(4)
                    days.forEach { d ->
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(d.date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, style = TextStyle(color = White, fontSize = 12.sp), modifier = GlanceModifier.width(44.dp))
                            Image(ImageProvider(wxIcon(d.code, true)), contentDescription = null, modifier = GlanceModifier.size(18.dp))
                            Spacer(GlanceModifier.width(8.dp))
                            Text(if (d.pop >= 20) "${d.pop}%" else "", style = TextStyle(color = ColorProvider(Color(0xFFBFE0FF)), fontSize = 11.sp), modifier = GlanceModifier.defaultWeight())
                            Text("${Format.temp(d.min, s)}  ${Format.temp(d.max, s)}", style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                        }
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    Text(Insights.advice(pw, s), style = TextStyle(color = Soft, fontSize = 11.sp), maxLines = 2)
                }
            }
        }
    }
}
