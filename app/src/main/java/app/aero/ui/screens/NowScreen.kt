package app.aero.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aero.AppContainer
import app.aero.R
import app.aero.data.AirQuality
import app.aero.data.AppSettings
import app.aero.data.Insights
import app.aero.data.Moon
import app.aero.data.Place
import app.aero.data.PlaceWeather
import app.aero.data.WeatherCode
import app.aero.ui.components.AqiMeter
import app.aero.ui.components.Banner
import app.aero.ui.components.CardTitle
import app.aero.ui.components.Dot
import app.aero.ui.components.GlassCard
import app.aero.ui.components.GlassIconButton
import app.aero.ui.components.HourlyScrubber
import app.aero.ui.components.NowcastBars
import app.aero.ui.components.RowDivider
import app.aero.ui.components.SkyBackground
import app.aero.ui.components.SunArc
import app.aero.ui.components.TempRangeBar
import app.aero.ui.components.WeatherIcon
import app.aero.ui.components.duskFactor
import app.aero.ui.components.glassSurface
import app.aero.ui.components.pressable
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import app.aero.update.UpdateState
import app.aero.util.Format
import app.aero.util.rememberHaptics
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

private val HeroShadow = Shadow(Color.Black.copy(alpha = 0.18f), blurRadius = 18f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowScreen(
    container: AppContainer,
    settings: AppSettings,
    places: List<Place>,
    pager: PagerState,
    update: UpdateState,
    onUpdate: () -> Unit,
    onSettings: () -> Unit,
    onPlaces: () -> Unit,
    onStandby: () -> Unit,
    onDay: (Place, LocalDate) -> Unit,
    onAir: (Place) -> Unit,
    onForecast: () -> Unit,
    onDiary: () -> Unit,
) {
    val weather by container.weather.data.collectAsStateWithLifecycle()
    val page = pager.currentPage.coerceIn(0, (places.size - 1).coerceAtLeast(0))
    val place = places.getOrNull(page) ?: return
    val pw = weather[place.id]
    var scrub by remember(place.id) { mutableStateOf<Int?>(null) }

    val now = System.currentTimeMillis()
    val f = pw?.forecast
    val hours = f?.upcoming(now, 24).orEmpty()
    val shown = scrub?.let { hours.getOrNull(it) }
    val code = shown?.code ?: f?.current?.code ?: 2
    val isDay = shown?.isDay ?: f?.current?.isDay ?: true
    val today = f?.today(now)
    val dusk = if (today != null) duskFactor(shown?.time ?: now, today.sunrise, today.sunset) else 0f

    SkyBackground(WeatherCode.sky(code), isDay, dusk, settings.animatedSky, Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { places.getOrNull(it)?.id ?: it }) { p ->
            val pl = places.getOrNull(p) ?: return@HorizontalPager
            PlacePage(
                container = container,
                settings = settings,
                place = pl,
                pw = weather[pl.id],
                pageCount = places.size,
                pageIndex = p,
                scrub = if (p == page) scrub else null,
                onScrub = { scrub = it },
                update = update, onUpdate = onUpdate,
                onSettings = onSettings, onPlaces = onPlaces, onStandby = onStandby,
                onDay = { onDay(pl, it) }, onAir = { onAir(pl) }, onForecast = onForecast, onDiary = onDiary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacePage(
    container: AppContainer,
    settings: AppSettings,
    place: Place,
    pw: PlaceWeather?,
    pageCount: Int,
    pageIndex: Int,
    scrub: Int?,
    onScrub: (Int?) -> Unit,
    update: UpdateState,
    onUpdate: () -> Unit,
    onSettings: () -> Unit,
    onPlaces: () -> Unit,
    onStandby: () -> Unit,
    onDay: (LocalDate) -> Unit,
    onAir: () -> Unit,
    onForecast: () -> Unit,
    onDiary: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val loading by container.weather.loading.collectAsStateWithLifecycle()
    val errors by container.weather.errors.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val insets = WindowInsets.systemBars.asPaddingValues()
    val isLoading = place.id in loading

    LaunchedEffect(place.id) {
        if (container.weather.isStale(place.id)) container.weather.refresh(place)
    }

    PullToRefreshBox(
        isRefreshing = isLoading && pw != null,
        onRefresh = {
            haptics.click()
            scope.launch {
                if (place.isCurrent) container.refreshPrimary(force = true) else container.weather.refresh(place, force = true)
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = insets.calculateTopPadding() + 10.dp,
                bottom = insets.calculateBottomPadding() + 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { Header(place, pageCount, pageIndex, onPlaces, onStandby, onSettings) }

            if (pw == null) {
                item(key = "empty") {
                    val err = errors[place.id]
                    Column(Modifier.fillMaxWidth().padding(top = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (err != null && !isLoading) "Couldn't load the weather" else "Reading the sky…",
                            style = AeroType.title, color = Color.White,
                        )
                        if (err != null && !isLoading) {
                            Spacer(Modifier.height(6.dp))
                            Text("Check your connection and try again.", style = AeroType.caption, color = Color.White.copy(alpha = 0.8f))
                            Spacer(Modifier.height(16.dp))
                            Box(
                                Modifier
                                    .glassSurface(CircleShape)
                                    .pressable(onPress = { haptics.click() }) { scope.launch { container.weather.refresh(place, force = true) } }
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                            ) { Text("Try again", style = AeroType.bodyStrong, color = Aero.colors.textPrimary) }
                        }
                    }
                }
                return@LazyColumn
            }

            val f = pw.forecast
            val now = System.currentTimeMillis()
            val hours = f.upcoming(now, 24)
            val shown = scrub?.let { hours.getOrNull(it) }
            val today = f.today(now)

            item(key = "hero") { Hero(pw, settings, shown?.let { HourView(it.time, it.temp, it.feels, it.code, it.pop) }, onBackToNow = { onScrub(null) }) }

            item(key = "advice") { AdviceLine(Insights.advice(pw, settings, now)) }

            item(key = "diaryLine") {
                val line by produceState<String?>(null, pw.fetchedAt, place.diaryKey) {
                    value = runCatching { Insights.diaryLine(pw, place, container.database.days(), settings) }.getOrNull()
                }
                AnimatedVisibility(line != null, enter = fadeIn(), exit = fadeOut()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable(pressedScale = 0.98f, onPress = { haptics.tick() }, onClick = onDiary)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_diary), null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(line.orEmpty(), style = AeroType.caption, color = Color.White.copy(alpha = 0.9f))
                    }
                }
            }

            val alerts = Insights.alerts(pw, place, settings, now)
            alerts.forEach { a ->
                item(key = "alert_${a.key}") {
                    Banner(R.drawable.ic_warning, a.title, a.text + "\nMade by Aero from the forecast — not an official warning.", "", color = Aero.colors.warning) { }
                }
            }

            if (update is UpdateState.Available || update is UpdateState.Ready || update is UpdateState.Downloading) {
                item(key = "update") {
                    val (title, action) = when (update) {
                        is UpdateState.Ready -> "Aero ${update.update.version} is ready" to "Install"
                        is UpdateState.Downloading -> "Downloading Aero ${update.update.version}…" to ""
                        is UpdateState.Available -> "Aero ${update.update.version} is here" to "Update"
                        else -> "" to ""
                    }
                    Banner(R.drawable.ic_download, title, "Tap to update — your places and diary stay.", action, onClick = onUpdate)
                }
            }

            item(key = "nowcast") { NowcastCard(pw, settings) }

            item(key = "hourly") {
                GlassCard(Modifier.fillMaxWidth()) {
                    CardTitle("Next 24 hours", trailing = if (scrub != null) "Now" else "Drag to explore", onTrailing = if (scrub != null) ({ onScrub(null) }) else null)
                    Spacer(Modifier.height(10.dp))
                    HourlyScrubber(hours, f.zone, settings, scrub, onScrub)
                }
            }

            item(key = "days") {
                val days = f.days.filter { today == null || it.date >= today.date }.take(5)
                val wMin = f.days.minOfOrNull { it.min } ?: 0.0
                val wMax = f.days.maxOfOrNull { it.max } ?: 1.0
                GlassCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                    Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp)) {
                        CardTitle("Coming days", trailing = "10-day", onTrailing = onForecast)
                    }
                    days.forEachIndexed { i, d ->
                        if (i > 0) RowDivider()
                        DayRow(
                            label = Format.weekday(d.date, today?.date ?: d.date),
                            code = d.code, pop = d.pop, min = d.min, max = d.max,
                            weekMin = wMin, weekMax = wMax, settings = settings,
                            now = if (i == 0 && today != null && d.date == today.date) f.current.temp else null,
                        ) { onDay(d.date) }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            pw.air?.usAqi?.let { aqi ->
                item(key = "air") { AirCard(aqi, pw, onAir) }
            }

            if (today != null) item(key = "sun") { SunCard(pw, settings, now) }

            item(key = "details") { DetailsGrid(pw, settings) }

            item(key = "footer") {
                Text(
                    "Updated ${Format.ago(pw.fetchedAt)} · Weather data by Open-Meteo",
                    style = AeroType.caption, color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private data class HourView(val time: Long, val temp: Double, val feels: Double, val code: Int, val pop: Int)

@Composable
private fun Header(place: Place, pageCount: Int, pageIndex: Int, onPlaces: () -> Unit, onStandby: () -> Unit, onSettings: () -> Unit) {
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .pressable(pressedScale = 0.97f, onPress = { haptics.click() }, onClick = onPlaces),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (place.isCurrent) {
                    Icon(painterResource(R.drawable.ic_near_me), null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Column {
                    Text(
                        place.name, style = AeroType.title.copy(fontSize = 24.sp, lineHeight = 28.sp, shadow = HeroShadow),
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (place.isCurrent) "My location" else place.subtitle.ifBlank { " " },
                        style = AeroType.caption, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlassIconButton(R.drawable.ic_clock, "Standby", onStandby, size = 44.dp)
            Spacer(Modifier.width(10.dp))
            GlassIconButton(R.drawable.ic_settings, "Settings", onSettings, size = 44.dp)
        }
        if (pageCount > 1) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(pageCount.coerceAtMost(10)) { i ->
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (i == pageIndex) 7.dp else 6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (i == pageIndex) 0.95f else 0.4f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Hero(pw: PlaceWeather, s: AppSettings, hour: HourView?, onBackToNow: () -> Unit) {
    val f = pw.forecast
    val c = f.current
    val today = f.today()
    val temp = hour?.temp ?: c.temp
    val code = hour?.code ?: c.code
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = hour?.let { "At ${Format.time(it.time, f.zone, s)}" } ?: "Now",
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            label = "heroWhen",
        ) { label ->
            Text(label.uppercase(), style = AeroType.label, color = Color.White.copy(alpha = 0.85f))
        }
        Text(
            Format.temp(temp, s),
            style = AeroType.heroThin.copy(shadow = HeroShadow),
            color = Color.White,
            modifier = Modifier.padding(start = 18.dp),
        )
        Text(WeatherCode.label(code), style = AeroType.title.copy(shadow = HeroShadow), color = Color.White)
        Spacer(Modifier.height(4.dp))
        if (hour == null) {
            if (today != null) {
                Text(
                    "H ${Format.temp(today.max, s)}   L ${Format.temp(today.min, s)}",
                    style = AeroType.subhead, color = Color.White.copy(alpha = 0.9f),
                )
            }
            Text(
                "Feels like ${Format.temp(c.feels, s)} · ${Insights.feelsLine(c)}",
                style = AeroType.caption, color = Color.White.copy(alpha = 0.8f),
            )
        } else {
            Text(
                "Feels like ${Format.temp(hour.feels, s)} · ${hour.pop}% chance of rain",
                style = AeroType.subhead, color = Color.White.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .glassSurface(CircleShape)
                    .pressable(onPress = { haptics.click() }, onClick = onBackToNow)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) { Text("Back to now", style = AeroType.caption, color = Aero.colors.textPrimary) }
        }
    }
}

@Composable
private fun AdviceLine(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_umbrella), null, tint = Aero.colors.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = AeroType.subhead, color = Aero.colors.textPrimary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun NowcastCard(pw: PlaceWeather, s: AppSettings) {
    val c = Aero.colors
    val nc = Insights.nowcast(pw, s)
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_drop), null, tint = if (nc.anyRain) Color(0xFF4FA3FF) else c.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(nc.headline, style = AeroType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
        }
        if (nc.anyRain) {
            Spacer(Modifier.height(14.dp))
            NowcastBars(nc.slots)
        }
    }
}

@Composable
fun DayRow(
    label: String,
    code: Int,
    pop: Int,
    min: Double,
    max: Double,
    weekMin: Double,
    weekMax: Double,
    settings: AppSettings,
    now: Double? = null,
    onClick: () -> Unit,
) {
    val c = Aero.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AeroType.body, color = c.textPrimary, modifier = Modifier.width(92.dp), maxLines = 1)
        Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WeatherIcon(code, true, 26.dp)
            if (pop >= 20) Text("$pop%", style = AeroType.caption.copy(fontSize = 11.sp, lineHeight = 12.sp), color = Color(0xFF4FA3FF))
        }
        Spacer(Modifier.width(10.dp))
        Text(Format.temp(min, settings), style = AeroType.subhead, color = c.textSecondary, modifier = Modifier.width(38.dp), textAlign = TextAlign.End)
        Spacer(Modifier.width(10.dp))
        TempRangeBar(min, max, weekMin, weekMax, Modifier.weight(1f), now = now)
        Spacer(Modifier.width(10.dp))
        Text(Format.temp(max, settings), style = AeroType.subhead, color = c.textPrimary, modifier = Modifier.width(38.dp))
    }
}

@Composable
private fun AirCard(aqi: Int, pw: PlaceWeather, onAir: () -> Unit) {
    val c = Aero.colors
    val band = AirQuality.band(aqi)
    val haptics = rememberHaptics()
    GlassCard(Modifier.fillMaxWidth().pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onAir)) {
        CardTitle("Air quality", trailing = "Details")
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$aqi", style = AeroType.bigValue, color = c.textPrimary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.padding(bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(Color(band.color))
                    Spacer(Modifier.width(6.dp))
                    Text(band.label, style = AeroType.bodyStrong, color = c.textPrimary)
                }
                pw.air?.pm25?.let { Text("PM2.5 ${it.roundToInt()} µg/m³ · US AQI", style = AeroType.caption, color = c.textSecondary) }
            }
        }
        Spacer(Modifier.height(10.dp))
        AqiMeter(aqi)
        Spacer(Modifier.height(10.dp))
        Text(band.advice, style = AeroType.caption, color = c.textSecondary)
    }
}

@Composable
private fun SunCard(pw: PlaceWeather, s: AppSettings, now: Long) {
    val c = Aero.colors
    val f = pw.forecast
    val today = f.today(now) ?: return
    val tomorrow = f.days.firstOrNull { it.date == today.date.plusDays(1) }
    val moon = Moon.phase(now)
    val isDay = now in today.sunrise..today.sunset
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle("Sun & moon")
        Spacer(Modifier.height(6.dp))
        SunArc(today.sunrise, today.sunset, now)
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Sunrise", style = AeroType.caption, color = c.textSecondary)
                Text(Format.time(if (now > today.sunset && tomorrow != null) tomorrow.sunrise else today.sunrise, f.zone, s), style = AeroType.bodyStrong, color = c.textPrimary)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Sunset", style = AeroType.caption, color = c.textSecondary)
                Text(Format.time(today.sunset, f.zone, s), style = AeroType.bodyStrong, color = c.textPrimary)
            }
        }
        Spacer(Modifier.height(10.dp))
        val line = when {
            isDay && today.sunset - now in 0..90 * 60_000L -> "Golden hour now — sunset in ${Format.duration((today.sunset - now) / 1000)}"
            isDay -> "Golden hour from ${Format.time(today.sunset - 60 * 60_000L, f.zone, s)} · ${Format.duration((today.daylight).toLong())} of daylight"
            now < today.sunrise -> "Sunrise in ${Format.duration((today.sunrise - now) / 1000)}"
            tomorrow != null -> "Sunrise in ${Format.duration((tomorrow.sunrise - now) / 1000)}"
            else -> "${Format.duration(today.daylight.toLong())} of daylight today"
        }
        Text(line, style = AeroType.caption, color = c.textSecondary)
        Spacer(Modifier.height(12.dp))
        RowDivider(0.dp)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonGlyph(moon.age)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(moon.name, style = AeroType.bodyStrong, color = c.textPrimary)
                val full = Instant.ofEpochMilli(Moon.nextFull(now)).atZone(f.zone).toLocalDate()
                Text("${moon.illumination}% lit · next full moon ${Format.weekday(full, today.date).let { if (it == "Today" || it == "Tomorrow") it.lowercase() else full.dayOfMonth.toString() + " " + full.month.name.take(3).lowercase().replaceFirstChar { ch -> ch.uppercase() } }}", style = AeroType.caption, color = c.textSecondary)
            }
        }
    }
}

