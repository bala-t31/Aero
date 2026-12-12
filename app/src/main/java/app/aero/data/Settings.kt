package app.aero.data

import android.content.Context
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }
enum class TempUnit(val label: String) { C("°C"), F("°F") }
enum class WindUnit(val label: String) { Kmh("km/h"), Mph("mph"), Ms("m/s"), Kn("kn") }
enum class PressureUnit(val label: String) { Hpa("hPa"), InHg("inHg"), MmHg("mmHg") }
enum class RainUnit(val label: String) { Mm("mm"), In("in") }

/** How often Aero refreshes in the background (keeps widgets and alerts fresh). */
enum class Refresh(val label: String, val minutes: Int) {
    M30("30 min", 30), H1("1 hour", 60), H3("3 hours", 180), Manual("Manual", 0)
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val accent: Int = 0,
    val haptics: Boolean = true,
    val animatedSky: Boolean = true,
    // Units
    val temp: TempUnit = TempUnit.C,
    val wind: WindUnit = WindUnit.Kmh,
    val pressure: PressureUnit = PressureUnit.Hpa,
    val rain: RainUnit = RainUnit.Mm,
    val clock24: Boolean = false,
    // Location & refresh
    val useLocation: Boolean = true,
    val refresh: Refresh = Refresh.H1,
    // Notifications — only a few, each with its own switch.
    val notifRainSoon: Boolean = true,
    val notifHeavyRain: Boolean = true,
    val notifStorm: Boolean = false,
    val notifHeat: Boolean = false,
    val notifAir: Boolean = false,
    val notifSummary: Boolean = false,
    val summaryHour: Int = 7,
    // Backup
    val autoBackup: Boolean = false,
    val backupUri: String = "",
    val lastBackupAt: Long = 0,
    // Bookkeeping
    val onboarded: Boolean = false,
    val lastSeenVersion: String = "",
)

/** Global switch read by Haptics so every tap respects the setting. */
object HapticsConfig {
    @Volatile var enabled: Boolean = true
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val system24 = DateFormat.is24HourFormat(context)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        HapticsConfig.enabled = _settings.value.haptics
    }

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        HapticsConfig.enabled = s.haptics
        prefs.edit()
            .putString("theme", s.theme.name)
            .putInt("accent", s.accent)
            .putBoolean("haptics", s.haptics)
            .putBoolean("animatedSky", s.animatedSky)
            .putString("temp", s.temp.name)
            .putString("wind", s.wind.name)
            .putString("pressure", s.pressure.name)
            .putString("rain", s.rain.name)
            .putBoolean("clock24", s.clock24)
            .putBoolean("useLocation", s.useLocation)
            .putString("refresh", s.refresh.name)
            .putBoolean("notifRainSoon", s.notifRainSoon)
            .putBoolean("notifHeavyRain", s.notifHeavyRain)
            .putBoolean("notifStorm", s.notifStorm)
            .putBoolean("notifHeat", s.notifHeat)
            .putBoolean("notifAir", s.notifAir)
            .putBoolean("notifSummary", s.notifSummary)
            .putInt("summaryHour", s.summaryHour)
            .putBoolean("autoBackup", s.autoBackup)
            .putString("backupUri", s.backupUri)
            .putLong("lastBackupAt", s.lastBackupAt)
            .putBoolean("onboarded", s.onboarded)
            .putString("lastSeenVersion", s.lastSeenVersion)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        runCatching { enumValueOf<E>(prefs.getString(key, default.name)!!) }.getOrDefault(default)

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = enumPref("theme", d.theme),
            accent = prefs.getInt("accent", d.accent),
            haptics = prefs.getBoolean("haptics", d.haptics),
            animatedSky = prefs.getBoolean("animatedSky", d.animatedSky),
            temp = enumPref("temp", d.temp),
            wind = enumPref("wind", d.wind),
            pressure = enumPref("pressure", d.pressure),
            rain = enumPref("rain", d.rain),
            clock24 = prefs.getBoolean("clock24", system24),
            useLocation = prefs.getBoolean("useLocation", d.useLocation),
            refresh = enumPref("refresh", d.refresh),
            notifRainSoon = prefs.getBoolean("notifRainSoon", d.notifRainSoon),
            notifHeavyRain = prefs.getBoolean("notifHeavyRain", d.notifHeavyRain),
            notifStorm = prefs.getBoolean("notifStorm", d.notifStorm),
            notifHeat = prefs.getBoolean("notifHeat", d.notifHeat),
            notifAir = prefs.getBoolean("notifAir", d.notifAir),
            notifSummary = prefs.getBoolean("notifSummary", d.notifSummary),
            summaryHour = prefs.getInt("summaryHour", d.summaryHour),
            autoBackup = prefs.getBoolean("autoBackup", d.autoBackup),
            backupUri = prefs.getString("backupUri", d.backupUri) ?: "",
            lastBackupAt = prefs.getLong("lastBackupAt", d.lastBackupAt),
            onboarded = prefs.getBoolean("onboarded", d.onboarded),
            lastSeenVersion = prefs.getString("lastSeenVersion", d.lastSeenVersion) ?: "",
        )
    }
}
