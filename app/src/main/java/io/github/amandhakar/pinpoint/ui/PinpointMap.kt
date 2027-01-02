package io.github.amandhakar.pinpoint.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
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
    private val planLines = mutableMapOf<String, Polyline>()
    private var wantedPlanRoutes: List<MapRoute> = emptyList()
    private var previewLine: Polyline? = null
    private var previewStart: Marker? = null
    private var onwardLine: Polyline? = null
    private var wantedOnward: List<LatLng> = emptyList()
    private var wantedPreview: Pair<MapRoute?, MapMark?> = null to null
    private var meetPoint: Marker? = null
    private var wantedMeetPoint: LatLng? = null
    private var padding = IntArray(4)
    /** Where the camera was last asked to go, for a map that isn't ready yet. */
    private var wantedCamera: Pair<LatLng, Float>? = null
    private var dark = false
    /** You dragged or zoomed the map, so it shouldn't jump to you any more on its own. */
    var movedByHand = false
        private set
    private var guiding = false
    /** What each friend's marker was last drawn with: initials, colour and whether it's old. */
    private val friendIcons = mutableMapOf<String, String>()

    /** Set by the screen: someone long-pressed the map here. */
    var onLongPress: (LatLng) -> Unit = {}

    /** Set by the screen: someone tapped a named place on the map (a shop, a landmark), with Google's id for it. */
    var onPlaceTap: (position: LatLng, name: String, placeId: String?) -> Unit = { _, _, _ -> }

    init {
        view.setNavigationUiEnabled(false)
        view.getMapAsync { ready ->
            map = ready
            val (start, zoom) = wantedCamera ?: (StartView.center to StartView.zoom)
            ready.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.fromLatLngZoom(start, zoom)))
            applyStyle()
            ready.uiSettings.isMyLocationButtonEnabled = false
            ready.uiSettings.isMapToolbarEnabled = false
            ready.setOnCameraMoveStartedListener { reason ->
                if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) movedByHand = true
            }
            ready.setOnMapLongClickListener { onLongPress(it) }
            ready.setOnPoiClickListener { poi -> onPlaceTap(poi.latLng, poi.name, poi.placeId?.takeIf { it.isNotBlank() }) }
            applyPadding()
            applyMyLocation()
            applyPin()
            applyFriends()
            applyStops()
            wantedLayers.keys.forEach(::applyLayer)
            applyMeetPoint()
            applyPlanRoutes()
            applyPreview()
            applyOnward()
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

    /** Spots the meetup planner found. */
    fun setSpots(spots: List<MapMark>) = setLayer("spots", spots, BitmapDescriptorFactory.HUE_CYAN)

    /** Where the friends in the meetup planner are coming from. */
    fun setPlanPeople(people: List<MapMark>) = setLayer("planPeople", people, BitmapDescriptorFactory.HUE_AZURE)

    /** Each meetup planner person's route to the spot being shown. */
    fun setPlanRoutes(routes: List<MapRoute>) {
        wantedPlanRoutes = routes
        applyPlanRoutes()
    }

    /** The pin card's route preview, with a marker at its start when that isn't where you are. */
    fun setPreview(route: MapRoute?, start: MapMark?, stops: List<MapMark> = emptyList()) {
        setLayer("via", stops, BitmapDescriptorFactory.HUE_ORANGE)
        wantedPreview = route to start
        applyPreview()
    }

    private fun applyPreview() {
        val map = map ?: return
        val (route, start) = wantedPreview
        previewLine?.remove()
        previewLine = route?.takeIf { it.points.size >= 2 }?.let {
            map.addPolyline(PolylineOptions().addAll(it.points).color(it.color).width(12f))
        }
        previewStart?.remove()
        previewStart = start?.let {
            map.addMarker(
                MarkerOptions()
                    .position(it.position)
                    .title(it.title)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)),
            )
        }
    }

    private fun applyPlanRoutes() {
        val map = map ?: return
        val wanted = wantedPlanRoutes.filter { it.points.size >= 2 }.associateBy { it.id }
        (planLines.keys - wanted.keys).forEach { planLines.remove(it)?.remove() }
        wanted.forEach { (id, route) ->
            val color = route.color and 0x00FFFFFF or ROUTE_ALPHA
            val line = planLines[id]
            if (line == null) {
                planLines[id] = map.addPolyline(PolylineOptions().addAll(route.points).color(color).width(10f))
            } else {
                if (line.points != route.points) line.points = route.points
                if (line.color != color) line.color = color
            }
        }
    }

    /**
     * The stops ahead and the destination while guiding with stops, with the next one's name
     * shown ([label], a mark's id).
     */
    fun setNavMarks(marks: List<MapMark>, label: String? = null) {
        setLayer("nav", marks, BitmapDescriptorFactory.HUE_RED)
        label?.let { layers["nav"]?.get(it)?.showInfoWindow() }
    }

    /** A stop being shown before it's added, with its name. */
    fun setCandidate(mark: MapMark?) {
        setLayer("candidate", listOfNotNull(mark), BitmapDescriptorFactory.HUE_VIOLET)
        mark?.let { layers["candidate"]?.get(it.id)?.showInfoWindow() }
    }

    /**
     * The road past the next stop. The Navigation SDK draws it so faintly that it looks removed,
     * so it's drawn again over the top.
     */
    fun setOnward(points: List<LatLng>) {
        wantedOnward = points
        applyOnward()
    }

    private fun applyOnward() {
        val map = map ?: return
        onwardLine?.remove()
        onwardLine = wantedOnward.takeIf { it.size >= 2 }?.let {
            map.addPolyline(PolylineOptions().addAll(it).color(ONWARD_COLOR).width(14f).zIndex(1f))
        }
    }

    /**
     * While guiding: fits [positions] with room below them for a card. The camera turns north-up
     * and stops following until [follow].
     */
    fun showAbove(positions: List<LatLng>) {
        if (positions.isEmpty()) return
        val south = positions.minOf { it.latitude }
        val north = positions.maxOf { it.latitude }
        val span = maxOf(
            north - south,
            positions.maxOf { it.longitude } - positions.minOf { it.longitude },
            MIN_SPAN,
        )
        showAll(
            positions +
                LatLng(south - span * ROOM_BELOW, positions.first().longitude) +
                LatLng(north + span * ROOM_ABOVE, positions.first().longitude),
        )
    }

    /** Back to following the phone while guiding. */
    @SuppressLint("MissingPermission")
    fun follow() {
        try {
            map?.followMyLocation(GoogleMap.CameraPerspective.TILTED)
        } catch (e: SecurityException) {
            // Permission revoked mid-way: the map just stays where it is.
        }
    }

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
                        .icon(BitmapDescriptorFactory.defaultMarker(mark.hue ?: hue)),
                )?.let { markers[id] = it }
            } else {
                marker.position = mark.position
                marker.title = mark.title
                marker.snippet = mark.snippet
                // A mark's own colour follows its person, whose place in the list can shift.
                mark.hue?.let { marker.setIcon(BitmapDescriptorFactory.defaultMarker(it)) }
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

    /** The map under the Compose screen; while guiding the SDK's own night mode applies instead. */
    fun setDark(on: Boolean) {
        dark = on
        applyStyle()
    }

    private fun applyStyle() {
        map?.setMapStyle(if (dark && !guiding) MapStyleOptions(DARK_STYLE) else null)
    }

    fun moveTo(position: LatLng, zoom: Float) {
        wantedCamera = position to zoom
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(position, zoom))
    }

    /** Fits all of [positions] on screen, inside the padding the cards leave. */
    fun showAll(positions: List<LatLng>) {
        val map = map ?: return
        when (positions.size) {
            0 -> return
            1 -> moveTo(positions[0], 15f)
            else -> {
                val bounds = LatLngBounds.builder().apply { positions.forEach { include(it) } }.build()
                runCatching { map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120)) }
            }
        }
    }

    /**
     * Switches to the navigation UI, with the camera following the phone. Guidance only starts
     * after the screen checked for precise location, so the permission is there.
     */
    @SuppressLint("MissingPermission")
    fun enterGuidance() {
        guiding = true
        applyStyle()
        view.setNavigationUiEnabled(true)
        try {
            map?.followMyLocation(GoogleMap.CameraPerspective.TILTED)
        } catch (e: SecurityException) {
            // Permission revoked mid-way: the navigation UI still shows, just without following.
        }
    }

    fun leaveGuidance() {
        guiding = false
        applyStyle()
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
        // Each person keeps one colour for their marker, route and destination.
        fun icon(uid: String) = BitmapDescriptorFactory.defaultMarker(FriendColors.hue(wanted[uid]?.color ?: 0))
        // The person themselves is a dot with their initials, faded once their location is old.
        (friendMarkers.keys - wanted.keys).forEach {
            friendMarkers.remove(it)?.remove()
            friendIcons.remove(it)
        }
        wanted.forEach { (uid, friend) ->
            val look = "${initials(friend.name)}|${friend.color}|${friend.stale}"
            val marker = friendMarkers[uid]
                ?: map.addMarker(MarkerOptions().position(friend.position).anchor(0.5f, 0.5f))?.also {
                    friendMarkers[uid] = it
                    friendIcons.remove(uid)
                }
                ?: return@forEach
            marker.position = friend.position
            marker.title = friend.name
            if (friendIcons[uid] != look) {
                friendIcons[uid] = look
                marker.setIcon(BitmapDescriptorFactory.fromBitmap(dot(initials(friend.name), FriendColors.argb(friend.color))))
                marker.alpha = if (friend.stale) STALE_ALPHA else 1f
            }
        }
        val places = wanted.mapNotNull { (uid, f) -> f.place?.let { uid to (it to f.placeName.orEmpty()) } }.toMap()
        sync(placeMarkers, places, icon = ::icon) { uid, position, title ->
            map.addMarker(MarkerOptions().position(position).title(title).icon(icon(uid)))
        }
        val routes = wanted.filterValues { it.route.size >= 2 }
        (routeLines.keys - routes.keys).forEach { routeLines.remove(it)?.remove() }
        routes.forEach { (uid, friend) ->
            val color = FriendColors.argb(friend.color) and 0x00FFFFFF or ROUTE_ALPHA
            val line = routeLines[uid]
            when {
                line == null -> routeLines[uid] = map.addPolyline(
                    PolylineOptions().addAll(friend.route).color(color).width(10f),
                )
                else -> {
                    if (line.points != friend.route) line.points = friend.route
                    if (line.color != color) line.color = color
                }
            }
        }
    }

    private fun initials(name: String): String =
        name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { String(Character.toChars(it.codePointAt(0))).uppercase() }

    /** A round marker in the person's colour with a white ring, carrying their initials. */
    private fun dot(text: String, color: Int): Bitmap {
        val density = view.resources.displayMetrics.density
        val size = (40 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val middle = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(middle, middle, middle, paint)
        paint.color = color
        canvas.drawCircle(middle, middle, middle - 3 * density, paint)
        paint.color = android.graphics.Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 14 * density
        canvas.drawText(text, middle, middle - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }

    /** Adds, moves and removes [markers] to match [wanted], updated in place to avoid flicker. */
    private fun sync(
        markers: MutableMap<String, Marker>,
        wanted: Map<String, Pair<LatLng, String>>,
        icon: (String) -> BitmapDescriptor,
        add: (String, LatLng, String) -> Marker?,
    ) {
        (markers.keys - wanted.keys).forEach { markers.remove(it)?.remove() }
        wanted.forEach { (uid, value) ->
            val (position, title) = value
            val marker = markers[uid]
            if (marker == null) {
                add(uid, position, title)?.let { markers[uid] = it }
            } else {
                marker.position = position
                marker.title = title
                // Colours follow the group's order, which shifts when someone leaves.
                marker.setIcon(icon(uid))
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
        /** Friends' routes are a little see-through, so your own blue route stays on top. */
        const val ROUTE_ALPHA = 0xCC shl 24
        const val STALE_ALPHA = 0.45f
        /** A lighter blue than the road being ridden now. */
        const val ONWARD_COLOR = 0xFF8AB4F8.toInt()
        /** Room for the card under a stop being shown, as a share of what's fitted. */
        const val ROOM_BELOW = 0.9
        const val ROOM_ABOVE = 0.3
        const val MIN_SPAN = 0.005

        /** A plain dark map in the design system's neutrals. */
        const val DARK_STYLE = """[
            {"elementType":"geometry","stylers":[{"color":"#1F2330"}]},
            {"elementType":"labels.text.fill","stylers":[{"color":"#A8ACBD"}]},
            {"elementType":"labels.text.stroke","stylers":[{"color":"#0F1118"}]},
            {"featureType":"landscape.man_made","elementType":"geometry","stylers":[{"color":"#1F2330"}]},
            {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#272B3A"}]},
            {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#1C2B25"}]},
            {"featureType":"road","elementType":"geometry","stylers":[{"color":"#3A3F52"}]},
            {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#181B24"}]},
            {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#5A5468"}]},
            {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#272B3A"}]},
            {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0B1A2A"}]}
        ]"""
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
    /** Their colour, an index into [FriendColors]. */
    val color: Int = 0,
    /** Their location hasn't been updated for a few minutes. */
    val stale: Boolean = false,
)

/**
 * One colour per person in a group, so their marker, route and destination go together. Each
 * stands apart from your own blue route and from the stop, spot and SOS markers.
 */
object FriendColors {
    private val colors = intArrayOf(
        0xFF7E57C2.toInt(), // violet
        0xFF00897B.toInt(), // teal
        0xFFF57C00.toInt(), // orange
        0xFFD81B60.toInt(), // pink
        0xFF43A047.toInt(), // green
        0xFF3949AB.toInt(), // indigo
        0xFF7CB342.toInt(), // lime
        0xFF8E24AA.toInt(), // purple
    )
    private val hues = floatArrayOf(262f, 174f, 30f, 340f, 123f, 231f, 88f, 291f)

    fun argb(index: Int): Int = colors[Math.floorMod(index, colors.size)]

    /** The same colour as a default marker's hue. */
    fun hue(index: Int): Float = hues[Math.floorMod(index, hues.size)]
}

/** A stop as the map draws it. [title] says whose it is, [snippet] why and who is there. */
data class MapStop(
    val uid: String,
    val position: LatLng,
    val title: String,
    val snippet: String?,
    val byLeader: Boolean,
)

/** A plain marker: a meetup spot or an SOS. [hue] overrides its layer's colour. */
data class MapMark(
    val id: String,
    val position: LatLng,
    val title: String,
    val snippet: String? = null,
    val hue: Float? = null,
)

/** A line on the map in [color] (ARGB), like a planner friend's route to a spot. */
data class MapRoute(val id: String, val points: List<LatLng>, val color: Int)
