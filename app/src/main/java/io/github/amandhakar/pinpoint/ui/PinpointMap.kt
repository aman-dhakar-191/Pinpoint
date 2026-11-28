package io.github.amandhakar.pinpoint.ui

import android.annotation.SuppressLint
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.libraries.navigation.NavigationView

/**
 * The map inside the Navigation SDK's [NavigationView]. Calls made before the map is ready are
 * kept and applied once it is.
 *
 * While nobody is navigating, the navigation UI (header, footer, its own re-center button) is
 * off, so the view behaves like a plain map.
 */
class PinpointMap(private val view: NavigationView) {
    private var map: GoogleMap? = null
    private var pin: Marker? = null
    private var wantedPin: LatLng? = null
    private var wantMyLocation = false

    /** Set by the screen: someone long-pressed the map here. */
    var onLongPress: (LatLng) -> Unit = {}

    init {
        view.setNavigationUiEnabled(false)
        view.getMapAsync { ready ->
            map = ready
            ready.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.fromLatLngZoom(StartView.center, StartView.zoom),
                ),
            )
            ready.uiSettings.isMyLocationButtonEnabled = false
            ready.uiSettings.isMapToolbarEnabled = false
            ready.setOnMapLongClickListener { onLongPress(it) }
            applyMyLocation()
            applyPin()
        }
    }

    /** Shows or hides the blue dot. Only call with true once location permission is granted. */
    fun showMyLocation(show: Boolean) {
        wantMyLocation = show
        applyMyLocation()
    }

    /** Puts the dropped pin at [position], or removes it. */
    fun setPin(position: LatLng?) {
        wantedPin = position
        applyPin()
    }

    fun moveTo(position: LatLng, zoom: Float) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(position, zoom))
    }

    /**
     * Switches to the navigation UI, with the camera following the phone. Guidance only starts
     * after the screen checked for precise location, so the permission is there.
     */
    @SuppressLint("MissingPermission")
    fun enterGuidance() {
        view.setNavigationUiEnabled(true)
        try {
            map?.followMyLocation(GoogleMap.CameraPerspective.TILTED)
        } catch (e: SecurityException) {
            // Permission revoked mid-way: the navigation UI still shows, just without following.
        }
    }

    fun leaveGuidance() {
        view.setNavigationUiEnabled(false)
        map?.let { m ->
            val target = m.cameraPosition.target
            m.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.builder().target(target).zoom(15f).tilt(0f).bearing(0f).build(),
                ),
            )
        }
    }

    @SuppressLint("MissingPermission") // Only enabled after the screen checked the permission.
    private fun applyMyLocation() {
        val map = map ?: return
        runCatching { map.isMyLocationEnabled = wantMyLocation }
    }

    private fun applyPin() {
        val map = map ?: return
        val wanted = wantedPin
        if (wanted == null) {
            pin?.remove()
            pin = null
        } else if (pin == null) {
            pin = map.addMarker(MarkerOptions().position(wanted))
        } else {
            pin?.position = wanted
        }
    }
}
