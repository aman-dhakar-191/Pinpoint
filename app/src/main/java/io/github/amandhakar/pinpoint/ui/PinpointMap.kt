package io.github.amandhakar.pinpoint.ui

import android.annotation.SuppressLint
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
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
    private val friendMarkers = mutableMapOf<String, Marker>()
    private val placeMarkers = mutableMapOf<String, Marker>()
    private val routeLines = mutableMapOf<String, Polyline>()
    private var wantedFriends: List<MapFriend> = emptyList()
    private val stopMarkers = mutableMapOf<String, Marker>()
    private var wantedStops: List<MapStop> = emptyList()
    private val layers = mutableMapOf<String, MutableMap<String, Marker>>()
    private val wantedLayers = mutableMapOf<String, Pair<List<MapMark>, Float>>()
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
            applyFriends()
            applyStops()
            wantedLayers.keys.forEach(::applyLayer)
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

    /** Everyone else in the group: where they are, where they're heading and their route. */
    fun setFriends(friends: List<MapFriend>) {
        wantedFriends = friends
        applyFriends()
    }

    /** Stops people in the group put up. */
    fun setStops(stops: List<MapStop>) {
        wantedStops = stops
        applyStops()
    }

    /** Meetup spots the group can vote on. */
    fun setSpots(spots: List<MapMark>) = setLayer("spots", spots, BitmapDescriptorFactory.HUE_CYAN)

    /** Where people sent an SOS from. */
    fun setSos(marks: List<MapMark>) = setLayer("sos", marks, BitmapDescriptorFactory.HUE_RED)

    private fun setLayer(name: String, marks: List<MapMark>, hue: Float) {
        wantedLayers[name] = marks to hue
        applyLayer(name)
    }

    private fun applyLayer(name: String) {
        val map = map ?: return
        val (marks, hue) = wantedLayers[name] ?: return
        val markers = layers.getOrPut(name) { mutableMapOf() }
        val wanted = marks.associateBy { it.id }
        (markers.keys - wanted.keys).forEach { markers.remove(it)?.remove() }
        wanted.forEach { (id, mark) ->
            val marker = markers[id]
            if (marker == null) {
                map.addMarker(
                    MarkerOptions()
                        .position(mark.position)
                        .title(mark.title)
                        .snippet(mark.snippet)
                        .icon(BitmapDescriptorFactory.defaultMarker(hue)),
                )?.let { markers[id] = it }
            } else {
                marker.position = mark.position
                marker.title = mark.title
                marker.snippet = mark.snippet
            }
        }
    }

    /** The middle of the group, or null. */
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

    private fun applyFriends() {
        val map = map ?: return
        val wanted = wantedFriends.associateBy { it.uid }
        sync(friendMarkers, wanted.mapValues { (_, f) -> f.position to f.name }) { position, title ->
            map.addMarker(
                MarkerOptions()
                    .position(position)
                    .title(title)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)),
            )
        }
        val places = wanted.mapNotNull { (uid, f) -> f.place?.let { uid to (it to f.placeName.orEmpty()) } }.toMap()
        sync(placeMarkers, places) { position, title ->
            map.addMarker(
                MarkerOptions()
                    .position(position)
                    .title(title)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)),
            )
        }
        val routes = wanted.filterValues { it.route.size >= 2 }.mapValues { it.value.route }
        (routeLines.keys - routes.keys).forEach { routeLines.remove(it)?.remove() }
        routes.forEach { (uid, points) ->
            val line = routeLines[uid]
            when {
                line == null -> routeLines[uid] = map.addPolyline(
                    PolylineOptions().addAll(points).color(FRIEND_ROUTE_COLOR).width(10f),
                )
                line.points != points -> line.points = points
            }
        }
    }

    /** Adds, moves and removes [markers] to match [wanted], updated in place to avoid flicker. */
    private fun sync(
        markers: MutableMap<String, Marker>,
        wanted: Map<String, Pair<LatLng, String>>,
        add: (LatLng, String) -> Marker?,
    ) {
        (markers.keys - wanted.keys).forEach { markers.remove(it)?.remove() }
        wanted.forEach { (uid, value) ->
            val (position, title) = value
            val marker = markers[uid]
            if (marker == null) {
                add(position, title)?.let { markers[uid] = it }
            } else {
                marker.position = position
                marker.title = title
            }
        }
    }

    private fun applyStops() {
        val map = map ?: return
        val wanted = wantedStops.associateBy { it.uid }
        (stopMarkers.keys - wanted.keys).forEach { stopMarkers.remove(it)?.remove() }
        wanted.forEach { (uid, stop) ->
            val marker = stopMarkers[uid]
            // The leader's stop stands out: it's where the group gathers.
            val hue = if (stop.byLeader) BitmapDescriptorFactory.HUE_YELLOW else BitmapDescriptorFactory.HUE_ORANGE
            if (marker == null) {
                map.addMarker(
                    MarkerOptions()
                        .position(stop.position)
                        .title(stop.title)
                        .snippet(stop.snippet)
                        .icon(BitmapDescriptorFactory.defaultMarker(hue)),
                )?.let { stopMarkers[uid] = it }
            } else {
                marker.position = stop.position
                marker.title = stop.title
                marker.snippet = stop.snippet
                marker.setIcon(BitmapDescriptorFactory.defaultMarker(hue))
            }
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

    private companion object {
        /** Violet, to match friends' destination markers and stand apart from your own blue route. */
        const val FRIEND_ROUTE_COLOR = 0xCC7E57C2.toInt()
    }
}

/** Someone else in the group, as the map draws them. */
data class MapFriend(
    val uid: String,
    val name: String,
    val position: LatLng,
    val place: LatLng? = null,
    val placeName: String? = null,
    val route: List<LatLng> = emptyList(),
)

/** A stop as the map draws it. [title] says whose it is, [snippet] why and who is there. */
data class MapStop(
    val uid: String,
    val position: LatLng,
    val title: String,
    val snippet: String?,
    val byLeader: Boolean,
)

/** A plain marker: a meetup spot or an SOS. */
data class MapMark(val id: String, val position: LatLng, val title: String, val snippet: String? = null)
