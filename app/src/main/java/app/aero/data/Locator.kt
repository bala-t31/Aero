package app.aero.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Finds the phone's approximate location without Google Play Services (city-level is plenty
 * for weather), then names it with the system Geocoder when available.
 */
class Locator(private val context: Context) {
    private val lm = context.getSystemService(LocationManager::class.java)

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun locate(): Place? {
        if (!hasPermission() || lm == null) return null
        val providers = lm.getProviders(true)
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        val fresh = if (last != null && System.currentTimeMillis() - last.time < 20 * 60_000L) last
        else withTimeoutOrNull(12_000) { fresh(providers) } ?: last
        fresh ?: return null
        return name(fresh.latitude, fresh.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fresh(providers: List<String>): Location? {
        val provider = when {
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            LocationManager.FUSED_PROVIDER in providers && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> LocationManager.FUSED_PROVIDER
            LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            else -> providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
        } ?: return null
        return suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm!!.getCurrentLocation(provider, null, context.mainExecutor) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        lm!!.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }
                }
                @Suppress("DEPRECATION")
                lm!!.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                cont.invokeOnCancellation { lm.removeUpdates(listener) }
            }
        }
    }

    private suspend fun name(lat: Double, lon: Double): Place = withContext(Dispatchers.IO) {
        val address = runCatching {
            if (!Geocoder.isPresent()) null
            else @Suppress("DEPRECATION") Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
        }.getOrNull()
        val name = address?.locality ?: address?.subAdminArea ?: address?.adminArea ?: "My location"
        Place(
            id = Place.CURRENT_ID,
            name = name,
            region = address?.adminArea.orEmpty().takeIf { it != name }.orEmpty(),
            country = address?.countryName.orEmpty(),
            lat = lat, lon = lon, isCurrent = true,
        )
    }
}
