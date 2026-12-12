package app.aero.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aero.AppContainer
import app.aero.R
import app.aero.data.AppSettings
import app.aero.data.OpenMeteo
import app.aero.data.Place
import app.aero.data.WeatherCode
import app.aero.ui.components.AeroCard
import app.aero.ui.components.GlassIconButton
import app.aero.ui.components.Label
import app.aero.ui.components.RowDivider
import app.aero.ui.components.SheetPage
import app.aero.ui.components.SwitchRow
import app.aero.ui.components.WeatherIcon
import app.aero.ui.components.pressable
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import app.aero.util.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/** Saved places: search for a city, add, remove, pin to the top, and the "my location" switch. */
@Composable
fun PlacesSheet(
    container: AppContainer,
    settings: AppSettings,
    places: List<Place>,
    autoFocus: Boolean,
    onOpen: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val c = Aero.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val weather by container.weather.data.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<OpenMeteo.GeoResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(300)
        searching = true
        val r = runCatching { OpenMeteo.search(query) }
        searchError = r.isFailure
        results = r.getOrDefault(emptyList())
        searching = false
    }
    LaunchedEffect(Unit) {
        if (autoFocus) runCatching { focus.requestFocus() }
        places.forEach { p -> if (container.weather.isStale(p.id, 60 * 60_000L)) launch { container.weather.refresh(p) } }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) {
            container.settings.update { it.copy(useLocation = true) }
            scope.launch { container.refreshPrimary(force = true) }
        }
    }

    SheetPage(title = "Places", subtitle = "Swipe between them on the Now screen", onBack = onBack) {
        item(key = "search") {
            run {
                AeroCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_search), null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("Search for a city", style = AeroType.body, color = c.textTertiary)
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = AeroType.body.copy(color = c.textPrimary),
                                cursorBrush = SolidColor(c.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                painterResource(R.drawable.ic_close), "Clear", tint = c.textSecondary,
                                modifier = Modifier.size(20.dp).pressable(onPress = { haptics.tick() }) { query = "" },
                            )
                        }
                    }
                }
            }
        }

        if (query.trim().length >= 2) {
            item(key = "results") {
                AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                    when {
                        searching && results.isEmpty() -> Text("Searching…", style = AeroType.subhead, color = c.textSecondary, modifier = Modifier.padding(18.dp))
                        searchError -> Text("Couldn't search right now. Check your connection.", style = AeroType.subhead, color = c.textSecondary, modifier = Modifier.padding(18.dp))
                        results.isEmpty() -> Text("No places found.", style = AeroType.subhead, color = c.textSecondary, modifier = Modifier.padding(18.dp))
                        else -> results.forEachIndexed { i, r ->
                            if (i > 0) RowDivider()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pressable(pressedScale = 0.98f, onPress = { haptics.confirm() }) {
                                        val p = Place(UUID.randomUUID().toString().take(8), r.name, r.region, r.country, r.lat, r.lon)
                                        container.places.add(p)
                                        query = ""
                                        scope.launch { container.weather.refresh(p) }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, style = AeroType.body, color = c.textPrimary)
                                    Text(listOf(r.region, r.country).filter { it.isNotBlank() }.joinToString(", "), style = AeroType.caption, color = c.textSecondary)
                                }
                                Icon(painterResource(R.drawable.ic_add), "Add", tint = c.accent, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }

        item(key = "locLabel") { Label("MY LOCATION") }
        item(key = "loc") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Use my location",
                    if (container.locator.hasPermission()) "Weather for wherever you are, first in the list" else "Needs location permission (approximate is enough)",
                    settings.useLocation && container.locator.hasPermission(),
                ) { on ->
                    if (on && !container.locator.hasPermission()) {
                        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    } else {
                        container.settings.update { it.copy(useLocation = on) }
                        if (on) scope.launch { container.refreshPrimary(force = true) }
                    }
                }
            }
        }

        item(key = "savedLabel") { Label("PLACES") }
        item(key = "saved") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                if (places.isEmpty()) {
                    Text("Search above to add a city.", style = AeroType.subhead, color = c.textSecondary, modifier = Modifier.padding(18.dp))
                }
                places.forEachIndexed { i, p ->
                    if (i > 0) RowDivider()
                    val pw = weather[p.id]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }) { onOpen(i) }
                            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pw != null) WeatherIcon(pw.forecast.current.code, pw.forecast.current.isDay, 34.dp) else Spacer(Modifier.size(34.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (p.isCurrent) {
                                    Icon(painterResource(R.drawable.ic_near_me), null, tint = c.accent, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(p.name, style = AeroType.bodyStrong, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                pw?.let {
                                    val d = it.forecast.today()
                                    "${WeatherCode.label(it.forecast.current.code)}${d?.let { dd -> " · H ${Format.temp(dd.max, settings)} L ${Format.temp(dd.min, settings)}" } ?: ""}"
                                } ?: (if (p.isCurrent) "My location" else p.subtitle),
                                style = AeroType.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(pw?.let { Format.temp(it.forecast.current.temp, settings) } ?: "", style = AeroType.statValue, color = c.textPrimary)
                        if (!p.isCurrent) {
                            Spacer(Modifier.width(8.dp))
                            if (i > (if (places.first().isCurrent) 1 else 0)) {
                                GlassIconButton(R.drawable.ic_arrow_up, "Move to top", { container.places.moveToTop(p.id) }, size = 34.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            GlassIconButton(R.drawable.ic_delete, "Remove", {
                                haptics.reject()
                                container.places.remove(p.id)
                                container.weather.forget(p.id)
                            }, size = 34.dp, tint = c.danger)
                        }
                    }
                }
            }
        }
        item(key = "hint") {
            Text(
                "The first place is your main one: it drives widgets, alerts and the morning summary.",
                style = AeroType.caption, color = c.textTertiary, modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
