package io.github.amandhakar.pinpoint.nav

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * While navigating, keeps the last few seconds of raw GPS and writes them down when Google
 * reroutes (see [RerouteLog]). The log stays on the phone, out of backups; Settings shows it.
 */
class RerouteRecorder(private val context: Context) {
    private val recent = ArrayDeque<Fix>()
    private var listener: LocationListenerCompat? = null

    @SuppressLint("MissingPermission") // Checked just before.
    fun start() {
        if (listener != null) return
        val manager = context.getSystemService(LocationManager::class.java) ?: return
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED) return
        val added = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) = keep(location)
        }
        runCatching {
            LocationManagerCompat.requestLocationUpdates(
                manager,
                LocationManager.GPS_PROVIDER,
                LocationRequestCompat.Builder(INTERVAL_MS).setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).build(),
                ContextCompat.getMainExecutor(context),
                added,
            )
            listener = added
        }.onFailure { Log.w(TAG, "Couldn't watch GPS", it) }
    }

    @SuppressLint("MissingPermission") // Only added after the check, and a refusal is caught.
    fun stop() {
        val added = listener ?: return
        listener = null
        recent.clear()
        val manager = context.getSystemService(LocationManager::class.java) ?: return
        runCatching { LocationManagerCompat.removeUpdates(manager, added) }
    }

    /** Google is rerouting because it thinks you've left the route. */
    fun record() {
        val time = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
        val line = RerouteLog.line(time, SystemClock.elapsedRealtime(), recent.toList())
        runCatching { file(context).writeText(RerouteLog.add(read(context), line).joinToString("\n")) }
            .onFailure { Log.w(TAG, "Couldn't save the reroute", it) }
    }

    private fun keep(location: Location) {
        val at = location.elapsedRealtimeNanos / 1_000_000
        recent.addLast(
            Fix(
                at,
                location.latitude,
                location.longitude,
                if (location.hasAccuracy()) location.accuracy else null,
                if (location.hasSpeed()) location.speed else null,
                if (location.hasBearing()) location.bearing else null,
            ),
        )
        while (recent.isNotEmpty() && at - recent.first().atMs > KEEP_MS) recent.removeFirst()
    }

    companion object {
        private const val TAG = "PinpointReroutes"
        private const val INTERVAL_MS = 1_000L
        private const val KEEP_MS = 15_000L

        private fun file(context: Context) = File(context.noBackupFilesDir, "reroutes.txt")

        /** Saved reroutes, oldest first. */
        fun read(context: Context): List<String> =
            runCatching { file(context).readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    }
}