/** Tiny drawn moon showing the lit fraction. */
@Composable
private fun MoonGlyph(age: Double) {
    val lit = Color(0xFFEDE6C8)
    val dark = Color(0xFF3A3F4D)
    Canvas(Modifier.size(34.dp)) {
        val r = size.minDimension / 2
        val frac = (age / 29.530588853).toFloat()
        val litAmount = (1f - cos(frac * 2 * PI).toFloat()) / 2f // 0 new → 1 full
        val waxing = frac < 0.5f
        val clip = Path().apply { addOval(Rect(0f, 0f, size.width, size.height)) }
        drawCircle(dark, r)
        clipPath(clip) {
            drawCircle(lit, r)
            // A dark disc slides off the lit one as the moon fills.
            val offset = 2 * r * litAmount * (if (waxing) -1 else 1)
            drawCircle(dark, r * 1.02f, center.copy(x = center.x + offset))
        }
    }
}

@Composable
private fun DetailsGrid(pw: PlaceWeather, s: AppSettings) {
    val f = pw.forecast
    val c = f.current
    val today = f.today()
    val uvLabel = when {
        c.uv < 3 -> "Low"
        c.uv < 6 -> "Moderate"
        c.uv < 8 -> "High"
        c.uv < 11 -> "Very high"
        else -> "Extreme"
    }
    val tiles = listOf(
        Tile("UV index", "${c.uv.roundToInt()}", "$uvLabel${today?.let { " · max ${it.uvMax.roundToInt()}" } ?: ""}"),
        Tile("Humidity", "${c.humidity}%", "Dew point ${Format.temp(c.dew, s)}"),
        Tile("Wind", "${Format.windValue(c.wind, s)}", "${s.wind.label} ${Format.compass(c.windDir)} · gusts ${Format.windValue(c.gust, s)}", c.windDir),
        Tile("Rain today", Format.rain(today?.precip ?: c.precip, s), "${today?.pop ?: 0}% chance"),
        Tile("Pressure", Format.pressure(c.pressure, s).substringBefore(' '), s.pressure.label),
        Tile("Visibility", Format.visibility(c.visibility, s).substringBefore(' '), Format.visibility(c.visibility, s).substringAfter(' ') + if (c.visibility < 2000) " · hazy" else ""),
        Tile("Cloud cover", "${c.cloud}%", when { c.cloud < 20 -> "Clear skies"; c.cloud < 60 -> "Some clouds"; else -> "Mostly cloudy" }),
        Tile("Feels like", Format.temp(c.feels, s), Insights.feelsLine(c)),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t -> DetailTile(t, Modifier.weight(1f)) }
            }
        }
    }
}

private data class Tile(val label: String, val value: String, val note: String, val windDir: Int? = null)

@Composable
private fun DetailTile(t: Tile, modifier: Modifier) {
    val c = Aero.colors
    GlassCard(modifier, padding = 16.dp) {
        Text(t.label.uppercase(), style = AeroType.label, color = c.textSecondary)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.value, style = AeroType.statValue, color = c.textPrimary, modifier = Modifier.weight(1f, fill = false))
            if (t.windDir != null) {
                Spacer(Modifier.width(8.dp))
                // Arrow points where the wind is blowing to.
                Icon(painterResource(R.drawable.ic_arrow_up), null, tint = c.accent, modifier = Modifier.size(20.dp).rotate(t.windDir + 180f))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(t.note, style = AeroType.caption, color = c.textSecondary, maxLines = 2)
    }
}
