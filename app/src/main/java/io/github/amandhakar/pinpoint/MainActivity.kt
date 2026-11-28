package io.github.amandhakar.pinpoint

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.NavigationView
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.LocationFinder
import io.github.amandhakar.pinpoint.location.locationAccess
import io.github.amandhakar.pinpoint.location.mustUseSettings
import io.github.amandhakar.pinpoint.nav.Guide
import io.github.amandhakar.pinpoint.ui.MapActions
import io.github.amandhakar.pinpoint.ui.MapScreen
import io.github.amandhakar.pinpoint.ui.NavPhase
import io.github.amandhakar.pinpoint.ui.PinpointMap
import io.github.amandhakar.pinpoint.ui.PinpointState
import io.github.amandhakar.pinpoint.ui.PinpointTheme

class MainActivity : AppCompatActivity(), MapActions, Guide.Listener {
    private lateinit var navigationView: NavigationView
    private lateinit var map: PinpointMap
    private lateinit var guide: Guide
    private lateinit var finder: LocationFinder
    private val state = PinpointState()
    private val prefs by lazy { getSharedPreferences("pinpoint", MODE_PRIVATE) }
    private var centredOnMe = false

    private val locationRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshLocation()
        }
    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        navigationView = NavigationView(this)
        navigationView.onCreate(savedInstanceState)
        map = PinpointMap(navigationView)
        map.onLongPress = ::dropPin
        guide = Guide(this, this)
        finder = LocationFinder(this)

        setContent {
            PinpointTheme {
                MapScreen(navigationView, state, BuildConfig.HAS_MAPS_KEY, this)
            }
        }

        refreshLocation()
        // Ask once on first launch. After that the card's button asks.
        if (state.access == LocationAccess.NONE && !askedForLocation()) requestLocation()
    }

    // --- Location ---------------------------------------------------------------------------

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun askedForLocation() = prefs.getBoolean(KEY_ASKED_LOCATION, false)

    private fun refreshLocation() {
        val access = locationAccess(
            fineGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            coarseGranted = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
        )
        state.access = access
        state.locationOn = finder.isLocationOn()
        state.mustUseSettings = mustUseSettings(
            access = access,
            askedBefore = askedForLocation(),
            showRationale = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION),
        )
        map.showMyLocation(access != LocationAccess.NONE)
        if (access != LocationAccess.NONE && state.locationOn && !centredOnMe) {
            centredOnMe = true
            finder.lastKnown()?.let { map.moveTo(it.toLatLng(), MY_LOCATION_ZOOM) }
            finder.current { fresh -> if (fresh != null && state.phase == NavPhase.IDLE) map.moveTo(fresh.toLatLng(), MY_LOCATION_ZOOM) }
        }
    }

    override fun requestLocation() {
        if (state.mustUseSettings) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
            return
        }
        prefs.edit().putBoolean(KEY_ASKED_LOCATION, true).apply()
        locationRequest.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    override fun openLocationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
    }

    override fun hideLocationCard() {
        state.locationCardHidden = true
    }

    override fun recenter() {
        when {
            state.access == LocationAccess.NONE -> {
                state.locationCardHidden = false
                requestLocation()
            }
            !state.locationOn -> {
                state.locationCardHidden = false
                state.say(R.string.location_off_title)
            }
            else -> {
                val known = finder.lastKnown()
                if (known != null) map.moveTo(known.toLatLng(), MY_LOCATION_ZOOM)
                finder.current { fresh ->
                    when {
                        fresh != null -> map.moveTo(fresh.toLatLng(), MY_LOCATION_ZOOM)
                        known == null -> state.say(R.string.no_location_yet)
                    }
                }
            }
        }
    }

    // --- Pin and navigation -----------------------------------------------------------------

    private fun dropPin(position: LatLng) {
        if (state.phase != NavPhase.IDLE) return
        state.pin = position
        state.droppedAPin = true
        map.setPin(position)
    }

    override fun clearPin() {
        if (state.phase == NavPhase.ROUTING) return
        state.pin = null
        map.setPin(null)
    }

    override fun startNavigation() {
        val pin = state.pin ?: return
        when {
            state.access != LocationAccess.PRECISE -> {
                state.say(R.string.nav_needs_precise)
                state.locationCardHidden = false
                requestLocation()
                return
            }
            !state.locationOn -> {
                state.say(R.string.nav_error_location_off)
                state.locationCardHidden = false
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(Manifest.permission.POST_NOTIFICATIONS) &&
            !prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)
        ) {
            prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        state.phase = NavPhase.ROUTING
        guide.navigateTo(pin, getString(R.string.dropped_pin))
    }

    override fun endNavigation() = guide.stop()

    override fun onRouteFound() = Unit

    override fun onGuidanceStarted() {
        state.phase = NavPhase.GUIDING
        map.setPin(null) // The Navigation SDK draws its own destination marker.
        map.enterGuidance()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onGuidanceEnded(arrived: Boolean) {
        state.phase = NavPhase.IDLE
        state.pin = null
        map.setPin(null)
        map.leaveGuidance()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        state.say(if (arrived) R.string.arrived else R.string.navigation_ended)
    }

    override fun onProblem(message: Int) {
        state.phase = if (guide.isGuiding) NavPhase.GUIDING else NavPhase.IDLE
        state.say(message)
    }

    // --- NavigationView lifecycle -----------------------------------------------------------

    override fun onStart() {
        super.onStart()
        navigationView.onStart()
    }

    override fun onResume() {
        super.onResume()
        navigationView.onResume()
        refreshLocation() // They may have changed the permission or location in Settings.
    }

    override fun onPause() {
        navigationView.onPause()
        super.onPause()
    }

    override fun onStop() {
        navigationView.onStop()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        navigationView.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        navigationView.onConfigurationChanged(newConfig)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        navigationView.onTrimMemory(level)
    }

    override fun onDestroy() {
        navigationView.onDestroy()
        if (isFinishing) guide.release()
        super.onDestroy()
    }

    private companion object {
        const val KEY_ASKED_LOCATION = "asked_location"
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        const val MY_LOCATION_ZOOM = 16f

        fun Location.toLatLng() = LatLng(latitude, longitude)
    }
}
