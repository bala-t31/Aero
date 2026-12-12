package app.aero.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.aero.aero
import app.aero.data.AppSettings
import app.aero.data.Insights
import app.aero.data.Place
import app.aero.data.PlaceWeather
import app.aero.data.Refresh
import app.aero.data.WeatherCode
import app.aero.util.Format
import app.aero.widget.AeroWidgets
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Background refresh: keeps widgets fresh, writes the diary and sends the few alerts the user
 * switched on. Each kind of alert has its own cool-down so Aero never nags.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.aero
        runCatching { app.refreshPrimary(force = true) }
        val place = app.primaryPlace()
        val pw = place?.let { app.weather.get(it.id) }
        val s = app.settings.settings.value
        if (place != null && pw != null && System.currentTimeMillis() - pw.fetchedAt < 2 * 3_600_000L) {
            runCatching { notify(place, pw, s) }
        }
        // Refresh other saved places lightly so their widgets/cards aren't stale.
        app.visiblePlaces().drop(1).take(4).forEach { runCatching { app.weather.refresh(it) } }
        runCatching { AeroWidgets.refreshAll(applicationContext) }
        runCatching { app.updater.checkIfDue() }
        runCatching { app.autoBackupIfDue() }
        return Result.success()
    }

    private fun notify(place: Place, pw: PlaceWeather, s: AppSettings) {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val f = pw.forecast
        val today = LocalDate.now(f.zone).toEpochDay()

        fun cooled(key: String, ms: Long) = now - prefs.getLong(key, 0) > ms
        fun mark(key: String) = prefs.edit().putLong(key, now).apply()

        if (s.notifRainSoon) {
            val nc = Insights.nowcast(pw, s, now)
            val slots = f.upcomingSlots(now).take(5)
            val dryNow = !WeatherCode.isWet(f.current.code) && (slots.firstOrNull()?.precip ?: 0.0) < 0.1
            if (nc.anyRain && dryNow && slots.drop(1).any { it.precip >= 0.2 } && cooled("rainSoon", 3 * 3_600_000L)) {
                Notifications.rainSoon(ctx, "${nc.headline} · ${place.name}", "Grab an umbrella if you're heading out.")
                mark("rainSoon")
            }
        }

        val alerts = Insights.alerts(pw, place, s, now)
        for (a in alerts) {
            val on = when (a.key) {
                "heavy" -> s.notifHeavyRain
                "storm" -> s.notifStorm
                "heat" -> s.notifHeat
                "air" -> s.notifAir
                else -> false
            }
            if (!on) continue
            val dayKey = "alert_${a.key}_day"
            val gap = if (a.key == "storm") 6 * 3_600_000L else 20 * 3_600_000L
            if (prefs.getLong(dayKey, -1) == today && !cooled("alert_${a.key}", gap)) continue
            Notifications.alert(ctx, a.key, a.title, a.text)
            prefs.edit().putLong(dayKey, today).putLong("alert_${a.key}", now).apply()
        }

        if (s.notifSummary) {
            val hour = Instant.ofEpochMilli(now).atZone(f.zone).hour
            if (hour >= s.summaryHour && hour < s.summaryHour + 3 && prefs.getLong("summaryDay", -1) != today) {
                val d = f.today(now)
                if (d != null) {
                    Notifications.summary(
                        ctx,
                        "${WeatherCode.label(d.code)} · ${Format.temp(d.max, s)} / ${Format.temp(d.min, s)} in ${place.name}",
                        Insights.advice(pw, s, now),
                    )
                    prefs.edit().putLong("summaryDay", today).apply()
                }
            }
        }
    }

    companion object {
        private const val NAME = "aero_refresh"

        fun schedule(context: Context, refresh: Refresh) {
            val wm = WorkManager.getInstance(context)
            if (refresh == Refresh.Manual) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(refresh.minutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(refresh.name)
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
