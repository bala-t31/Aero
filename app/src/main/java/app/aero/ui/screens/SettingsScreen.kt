package app.aero.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aero.AppContainer
import app.aero.BuildConfig
import app.aero.R
import app.aero.data.AppSettings
import app.aero.data.Backup
import app.aero.data.PressureUnit
import app.aero.data.RainUnit
import app.aero.data.Refresh
import app.aero.data.TempUnit
import app.aero.data.ThemeMode
import app.aero.data.WindUnit
import app.aero.service.RefreshWorker
import app.aero.ui.components.ActionRow
import app.aero.ui.components.AeroCard
import app.aero.ui.components.Label
import app.aero.ui.components.RowDivider
import app.aero.ui.components.SegmentedControl
import app.aero.ui.components.SheetPage
import app.aero.ui.components.SliderRow
import app.aero.ui.components.SwitchRow
import app.aero.ui.components.pressable
import app.aero.ui.theme.AccentOptions
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroMotion
import app.aero.ui.theme.AeroType
import app.aero.util.rememberHaptics
import kotlinx.coroutines.launch

const val DEVELOPER_INSTAGRAM = "https://www.instagram.com/bala_t31/"
const val WEBSITE = "https://getaeroapp.netlify.app"
private const val GITHUB = "https://github.com/bala-t31/Aero"

