package io.github.amandhakar.pinpoint.ui

import android.annotation.SuppressLint
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.BitmapDescriptorFactory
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
    private var friend: Marker? = null
    private var wantedFriend: Pair<LatLng, String>? = null
    private var meetPoint: Marker? = null
    private var wantedMeetPoint: LatLng? = null
    private var padding = IntArray(4)

    /** Set by the screen: someone long-pressed the map here. */
    var onLongPress: (LatLng) -> Unit = {}

    /** Set by the screen: someone tapped a named place on the map (a shop, a landmark). */
    var onPlaceTap: (position: LatLng, name: String) -> Unit = { _, _ -> }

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
            ready.setOnPoiClickListener { poi -> onPlaceTap(poi.latLng, poi.name) }
            applyPadding()
            applyMyLocation()
            applyPin()
            applyFriend()
            applyMeetPoint()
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

    /** A friend sharing their location, or null to remove them. */
    fun setFriend(position: LatLng?, name: String?) {
        wantedFriend = position?.let { it to name.orEmpty() }
        applyFriend()
    }

    /** The point halfway between you and your friend, or null. */
    fun setMeetPoint(position: LatLng?) {
        wantedMeetPoint = position
        applyMeetPoint()
    }

    /**
     * Keeps the Google logo, the compass and the camera's centre clear of what the screen draws on
     * top of the map. Sizes are in pixels.
     */
    fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        val wanted = intArrayOf(left, top, right, bottom)
        if (wanted.contentEquals(padding)) return
        padding = wanted
        applyPadding()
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

    private fun applyPadding() {
        map?.setPadding(padding[0], padding[1], padding[2], padding[3])
    }

    private fun applyFriend() {
        val map = map ?: return
        val wanted = wantedFriend
        if (wanted == null) {
            friend?.remove()
            friend = null
        } else if (friend == null) {
            friend = map.addMarker(
                MarkerOptions()
                    .position(wanted.first)
                    .title(wanted.second)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)),
            )
        } else {
            friend?.position = wanted.first
            friend?.title = wanted.second
        }
    }

    private fun applyMeetPoint() {
        val map = map ?: return
        val wanted = wantedMeetPoint
        if (wanted == null) {
            meetPoint?.remove()
            meetPoint = null
        } else if (meetPoint == null) {
            meetPoint = map.addMarker(
                MarkerOptions()
                    .position(wanted)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)),
            )
        } else {
            meetPoint?.position = wanted
        }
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
