package app.aero

import android.app.Application
import android.content.Context
import android.net.Uri
import app.aero.data.Backup
import app.aero.data.Locator
import app.aero.data.Place
import app.aero.data.PlacesStore
import app.aero.data.Radar
import app.aero.data.SettingsStore
import app.aero.data.WeatherRepo
import app.aero.data.db.AeroDatabase
import app.aero.service.Notifications
import app.aero.service.RefreshWorker
import app.aero.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AeroApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        container = AppContainer(this)
        RefreshWorker.schedule(this, container.settings.settings.value.refresh)
    }
}

/** Simple manual dependency container. */
class AppContainer(val appContext: Context) {
    private val context = appContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(context)
    val places = PlacesStore(context)
    val database: AeroDatabase = AeroDatabase.build(context)
    val weather = WeatherRepo(context, database.days())
    val locator = Locator(context)
    val radar = Radar()
    val backup = Backup(context, database, settings, places)
    val updater = Updater(context)

    fun visiblePlaces(): List<Place> = places.visible(settings.settings.value.useLocation)

    fun primaryPlace(): Place? = places.primary(settings.settings.value.useLocation)

    /** Re-locates (when allowed) and refreshes the primary place. Used by the app and the worker. */
    suspend fun refreshPrimary(force: Boolean = false, relocate: Boolean = true) {
        val s = settings.settings.value
        if (s.useLocation && relocate && locator.hasPermission()) {
            locator.locate()?.let { places.setCurrent(it) }
        }
        primaryPlace()?.let { weather.refresh(it, force) }
    }

    /** Rewrites the chosen backup file once a day when auto-backup is on. */
    suspend fun autoBackupIfDue() {
        val s = settings.settings.value
        if (!s.autoBackup || s.backupUri.isEmpty()) return
        if (System.currentTimeMillis() - s.lastBackupAt < 20 * 3_600_000L) return
        backup.write(Uri.parse(s.backupUri))
    }
}

val Context.aero: AppContainer
    get() = (applicationContext as AeroApp).container