@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val c = Aero.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var message by remember { mutableStateOf<String?>(null) }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME)) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            onChange { it.copy(backupUri = uri.toString(), autoBackup = true) }
            scope.launch {
                val r = container.backup.write(uri)
                message = r.fold({ "Backed up. Aero will refresh this file every day." }, { "Backup failed: ${it.message}" })
                if (r.isSuccess) haptics.confirm() else haptics.reject()
            }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val r = container.backup.restore(uri)
            if (r.isSuccess) container.backup.restart()
            else message = "Couldn't restore: ${r.exceptionOrNull()?.message}"
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) {
            onChange { it.copy(useLocation = true) }
            scope.launch { container.refreshPrimary(force = true) }
        } else message = "Location wasn't allowed. You can allow it in Android settings."
    }

    SheetPage(title = "Settings", onBack = onBack) {
        // ---------- Units ----------
        item(key = "unitsLabel") { Label("UNITS") }
        item(key = "units") {
            AeroCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                UnitPicker("Temperature", TempUnit.entries.map { it.label }, settings.temp.ordinal) { i -> onChange { it.copy(temp = TempUnit.entries[i]) } }
                Spacer(Modifier.height(16.dp))
                UnitPicker("Wind", WindUnit.entries.map { it.label }, settings.wind.ordinal) { i -> onChange { it.copy(wind = WindUnit.entries[i]) } }
                Spacer(Modifier.height(16.dp))
                UnitPicker("Pressure", PressureUnit.entries.map { it.label }, settings.pressure.ordinal) { i -> onChange { it.copy(pressure = PressureUnit.entries[i]) } }
                Spacer(Modifier.height(16.dp))
                UnitPicker("Rain", RainUnit.entries.map { it.label }, settings.rain.ordinal) { i -> onChange { it.copy(rain = RainUnit.entries[i]) } }
                Spacer(Modifier.height(16.dp))
                UnitPicker("Clock", listOf("12-hour", "24-hour"), if (settings.clock24) 1 else 0) { i -> onChange { it.copy(clock24 = i == 1) } }
            }
        }

        // ---------- Appearance ----------
        item(key = "appLabel") { Label("APPEARANCE") }
        item(key = "appearance") {
            AeroCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("Theme", style = AeroType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = ThemeMode.entries.map { it.label },
                    selected = settings.theme.ordinal,
                    onSelect = { i -> onChange { it.copy(theme = ThemeMode.entries[i]) } },
                )
                Spacer(Modifier.height(20.dp))
                Text("Accent color", style = AeroType.bodyStrong, color = c.textPrimary)
                Text(AccentOptions.getOrElse(settings.accent) { AccentOptions[0] }.name, style = AeroType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AccentOptions.forEachIndexed { i, option ->
                        val selected = i == settings.accent
                        val ring by animateFloatAsState(if (selected) 1f else 0f, AeroMotion.lively(), label = "accent")
                        Box(
                            Modifier
                                .size(38.dp)
                                .pressable(pressedScale = 0.85f, onPress = { haptics.tick() }) { onChange { it.copy(accent = i) } }
                                .border(2.dp, (if (c.isDark) option.dark else option.light).copy(alpha = ring), CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(if (c.isDark) option.dark else option.light),
                        )
                    }
                }
            }
        }
        item(key = "feel") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Living sky", "Rain on the glass, drifting clouds, stars at night", settings.animatedSky) { v -> onChange { it.copy(animatedSky = v) } }
                RowDivider()
                SwitchRow("Haptics", "Crisp taps on buttons, switches and the hourly scrubber", settings.haptics) { v -> onChange { it.copy(haptics = v) } }
            }
        }

        // ---------- Location & refresh ----------
        item(key = "locLabel") { Label("LOCATION & REFRESH") }
        item(key = "loc") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Use my location",
                    if (container.locator.hasPermission()) "Approximate location, used only to ask for the forecast" else "Needs location permission",
                    settings.useLocation && container.locator.hasPermission(),
                ) { v ->
                    if (v && !container.locator.hasPermission()) {
                        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    } else {
                        onChange { it.copy(useLocation = v) }
                        if (v) scope.launch { container.refreshPrimary(force = true) }
                    }
                }
                RowDivider()
                Column(Modifier.padding(18.dp)) {
                    Text("Background refresh", style = AeroType.body, color = c.textPrimary)
                    Text("Keeps widgets and alerts fresh. Manual saves the most battery.", style = AeroType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    SegmentedControl(
                        options = Refresh.entries.map { it.label },
                        selected = settings.refresh.ordinal,
                        onSelect = { i ->
                            onChange { it.copy(refresh = Refresh.entries[i]) }
                            RefreshWorker.schedule(context, Refresh.entries[i])
                        },
                    )
                }
            }
        }

        // ---------- Notifications ----------
        item(key = "notifLabel") { Label("NOTIFICATIONS") }
        item(key = "notif") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Rain soon", "A heads-up shortly before rain starts", settings.notifRainSoon) { v -> onChange { it.copy(notifRainSoon = v) } }
                RowDivider()
                SwitchRow("Heavy rain", "Once a day when a lot of rain is coming", settings.notifHeavyRain) { v -> onChange { it.copy(notifHeavyRain = v) } }
                RowDivider()
                SwitchRow("Storms & strong wind", "Thunderstorms nearby or gusts over 65 km/h", settings.notifStorm) { v -> onChange { it.copy(notifStorm = v) } }
                RowDivider()
                SwitchRow("Extreme heat", "When it will feel like 41°C or more", settings.notifHeat) { v -> onChange { it.copy(notifHeat = v) } }
                RowDivider()
                SwitchRow("Bad air", "When the AQI goes above 150", settings.notifAir) { v -> onChange { it.copy(notifAir = v) } }
                RowDivider()
                SwitchRow("Morning summary", "Today's weather and advice, once a morning", settings.notifSummary) { v -> onChange { it.copy(notifSummary = v) } }
                SliderRow("Summary time", settings.summaryHour, 5..11, 1, settings.notifSummary, suffix = ":00") { v -> onChange { it.copy(summaryHour = v) } }
            }
        }
        item(key = "notifNote") {
            Text(
                "Alerts are made by Aero from the forecast for your main place. They aren't official government warnings.",
                style = AeroType.caption, color = c.textTertiary, modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        // ---------- Backup ----------
        item(key = "backupLabel") { Label("BACKUP & RESTORE") }
        item(key = "backup") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow(
                    if (settings.backupUri.isEmpty()) "Back up to Google Drive" else "Change backup file",
                    "Places, weather diary and settings. Pick Drive in the file picker.",
                ) { createBackup.launch(Backup.SUGGESTED_NAME) }
                if (settings.backupUri.isNotEmpty()) {
                    RowDivider()
                    SwitchRow(
                        "Daily auto-backup",
                        if (settings.lastBackupAt > 0) "Last backup ${DateUtils.getRelativeTimeSpanString(settings.lastBackupAt)}" else "Not backed up yet",
                        settings.autoBackup,
                    ) { v -> onChange { it.copy(autoBackup = v) } }
                    RowDivider()
                    ActionRow("Back up now") {
                        scope.launch {
                            val r = container.backup.write(Uri.parse(settings.backupUri))
                            message = r.fold({ "Backed up." }, { "Backup failed — pick the file again." })
                            if (r.isSuccess) haptics.confirm() else haptics.reject()
                        }
                    }
                }
                RowDivider()
                ActionRow("Restore from backup", "Brings back places and diary from an Aero backup") { openBackup.launch(arrayOf("*/*")) }
            }
        }
        message?.let { m ->
            item(key = "message") {
                Text(m, style = AeroType.caption, color = c.accent, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            }
        }

        // ---------- Data sources ----------
        item(key = "srcLabel") { Label("DATA SOURCES") }
        item(key = "src") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow("Weather & air quality", "Open-Meteo · CC BY 4.0") { open(context, "https://open-meteo.com/") }
                RowDivider()
                ActionRow("Rain radar", "RainViewer") { open(context, "https://www.rainviewer.com/") }
                RowDivider()
                ActionRow("Map", "© OpenStreetMap contributors © CARTO") { open(context, "https://www.openstreetmap.org/copyright") }
            }
        }

        // ---------- About ----------
        item(key = "aboutLabel") { Label("ABOUT") }
        item(key = "about") { AboutCard() }
        item(key = "links") {
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow("Website", "getaeroapp.netlify.app") { open(context, WEBSITE) }
                RowDivider()
                ActionRow("Source on GitHub", "bala-t31/Aero") { open(context, GITHUB) }
                RowDivider()
                ActionRow("Check for updates", "You have ${BuildConfig.VERSION_NAME}") {
                    scope.launch {
                        container.updater.checkIfDue(force = true)
                        message = if (container.updater.state.value is app.aero.update.UpdateState.None) "You're on the latest version." else "An update is available — see Now."
                    }
                }
            }
        }
        item(key = "footer") {
            Text(
                "Aero ${BuildConfig.VERSION_NAME} · Free forever. No ads, no account.",
                style = AeroType.caption, color = c.textTertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun UnitPicker(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Text(title, style = AeroType.bodyStrong, color = Aero.colors.textPrimary)
    Spacer(Modifier.height(8.dp))
    SegmentedControl(options = options, selected = selected, onSelect = onSelect)
}

/** Developer shout-out with photo and an Instagram feedback button. */
@Composable
private fun AboutCard() {
    val c = Aero.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    AeroCard(Modifier.fillMaxWidth(), padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.developer),
                contentDescription = "Tanmoy, developer of Aero",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .border(2.dp, c.accent, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Made with ♥ by", style = AeroType.caption, color = c.textSecondary)
                Text("Tanmoy", style = AeroType.title, color = c.textPrimary)
                Text("@bala_t31", style = AeroType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Found a bug or have an idea? I read every message.", style = AeroType.caption, color = c.textSecondary)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .pressable(onPress = { haptics.click() }) { open(context, DEVELOPER_INSTAGRAM) }
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF833AB4), Color(0xFFE1306C), Color(0xFFF77737))))
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Send feedback on Instagram", style = AeroType.bodyStrong, color = Color.White)
        }
    }
}

fun open(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
