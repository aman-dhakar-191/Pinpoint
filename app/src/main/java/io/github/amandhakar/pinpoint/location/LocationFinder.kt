package io.github.amandhakar.pinpoint.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer

/**
 * Reads where the phone is, for centring the map. Callers check the location permission first;
 * every call here quietly gives nothing without it.
 */
class LocationFinder(private val context: Context) {
    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)

    /** False when location is switched off for the whole phone (quick settings tile). */
    fun isLocationOn(): Boolean = manager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    /** The freshest position any provider already has, or null. */
    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        val manager = manager ?: return null
        return manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Asks for one fresh position. [onResult] gets null if none came. */
    @SuppressLint("MissingPermission")
    fun current(onResult: (Location?) -> Unit) {
        val manager = manager
        val provider = manager?.let { pickProvider(it) }
        if (manager == null || provider == null) {
            onResult(null)
            return
        }
        runCatching {
            LocationManagerCompat.getCurrentLocation(
                manager,
                provider,
                null as CancellationSignal?,
                ContextCompat.getMainExecutor(context),
                Consumer<Location> { location: Location? -> onResult(location) },
            )
        }.onFailure { onResult(null) }
    }

    private fun pickProvider(manager: LocationManager): String? {
        val enabled = manager.getProviders(true)
        val preferred = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        return preferred.firstOrNull { it in enabled } ?: enabled.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
    }
}
