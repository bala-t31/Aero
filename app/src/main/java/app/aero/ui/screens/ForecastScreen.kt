package app.aero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aero.AppContainer
import app.aero.data.AirQuality
import app.aero.data.AppSettings
import app.aero.data.Place
import app.aero.data.PlaceWeather
import app.aero.data.WeatherCode
import app.aero.ui.components.AeroCard
import app.aero.ui.components.AqiMeter
import app.aero.ui.components.CardTitle
import app.aero.ui.components.Chip
import app.aero.ui.components.Dot
import app.aero.ui.components.MiniBars
import app.aero.ui.components.RainBlue
import app.aero.ui.components.RowDivider
import app.aero.ui.components.SheetPage
import app.aero.ui.components.TabPage
import app.aero.ui.components.WeatherIcon
import app.aero.ui.components.tempColor
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun ForecastScreen(
    container: AppContainer,
    settings: AppSettings,
    places: List<Place>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDay: (Place, LocalDate) -> Unit,
) {
    val c = Aero.colors
    val weather by container.weather.data.collectAsStateWithLifecycle()
    val place = places.getOrNull(selected) ?: return
    val pw = weather[place.id]
    LaunchedEffect(place.id) { if (container.weather.isStale(place.id)) container.weather.refresh(place) }

    TabPage(title = "10-Day", subtitle = place.name) {
        if (places.size > 1) {
            item(key = "chips") { PlaceChips(places, selected, onSelect) }
        }
        if (pw == null) {
            item { Text("Loading the forecast…", style = AeroType.body, color = c.textSecondary, modifier = Modifier.padding(8.dp)) }
            return@TabPage
        }
        val f = pw.forecast
        val today = f.today()?.date ?: LocalDate.now(f.zone)
        val days = f.days.filter { it.date >= today }
        val wMin = days.minOfOrNull { it.min } ?: 0.0
        val wMax = days.maxOfOrNull { it.max } ?: 1.0

        item(key = "list") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Spacer(Modifier.height(6.dp))
                days.forEachIndexed { i, d ->
                    if (i > 0) RowDivider()
                    DayRow(
                        label = Format.weekday(d.date, today), code = d.code, pop = d.pop, min = d.min, max = d.max,
                        weekMin = wMin, weekMax = wMax, settings = settings,
                        now = if (d.date == today) f.current.temp else null,
                    ) { onDay(place, d.date) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        item(key = "rain") {
            AeroCard(Modifier.fillMaxWidth()) {
                CardTitle("Rain chances", trailing = "Total ${Format.rain(days.sumOf { it.precip }, settings)}")
                Spacer(Modifier.height(14.dp))
                MiniBars(
                    values = days.map { it.pop.toDouble() },
                    labels = days.map { Format.weekday(it.date, today).take(3).let { l -> if (l == "Tod") "Now" else l } },
                    color = RainBlue,
                    height = 90.dp,
                )
            }
        }

        item(key = "highs") {
            AeroCard(Modifier.fillMaxWidth()) {
                CardTitle("Highs and lows")
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    days.forEach { d ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(Format.temp(d.max, settings), style = AeroType.caption, color = tempColor(d.max))
                            Spacer(Modifier.height(4.dp))
                            val span = (wMax - wMin).coerceAtLeast(1.0)
                            val topPad = ((wMax - d.max) / span * 70).dp
                            val h = ((d.max - d.min) / span * 70).coerceAtLeast(6.0).dp
                            Box(Modifier.height(78.dp)) {
                                Box(
                                    Modifier
                                        .padding(top = topPad)
                                        .width(8.dp)
                                        .height(h)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(tempColor(d.max), tempColor(d.min)))),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(Format.temp(d.min, settings), style = AeroType.caption, color = c.textSecondary)
                        }
                    }
                }
            }
        }
        item(key = "credit") {
            Text("Forecast by Open-Meteo (CC BY 4.0)", style = AeroType.caption, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PlaceChips(places: List<Place>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(places.size) { i ->
            Chip(places[i].name, i == selected) { onSelect(i) }
        }
    }
}

/** One day in detail: hour by hour plus the numbers. */
@Composable
fun DaySheet(pw: PlaceWeather?, place: Place, date: LocalDate, settings: AppSettings, onBack: () -> Unit) {
    val c = Aero.colors
    val f = pw?.forecast
    val day = f?.days?.firstOrNull { it.date == date }
    val today = f?.today()?.date ?: date
    SheetPage(title = Format.weekday(date, today).let { if (it.length <= 3) Format.longDate(date).substringBefore(',') else it }, subtitle = "${Format.longDate(date)} · ${place.name}", onBack = onBack) {
        if (f == null || day == null) {
            item { Text("No forecast for this day yet.", style = AeroType.body, color = c.textSecondary) }
            return@SheetPage
        }
        item(key = "summary") {
            AeroCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(day.code, true, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(WeatherCode.label(day.code), style = AeroType.title, color = c.textPrimary)
                        Text("Feels up to ${Format.temp(day.feelsMax, settings)}", style = AeroType.caption, color = c.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Format.temp(day.max, settings), style = AeroType.statValue, color = c.textPrimary)
                        Text(Format.temp(day.min, settings), style = AeroType.subhead, color = c.textSecondary)
                    }
                }
            }
        }
        val hours = f.hoursOn(date)
        if (hours.isNotEmpty()) item(key = "hours") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Box(Modifier.padding(start = 18.dp, top = 16.dp, end = 18.dp)) { CardTitle("Hour by hour") }
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(hours) { h ->
                        Column(Modifier.width(54.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Format.hour(h.time, f.zone, settings), style = AeroType.caption, color = c.textSecondary, maxLines = 1)
                            Spacer(Modifier.height(6.dp))
                            WeatherIcon(h.code, h.isDay, 28.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(Format.temp(h.temp, settings), style = AeroType.bodyStrong, color = c.textPrimary)
                            Text(if (h.pop >= 10) "${h.pop}%" else " ", style = AeroType.caption, color = RainBlue)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        item(key = "facts") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Fact("Rain", "${Format.rain(day.precip, settings)} · ${day.pop}% chance")
                RowDivider()
                Fact("Wind", "Up to ${Format.wind(day.windMax, settings)}, gusts ${Format.wind(day.gustMax, settings)}")
                RowDivider()
                Fact("UV index", "Max ${day.uvMax.roundToInt()}")
                RowDivider()
                Fact("Sunrise", Format.time(day.sunrise, f.zone, settings))
                RowDivider()
                Fact("Sunset", Format.time(day.sunset, f.zone, settings))
                RowDivider()
                Fact("Daylight", Format.duration(day.daylight.toLong()))
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    val c = Aero.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AeroType.body, color = c.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = AeroType.subhead, color = c.textSecondary, textAlign = TextAlign.End)
    }
}

/** Air quality in detail: AQI, what it means, pollutants and the next 24 hours. */
@Composable
fun AirSheet(pw: PlaceWeather?, place: Place, settings: AppSettings, onBack: () -> Unit) {
    val c = Aero.colors
    val air = pw?.air
    SheetPage(title = "Air quality", subtitle = place.name, onBack = onBack) {
        val aqi = air?.usAqi
        if (air == null || aqi == null) {
            item { Text("No air quality data for this place right now.", style = AeroType.body, color = c.textSecondary) }
            return@SheetPage
        }
        val band = AirQuality.band(aqi)
        item(key = "big") {
            AeroCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$aqi", style = AeroType.hero, color = c.textPrimary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.padding(bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(Color(band.color), 10.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(band.label, style = AeroType.bodyStrong, color = c.textPrimary)
                        }
                        Text("US AQI", style = AeroType.caption, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                AqiMeter(aqi)
                Spacer(Modifier.height(12.dp))
                Text(band.advice, style = AeroType.subhead, color = c.textPrimary)
            }
        }
        item(key = "pollutants") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Box(Modifier.padding(start = 18.dp, top = 16.dp, bottom = 4.dp)) { CardTitle("Pollutants (µg/m³)") }
                listOf(
                    "PM2.5 · fine particles" to air.pm25,
                    "PM10 · dust" to air.pm10,
                    "NO₂ · traffic fumes" to air.no2,
                    "O₃ · ozone" to air.o3,
                    "SO₂ · sulphur dioxide" to air.so2,
                    "CO · carbon monoxide" to air.co,
                ).filter { it.second != null }.forEachIndexed { i, (label, v) ->
                    if (i > 0) RowDivider()
                    Fact(label, "${v!!.roundToInt()}")
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (air.hourly.size >= 6) item(key = "next") {
            val f = pw.forecast
            AeroCard(Modifier.fillMaxWidth()) {
                CardTitle("Next 24 hours")
                Spacer(Modifier.height(14.dp))
                val pts = air.hourly.take(24)
                MiniBars(
                    values = pts.map { it.second.toDouble() },
                    labels = pts.mapIndexed { i, p -> if (i % 6 == 0) Format.hour(p.first, f.zone, settings) else "" },
                    color = Color(AirQuality.band(pts.maxOf { it.second }).color),
                    height = 90.dp,
                )
            }
        }
        item(key = "credit") {
            Text(
                "Modelled air quality from Open-Meteo (CAMS). Values are estimates for the area, not a nearby station.",
                style = AeroType.caption, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
