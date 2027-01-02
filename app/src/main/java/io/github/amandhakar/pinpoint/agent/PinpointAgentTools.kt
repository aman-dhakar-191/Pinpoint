package io.github.amandhakar.pinpoint.agent

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import androidx.core.app.NotificationCompat
import io.github.amandhakar.agenttools.AgentTool
import io.github.amandhakar.agenttools.AgentToolService
import io.github.amandhakar.agenttools.AgentTools
import io.github.amandhakar.agenttools.ToolResult
import io.github.amandhakar.agenttools.schema
import io.github.amandhakar.pinpoint.MainActivity
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.DailyQuota
import io.github.amandhakar.pinpoint.live.DirectSms
import io.github.amandhakar.pinpoint.live.MeetupRoutes
import io.github.amandhakar.pinpoint.live.PlanRoute
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RouteEta
import io.github.amandhakar.pinpoint.live.SosLogic
import io.github.amandhakar.pinpoint.location.LocationFinder
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.DriverLine
import io.github.amandhakar.pinpoint.places.LandmarkFinder
import io.github.amandhakar.pinpoint.places.LandmarkGap
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.RankedLandmark
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.PlaceSearch
import io.github.amandhakar.pinpoint.places.PlaceDetailsFinder
import io.github.amandhakar.pinpoint.places.PlaceDetailsJson
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.SavedPlaces
import io.github.amandhakar.pinpoint.places.MAX_STOPS
import io.github.amandhakar.pinpoint.places.RouteTimes
import io.github.amandhakar.pinpoint.places.StopKind
import io.github.amandhakar.pinpoint.places.StopOption
import io.github.amandhakar.pinpoint.places.StopPlans
import io.github.amandhakar.pinpoint.places.splitStops
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.coroutines.resume

/**
 * Pinpoint's tools for AI agents (Agent Tools SDK). Off until the user turns on AI agents in Pinpoint, and each
 * agent app must be allowed once. The tools don't ask again on the phone: the user approves on the agent's side.
 * SOS and the low-battery texts are never offered as tools.
 */
class PinpointAgentTools : AgentToolService() {

    override fun isEnabled(): Boolean = AgentPrefs.toolsOn(this)

    override fun instructions(): String =
        "Find places, start turn-by-turn navigation in Pinpoint, say where the phone is, and text the user's " +
            "location to a number. Pinpoint doesn't ask on the phone before sharing the location, so get the user's " +
            "OK first. search_place gives place ids, with the user's saved places (Home, Work and others) first; " +
            "list_saved_places lists them all; save_place saves one (a new Home or Work replaces the old one, so ask " +
            "first). Pass a place id to start_navigation or route_eta. route_eta gives travel time and distance " +
            "without live traffic. landmark_for gives the best-known landmark near a place (flyover, metro station, mall, " +
            "theatre, temple, junction) and a ready line to tell an auto or cab driver, in English, Telugu and Hindi. " +
            "place_details gives a place's rating, opening hours, phone, website, price level, description and recent " +
            "reviews; ask for it only when the user wants to know about a place, since each lookup is a paid Google request. " +
            "To plan a trip with stops: find_stops looks along the way for food, chai, fuel, toilets or a stay; route_eta " +
            "with stops gives the time and distance through them; start_navigation with stops gets guidance ready " +
            "through them. find_stops is capped per day, so ask for one kind at a time and only when wanted. " +
            "A trip that's already running can't have a stop inserted: start_navigation again with the stops, and " +
            "the new trip replaces the old one when the user taps it. " +
            "Navigation starts when the user taps the notification Pinpoint shows."

    override fun tools(): List<AgentTool> =
        listOf(
            whereAmI, searchPlace, placeDetails, listSavedPlaces, savePlace, routeEta, findStops, landmarkFor,
            startNavigation, shareMyLocation,
        )

    private companion object {
        const val CH_AGENT = "agent_actions"
    }

    private fun needLocation() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) throw SecurityException("Pinpoint isn't allowed to use location. Open Pinpoint and allow location.")
        if (!LocationFinder(this).isLocationOn()) throw IllegalStateException("Location is switched off on the phone.")
    }

    /** A position, and whether it was just taken or is the last one the phone had. */
    private class Located(val location: Location, val fresh: Boolean) {
        val ageSeconds: Long get() = maxOf(0L, (System.currentTimeMillis() - location.time) / 1000)
    }

    private fun backgroundAllowed(): Boolean =
        android.os.Build.VERSION.SDK_INT < 29 ||
            checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Waits up to [waitMs] for a fresh fix. Android can answer "nothing" at once, for instance while Pinpoint isn't
     * open, so it asks again until the time is up. Then it falls back to the last position the phone had.
     */
    private suspend fun currentLocation(waitMs: Long = LOCATION_WAIT_MS): Located {
        needLocation()
        val finder = LocationFinder(this)
        val fresh = withTimeoutOrNull(waitMs) {
            var fix: Location? = null
            while (fix == null) {
                fix = suspendCancellableCoroutine<Location?> { cont -> finder.current { if (cont.isActive) cont.resume(it) } }
                if (fix == null) delay(1_000)
            }
            fix
        }
        if (fresh != null) return Located(fresh, fresh = true)
        finder.lastKnown()?.let { return Located(it, fresh = false) }
        throw IllegalStateException(
            if (backgroundAllowed()) "The phone couldn't find its location in ${waitMs / 1000} seconds. Try again outdoors or in a minute."
            else "Android only lets Pinpoint find the location while it's open. Ask the user to open Pinpoint and try " +
                "again, or to allow Pinpoint's location all the time (Pinpoint > AI agents, or Android's app settings).",
        )
    }

    /** Fields every location answer carries, so the agent can tell a stale position from a fresh one. */
    private fun JSONObject.putFix(l: Located): JSONObject = put("fresh", l.fresh)
        .put("ageSeconds", l.ageSeconds)
        .put("accuracyMeters", l.location.accuracy.toInt())
        .put("fixTime", Instant.ofEpochMilli(l.location.time).toString())

    private suspend fun describe(point: Point): Place? = withTimeoutOrNull(5_000) {
        suspendCancellableCoroutine { cont -> PlaceSearch(this@PinpointAgentTools).describe(point) { if (cont.isActive) cont.resume(it) } }
    }

    private fun mapsLink(point: Point) = SosLogic.mapsLink(point)

    private fun agentName() = AgentTools.callingAgentLabel() ?: "An AI agent"

    /** "12.9716,77.5946" or "12.9716, 77.5946". */
    private fun parseLatLng(raw: String): Point? {
        val parts = raw.split(',').map { it.trim() }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lng = parts[1].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return Point(lat, lng)
    }

    private val whereAmI = AgentTool(
        name = "where_am_i",
        title = "Where am I",
        description = "Says where the phone is now: latitude, longitude, accuracy in metres, a nearby address and a " +
            "Google Maps link. Waits a few seconds for a fresh fix; if none comes, gives the last known position with " +
            "fresh=false and its age in seconds.",
        readOnly = true,
    ) { _ ->
        val l = currentLocation()
        val point = Point(l.location.latitude, l.location.longitude)
        val place = describe(point)
        ToolResult.json(JSONObject()
            .put("lat", point.lat)
            .put("lng", point.lng)
            .putFix(l)
            .put("near", place?.name ?: JSONObject.NULL)
            .put("address", place?.address ?: JSONObject.NULL)
            .put("mapsLink", mapsLink(point)))
    }

    /** "home", "work", "office" and saved labels, matched loosely against [query]. */
    private fun savedMatches(query: String): List<SavedPlace> {
        val q = query.lowercase(Locale.ROOT).trim()
        val words = q.split(Regex("\\W+")).filter { it.isNotEmpty() }.toSet()
        fun kindHit(p: SavedPlace) = when (p.kind) {
            SavedKind.HOME -> words.any { it in setOf("home", "house") }
            SavedKind.WORK -> words.any { it in setOf("work", "office", "workplace") }
            SavedKind.OTHER -> false
        }
        fun textHit(p: SavedPlace) = listOf(p.label, p.place.name).any { t ->
            val tl = t.lowercase(Locale.ROOT)
            tl.isNotBlank() && (tl.contains(q) || q.contains(tl))
        }
        return SavedPlaces(this).load().filter { kindHit(it) || textHit(it) }
    }

    private fun savedJson(p: SavedPlace) = JSONObject()
        .put("name", p.label)
        .put("address", p.place.address ?: p.place.name.takeIf { it != p.label } ?: JSONObject.NULL)
        .put("place_id", SAVED_PREFIX + p.id)
        .put("saved", p.kind.key)

    private val listSavedPlaces = AgentTool(
        name = "list_saved_places",
        title = "Saved places",
        description = "Lists the places the user saved in Pinpoint: Home, Work and others, each with a place_id to " +
            "pass to start_navigation.",
        readOnly = true,
    ) { _ ->
        val list = JSONArray()
        SavedPlaces(this).load().forEach { list.put(savedJson(it)) }
        ToolResult.json(JSONObject().put("places", list)
            .put("note", if (list.length() == 0) "The user hasn't saved any places in Pinpoint." else JSONObject.NULL))
    }

    private val searchPlace = AgentTool(
        name = "search_place",
        title = "Search places",
        description = "Finds places by name or address (Google Places, or the phone's geocoder as a fallback). The " +
            "user's saved places that match come first, marked saved (so \"office\" or \"home\" finds theirs). Returns " +
            "up to 5 results with a place_id to pass to start_navigation. Searches everywhere unless near is given; " +
            "it never uses the phone's location by itself. Hyderabad metro pillar numbers work (\"pillar C1440\"); " +
            "Google doesn't list every pillar, and nothing is guessed for a missing one.",
        inputSchema = schema {
            string("query", "What to look for, such as \"Charminar\" or \"petrol pump Gachibowli\"", required = true)
            string("near", "Optional \"lat,lng\" to prefer results around, for example from where_am_i")
        },
    ) { args ->
        val query = args.optString("query").trim()
        require(query.isNotEmpty()) { "query is empty" }
        val near = args.optString("near").takeIf { it.isNotBlank() }?.let { parseLatLng(it) ?: throw IllegalArgumentException("near must be \"lat,lng\"") }
        val saved = savedMatches(query)
        val list = JSONArray()
        saved.forEach { list.put(savedJson(it)) }
        if (saved.size >= 5) return@AgentTool ToolResult.json(JSONObject().put("places", list))
        val results = withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine<List<Place>?> { cont ->
                PlaceSearch(this@PinpointAgentTools).search(query, near) { if (cont.isActive) cont.resume(it) }
            }
        }
        if (results == null) {
            if (saved.isNotEmpty()) {
                return@AgentTool ToolResult.json(JSONObject().put("places", list)
                    .put("note", "Only saved places: the online search didn't work just now."))
            }
            return@AgentTool ToolResult.error("Place search didn't work just now. Check the phone's internet and try again.")
        }
        results.take(5 - saved.size).forEach { p ->
            list.put(JSONObject()
                .put("name", p.name)
                .put("address", p.address ?: JSONObject.NULL)
                .put("place_id", p.placeId ?: p.point?.let { "${it.lat},${it.lng}" } ?: JSONObject.NULL))
        }
        ToolResult.json(JSONObject().put("places", list))
    }

    private val placeDetails = AgentTool(
        name = "place_details",
        title = "Place details",
        description = "About a place from Google: its type, rating and number of ratings, whether it's open now and " +
            "when that changes, opening hours for the week, phone, website, price level or range, a short description, " +
            "up to 5 recent reviews and a Google Maps link. Give place_id from search_place, or a saved place's " +
            "place_id (works for places saved with Pinpoint 0.15 or later from a search or a map tap). Fields Google " +
            "doesn't have are null. Pinpoint limits these lookups per day; the same place is looked up only once while " +
            "Pinpoint runs.",
        inputSchema = schema {
            string("place_id", "A place_id from search_place or list_saved_places", required = true)
        },
        readOnly = true,
    ) { args ->
        val id = args.optString("place_id").trim()
        require(id.isNotEmpty()) { "place_id is empty" }
        val googleId = when {
            id.startsWith(SAVED_PREFIX) -> {
                val saved = SavedPlaces(this).load().firstOrNull { it.id == id.removePrefix(SAVED_PREFIX) }
                    ?: return@AgentTool ToolResult.error("That saved place isn't in Pinpoint any more. Use list_saved_places again.")
                saved.place.placeId ?: return@AgentTool ToolResult.error(
                    "Pinpoint has no Google id for this saved place (it was saved from a spot on the map or before 0.15). " +
                        "Find it with search_place and use that place_id.",
                )
            }
            parseLatLng(id) != null -> return@AgentTool ToolResult.error(
                "That's a spot on the map, not a known place. Find it with search_place and use that place_id.",
            )
            else -> id
        }
        val result = withContext(Dispatchers.IO) { detailsFinder.detailsBlocking(googleId) }
        when (result) {
            is PlaceDetailsFinder.Result.Found -> ToolResult.json(PlaceDetailsJson.toAgentJson(result.details))
            PlaceDetailsFinder.Result.LimitReached -> ToolResult.error(
                "Pinpoint's daily limit for place details is used up (it keeps Google's bill at zero). It starts again tomorrow.",
            )
            PlaceDetailsFinder.Result.Unavailable -> ToolResult.error("This Pinpoint build can't use Google Places for details.")
            PlaceDetailsFinder.Result.Failed -> ToolResult.error("Couldn't get the details just now. Check the phone's internet and try again.")
        }
    }

    private val detailsFinder by lazy { PlaceDetailsFinder(this, places) }

    /** Where a place_id points: a saved place, "lat,lng", or a search_place result looked up online. */
    private sealed class Target {
        class Found(val point: Point, val saved: SavedPlace?) : Target()
        class Problem(val message: String) : Target()
    }

    private suspend fun resolveTarget(id: String, name: String?, waitMs: Long): Target {
        if (id.startsWith(SAVED_PREFIX)) {
            val saved = SavedPlaces(this).load().firstOrNull { it.id == id.removePrefix(SAVED_PREFIX) }
                ?: return Target.Problem("That saved place isn't in Pinpoint any more. Use list_saved_places again.")
            return Target.Found(saved.point, saved)
        }
        parseLatLng(id)?.let { return Target.Found(it, null) }
        val point = withTimeoutOrNull(waitMs) {
            suspendCancellableCoroutine<Place?> { cont ->
                places.resolve(Place(name ?: "", null, null, placeId = id)) { if (cont.isActive) cont.resume(it) }
            }
        }?.point ?: return Target.Problem("Couldn't find where that place is. Search again and use a place_id from search_place.")
        return Target.Found(point, null)
    }

    /** One instance for the newer tools, so their lookups share a thread instead of making one each. */
    private val places by lazy { PlaceSearch(this) }

    private val savePlace = AgentTool(
        name = "save_place",
        title = "Save a place",
        description = "Saves a place in Pinpoint, as home, work or other, so list_saved_places and search_place find " +
            "it. Give place_id from search_place (or \"lat,lng\") and a name. A new home or work replaces the one " +
            "already saved (the result says which), so check list_saved_places and ask the user first. Saving a spot " +
            "that's already saved renames it or moves it to the new type. Returns the saved place's place_id.",
        inputSchema = schema {
            string("place_id", "A place_id from search_place, or \"lat,lng\"", required = true)
            string("name", "What to call it, such as \"Gym\" or the place's name. Needed for type other")
            string("type", "home, work or other (default)")
            string("address", "Optional address to keep with it, such as the one search_place gave")
        },
        readOnly = false,
    ) { args ->
        val id = args.optString("place_id").trim()
        require(id.isNotEmpty()) { "place_id is empty" }
        val typeKey = args.optString("type").trim().lowercase(Locale.ROOT).ifEmpty { "other" }
        val kind = SavedKind.of(typeKey) ?: throw IllegalArgumentException("type must be home, work or other")
        val name = args.optString("name").trim().take(Saved.MAX_LABEL).ifEmpty { null }
        var address = args.optString("address").trim().take(200).ifEmpty { null }
        val target = when (val t = resolveTarget(id, name, 12_000)) {
            is Target.Found -> t
            is Target.Problem -> return@AgentTool ToolResult.error(t.message)
        }
        val point = target.point
        val described = if (name == null || address == null) target.saved?.place ?: describe(point) else null
        if (address == null) address = target.saved?.place?.address ?: described?.address ?: described?.name?.takeIf { it != name }
        val label = name ?: target.saved?.label ?: when (kind) {
            SavedKind.HOME -> "Home"
            SavedKind.WORK -> "Work"
            SavedKind.OTHER -> described?.name?.takeIf { it.isNotBlank() }
                ?: return@AgentTool ToolResult.error("Give a name for this place.")
        }
        val store = SavedPlaces(this)
        // A search_place id is Google's: keep it so the card and place_details can show the place's details.
        val googleId = id.takeUnless { it.startsWith(SAVED_PREFIX) || parseLatLng(it) != null } ?: target.saved?.place?.placeId
        val result = Saved.saveAndFind(store.load(), kind, label, Place(label, address, point, googleId))
        val saved = result.saved ?: return@AgentTool ToolResult.error("Pinpoint couldn't save that place.")
        store.store(result.list)
        ToolResult.json(JSONObject()
            .put("saved", savedJson(saved).put("lat", point.lat).put("lng", point.lng))
            .put("replaced", result.replaced?.let { savedJson(it) } ?: JSONObject.NULL)
            .put("note", if (result.replaced != null) "This replaced the ${kind.key} saved before." else JSONObject.NULL))
    }

    private val routeEta = AgentTool(
        name = "route_eta",
        title = "Travel time",
        description = "Travel time and distance by road to a place, from where the phone is now (default) or from a " +
            "saved place. Give to as a place_id from search_place or list_saved_places, or \"lat,lng\". Uses Google's " +
            "routes without live traffic, so busy hours can take longer. Two-wheeler times are a car-route estimate " +
            "unless exact two-wheeler routes is on in Pinpoint's Meetup settings; the result says which.",
        inputSchema = schema {
            string("to", "Where to: a place_id from search_place or list_saved_places, or \"lat,lng\"", required = true)
            string("from", "Optional start: a saved place_id or \"lat,lng\". Default: where the phone is now")
            string("mode", "car (default), two_wheeler or walk")
            string("stops", "Optional stops on the way, in order, up to $MAX_STOPS: each a place_id or \"lat,lng\", separated by \";\"")
        },
        readOnly = true,
    ) { args ->
        val toId = args.optString("to").trim()
        val stopIds = splitStops(args.optString("stops"))
        require(stopIds.size <= MAX_STOPS) { "At most $MAX_STOPS stops" }
        require(toId.isNotEmpty()) { "to is empty" }
        val fromId = args.optString("from").trim().ifEmpty { null }
        val modeKey = args.optString("mode").trim().lowercase(Locale.ROOT).ifEmpty { "car" }
        val mode = TravelMode.entries.firstOrNull { it.key == modeKey }
            ?: throw IllegalArgumentException("mode must be car, two_wheeler or walk")
        if (io.github.amandhakar.pinpoint.BuildConfig.MAPS_API_KEY.isEmpty()) {
            return@AgentTool ToolResult.error("This Pinpoint build has no Maps key, so it can't work out routes.")
        }
        val prefs = getSharedPreferences(APP_PREFS, android.content.Context.MODE_PRIVATE)
        val exactTwoWheeler = prefs.getBoolean(KEY_EXACT_TWO_WHEELER, false)
        val apiMode = MeetupRoutes.apiMode(mode, exactTwoWheeler)

        // The start (often a location fix) and the destination are found side by side, to stay under the
        // bridge's time limit for read-only tools.
        val (start, dest, via) = coroutineScope {
            val startJob = async {
                if (fromId != null) resolveTarget(fromId, null, ROUTE_LOOKUP_MS).let { t ->
                    when (t) {
                        is Target.Found -> t.point to null
                        is Target.Problem -> throw IllegalArgumentException("from: " + t.message)
                    }
                } else currentLocation(ROUTE_LOCATION_WAIT_MS).let { l -> Point(l.location.latitude, l.location.longitude) to l }
            }
            val destJob = async { resolveTarget(toId, null, ROUTE_LOOKUP_MS) }
            val viaJobs = stopIds.map { async { resolveTarget(it, null, ROUTE_LOOKUP_MS) } }
            Triple(startJob.await(), destJob.await(), viaJobs.map { it.await() })
        }
        val viaPoints = via.map {
            when (it) {
                is Target.Found -> it.point
                is Target.Problem -> return@AgentTool ToolResult.error("stops: " + it.message)
            }
        }
        val to = when (dest) {
            is Target.Found -> dest
            is Target.Problem -> return@AgentTool ToolResult.error(dest.message)
        }
        val (from, fix) = start

        // Same daily cap as Meetup's routes, so agents can't run past Google's free allowance.
        if (!spend(KEY_ROUTES_QUOTA, DailyQuota.ROUTES_PER_DAY)) {
            return@AgentTool ToolResult.error("Pinpoint has used today's ${DailyQuota.ROUTES_PER_DAY} route lookups. It starts again tomorrow.")
        }

        var off = false
        val route = withTimeoutOrNull(ROUTE_WAIT_MS) {
            suspendCancellableCoroutine<PlanRoute?> { cont ->
                places.routes(listOf(from), to.point, apiMode, viaPoints) { routes, routesOff ->
                    off = routesOff
                    if (cont.isActive) cont.resume(routes?.firstOrNull())
                }
            }
        }
        if (route == null) {
            return@AgentTool ToolResult.error(
                if (off) "Pinpoint's Maps key isn't allowed to use Google's Routes API."
                else "No route found just now. Check the phone's internet, or the places may have no road between them.",
            )
        }
        val arrive = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
            .format(java.util.Date(System.currentTimeMillis() + route.seconds * 1000))
        val estimate = mode == TravelMode.TWO_WHEELER && apiMode != "TWO_WHEELER"
        val fromJson = JSONObject().put("lat", from.lat).put("lng", from.lng)
        if (fix != null) fromJson.put("from", "current location").putFix(fix) else fromJson.put("from", fromId)
        ToolResult.json(JSONObject()
            .put("minutes", RouteEta.minutes(route.seconds))
            .put("duration", RouteEta.durationText(route.seconds))
            .put("durationSeconds", route.seconds)
            .put("distanceKm", RouteEta.km(route.meters))
            .put("distance", RouteEta.distanceText(route.meters))
            .put("arriveAround", arrive)
            .put("mode", mode.key)
            .put("routedAs", apiMode.lowercase(Locale.ROOT))
            .put("estimate", estimate)
            .put("liveTraffic", false)
            .put("start", fromJson)
            .put("destination", JSONObject().put("lat", to.point.lat).put("lng", to.point.lng)
                .put("saved", to.saved?.label ?: JSONObject.NULL))
            .apply { if (viaPoints.isNotEmpty()) put("stops", stopsJson(viaPoints, route)) }
            .put("note", if (estimate) "Two-wheeler time is estimated from a car route (exact two-wheeler routes is off in " +
                "Pinpoint's Meetup settings). No live traffic." else "No live traffic, so busy hours can take longer."))
    }

    /** Counts one paid request against today's [cap], shared with the app's own screens. */
    private fun spend(key: String, cap: Int): Boolean {
        val prefs = getSharedPreferences(APP_PREFS, android.content.Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val quota = DailyQuota.parse(prefs.getString(key, null))
        if (!quota.allows(today, 1, cap)) return false
        prefs.edit().putString(key, quota.spend(today, 1).encode()).apply()
        return true
    }

    /** How far along the route each stop is, from the route's own legs. */
    private fun stopsJson(points: List<Point>, route: PlanRoute): JSONArray {
        var meters = 0
        var seconds = 0L
        return JSONArray().apply {
            points.forEachIndexed { i, point ->
                val stop = JSONObject().put("lat", point.lat).put("lng", point.lng)
                if (route.legMeters.size == points.size + 1 && route.legSeconds.size == points.size + 1) {
                    meters += route.legMeters[i]
                    seconds += route.legSeconds[i]
                    stop.put("distanceFromStart", RouteEta.distanceText(meters))
                        .put("distanceFromStartKm", RouteEta.km(meters))
                        .put("minutesFromStart", RouteEta.minutes(seconds))
                }
                put(stop)
            }
        }
    }

    private val findStops = AgentTool(
        name = "find_stops",
        title = "Find stops on the way",
        description = "Finds places to stop at on the road to a destination: food, chai, fuel, toilet or stay (stays only " +
            "on drives of ${StopPlans.LONG_TRIP / 3600} hours or more). Looks around the point of the drive where that stop " +
            "makes sense (a mealtime, a break an hour or two in, or nightfall), leaving now. Each result has its rating, " +
            "distance from the start, about how many minutes it adds, and stop (\"lat,lng\") to pass in the stops " +
            "of route_eta or start_navigation, with its name in stop_names. Without kind, picks what suits the drive. " +
            "Each call is a paid Google search with a daily limit shared with the app.",
        inputSchema = schema {
            string("to", "Where to: a place_id from search_place or list_saved_places, or \"lat,lng\"", required = true)
            string("from", "Optional start: a saved place_id or \"lat,lng\". Default: where the phone is now")
            string("kind", "food, chai (tea stalls), fuel, toilet or stay. Default: what suits the drive")
            string("mode", "car (default) or two_wheeler")
        },
        readOnly = true,
    ) { args ->
        val toId = args.optString("to").trim()
        require(toId.isNotEmpty()) { "to is empty" }
        val fromId = args.optString("from").trim().ifEmpty { null }
        val kindKey = args.optString("kind").trim().lowercase(Locale.ROOT)
        val asked = if (kindKey.isEmpty()) null else StopKind.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == kindKey }
            ?: throw IllegalArgumentException("kind must be food, chai, fuel, toilet or stay")
        val modeKey = args.optString("mode").trim().lowercase(Locale.ROOT).ifEmpty { "car" }
        val mode = TravelMode.entries.firstOrNull { it.key == modeKey && it != TravelMode.WALK }
            ?: throw IllegalArgumentException("mode must be car or two_wheeler")
        if (io.github.amandhakar.pinpoint.BuildConfig.MAPS_API_KEY.isEmpty()) {
            return@AgentTool ToolResult.error("This Pinpoint build has no Maps key, so it can't look for stops.")
        }
        val prefs = getSharedPreferences(APP_PREFS, android.content.Context.MODE_PRIVATE)
        val apiMode = MeetupRoutes.apiMode(mode, prefs.getBoolean(KEY_EXACT_TWO_WHEELER, false))

        val (from, dest) = coroutineScope {
            val startJob = async {
                if (fromId != null) {
                    when (val t = resolveTarget(fromId, null, STOP_STEP_MS)) {
                        is Target.Found -> t.point
                        is Target.Problem -> throw IllegalArgumentException("from: " + t.message)
                    }
                } else {
                    currentLocation(STOP_LOCATION_WAIT_MS).location.let { Point(it.latitude, it.longitude) }
                }
            }
            val destJob = async { resolveTarget(toId, null, STOP_STEP_MS) }
            startJob.await() to destJob.await()
        }
        val to = when (dest) {
            is Target.Found -> dest.point
            is Target.Problem -> return@AgentTool ToolResult.error(dest.message)
        }

        // Kept for a while, so asking for another kind on the same trip doesn't pay for the route again.
        val now = System.currentTimeMillis()
        val routeKey = String.format(Locale.ROOT, "%.4f,%.4f|%.4f,%.4f|%s|%d", from.lat, from.lng, to.lat, to.lng, apiMode, now / 1_800_000)
        val route = stopRoutes[routeKey] ?: run {
            if (!spend(KEY_ROUTES_QUOTA, DailyQuota.ROUTES_PER_DAY)) {
                return@AgentTool ToolResult.error("Pinpoint has used today's route lookups. It starts again tomorrow.")
            }
            val found = withTimeoutOrNull(STOP_STEP_MS) {
                suspendCancellableCoroutine<PlanRoute?> { cont ->
                    places.routes(listOf(from), to, apiMode, timed = true) { routes, _ ->
                        if (cont.isActive) cont.resume(routes?.firstOrNull())
                    }
                }
            } ?: return@AgentTool ToolResult.error("No route found just now. Check the phone's internet and try again.")
            if (stopRoutes.size >= 10) stopRoutes.clear()
            stopRoutes[routeKey] = found
            found
        }
        val times = RouteTimes.of(route)
            ?: return@AgentTool ToolResult.error("Google didn't give enough about this route to search along it.")

        val departMinute = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        val suggested = StopPlans.suggest(route.seconds, departMinute, mode == TravelMode.TWO_WHEELER)
        val plan = when {
            asked == null -> suggested ?: StopPlans.forKind(StopKind.FOOD, route.seconds, departMinute)
            suggested?.kind == asked -> suggested
            else -> StopPlans.forKind(asked, route.seconds, departMinute)
        }
        if (plan.kind == StopKind.STAY && !StopPlans.isLong(route.seconds)) {
            return@AgentTool ToolResult.error(
                "Stays are only offered on drives of ${StopPlans.LONG_TRIP / 3600} hours or more; this one is " +
                    "${RouteEta.durationText(route.seconds)}.",
            )
        }
        if (!spend(KEY_STOPS_QUOTA, DailyQuota.STOP_SEARCHES_PER_DAY)) {
            return@AgentTool ToolResult.error("Pinpoint has used today's ${DailyQuota.STOP_SEARCHES_PER_DAY} stop searches. It starts again tomorrow.")
        }
        val options = withTimeoutOrNull(STOP_STEP_MS) {
            suspendCancellableCoroutine<List<StopOption>?> { cont ->
                places.alongRoute(plan.kind, times.around(plan.atSeconds), from, apiMode, Instant.ofEpochMilli(now)) {
                    if (cont.isActive) cont.resume(it)
                }
            }
        } ?: return@AgentTool ToolResult.error("Couldn't look for stops just now. Check the phone's internet and try again.")

        val clock = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
        val list = JSONArray()
        options.take(5).forEach { o ->
            list.put(JSONObject()
                .put("name", o.name)
                .put("address", o.address ?: JSONObject.NULL)
                .put("stop", "${o.point.lat},${o.point.lng}")
                .put("place_id", o.placeId ?: JSONObject.NULL)
                .put("rating", o.rating ?: JSONObject.NULL)
                .put("ratings", o.ratings)
                .put("distanceFromStart", o.toMeters?.let { RouteEta.distanceText(it) } ?: JSONObject.NULL)
                .put("minutesFromStart", RouteEta.minutes(o.toSeconds))
                .put("arriveAround", clock.format(java.util.Date(now + o.toSeconds * 1000)))
                .put("extraMinutes", RouteEta.minutes(o.extraSeconds)))
        }
        ToolResult.json(JSONObject()
            .put("kind", plan.kind.name.lowercase(Locale.ROOT))
            .put("meal", plan.meal?.name?.lowercase(Locale.ROOT) ?: JSONObject.NULL)
            .put("trip", JSONObject()
                .put("duration", RouteEta.durationText(route.seconds))
                .put("distance", RouteEta.distanceText(route.meters)))
            .put("stops", list)
            .put("note", if (list.length() > 0) "Places and times from Google, leaving now, without live traffic."
                else "Nothing found along this part of the route. Another kind may find something (petrol pumps often have toilets)."))
    }

    private val landmarkFor = AgentTool(
        name = "landmark_for",
        title = "Landmark to tell the driver",
        description = "The best-known landmark near a destination, for telling an auto, Rapido or cab driver where " +
            "exactly to go: a metro pillar, flyover, bridge, metro or railway station, mall, theatre, temple or named junction within " +
            "450 m, with its distance and a ready line such as \"Balanagar Flyover, then 200 m left, Maithri Theatre\" " +
            "in English, Telugu and Hindi. Give place_id from search_place or list_saved_places, or \"lat,lng\". Left " +
            "and right assume the rider comes from where the phone is now (or from); without a start it gives a " +
            "compass direction. The user's own landmarks come first: ones they marked on the map, their saved places " +
            "near the destination, ones they showed a driver before, and text they typed for this place. " +
            "Data from Google Places (ranked by review count) and OpenStreetMap; it can miss spots drivers know.",
        inputSchema = schema {
            string("place_id", "The destination: a place_id from search_place or list_saved_places, or \"lat,lng\"", required = true)
            string("name", "The destination's name, such as \"Maithri Theatre\". Keeps it out of its own landmarks")
            string("from", "Optional \"lat,lng\" or saved place_id the rider comes from. Default: where the phone is now")
        },
        readOnly = true,
    ) { args ->
        val id = args.optString("place_id").trim()
        require(id.isNotEmpty()) { "place_id is empty" }
        val givenName = args.optString("name").trim().take(80).ifEmpty { null }
        val fromId = args.optString("from").trim().ifEmpty { null }

        // The destination and the start are found side by side; a missing start only loses left and right.
        val (target, start) = coroutineScope {
            val destJob = async { resolveTarget(id, givenName, ROUTE_LOOKUP_MS) }
            val startJob = async {
                if (fromId != null) (resolveTarget(fromId, null, ROUTE_LOOKUP_MS) as? Target.Found)?.point
                else runCatching { currentLocation(LANDMARK_LOCATION_WAIT_MS) }.getOrNull()
                    ?.let { Point(it.location.latitude, it.location.longitude) }
            }
            destJob.await() to startJob.await()
        }
        val dest = when (target) {
            is Target.Found -> target
            is Target.Problem -> return@AgentTool ToolResult.error(target.message)
        }
        val point = dest.point
        val destName = givenName ?: dest.saved?.place?.name?.takeIf { it.isNotBlank() }
            ?: withTimeoutOrNull(2_500) { describe(point) }?.name
        val answer = LandmarkFinder(this, places).find(point, destName, start, LANDMARK_FIND_MS)

        fun optionJson(o: RankedLandmark) = JSONObject()
            .put("name", o.landmark.name)
            .put("kind", o.landmark.kind.key)
            .put("distanceMeters", o.distanceM.roundToInt())
            .put("way", o.directions.way.name.lowercase(Locale.ROOT))
            .put("lat", o.near.lat)
            .put("lng", o.near.lng)
            .put("source", o.landmark.source.key)
            .put("reviews", o.landmark.reviews ?: JSONObject.NULL)
            .put("toldBefore", o.picked)
            .put("line", DriverLine.build(o, destName, DriverLang.EN))

        val best = answer.options.firstOrNull()
        val lines = JSONObject()
        when {
            answer.own != null -> DriverLang.entries.forEach { lines.put(it.key, DriverLine.own(answer.own, destName)) }
            best != null -> DriverLang.entries.forEach { lines.put(it.key, DriverLine.build(best, destName, it)) }
        }
        val notes = buildList {
            if (answer.own != null) add("The user typed their own landmark for this place, so the line uses it.")
            if (best?.directions?.turn == true) add("Left/right assume the rider reaches the landmark from where the phone is now" +
                (if (fromId != null) " (from)" else "") + ", so check it.")
            if (best == null && answer.own == null) add("No well-known landmark within 450 m.")
            if (LandmarkGap.OSM_FAILED in answer.gaps) add("OpenStreetMap (flyovers, bridges, junctions) didn't answer in time; asking again in a minute may find more." +
                (LandmarkFinder.lastOsmProblem?.let { " Last problem: $it." } ?: ""))
            if (LandmarkGap.GOOGLE_CAP in answer.gaps) add("Today's Google landmark searches are used up, so only road data was used.")
            if (LandmarkGap.GOOGLE_FAILED in answer.gaps || LandmarkGap.GOOGLE_OFF in answer.gaps) add("Google Places didn't answer, so only road data was used.")
        }
        ToolResult.json(JSONObject()
            .put("destination", JSONObject().put("name", destName ?: JSONObject.NULL).put("lat", point.lat).put("lng", point.lng))
            .put("best", best?.let { optionJson(it) } ?: JSONObject.NULL)
            .put("yourLandmark", answer.own?.text ?: JSONObject.NULL)
            .put("lines", lines)
            .put("others", JSONArray().apply { answer.options.drop(1).forEach { put(optionJson(it)) } })
            .put("note", if (notes.isEmpty()) JSONObject.NULL else notes.joinToString(" ")))
    }

    private val startNavigation = AgentTool(
        name = "start_navigation",
        title = "Start navigation",
        description = "Gets turn-by-turn navigation ready in Pinpoint to a place, and shows a notification on the phone; " +
            "guidance starts when the user taps it. Give place_id from search_place (or \"lat,lng\"), and a name. " +
            "stops adds up to $MAX_STOPS places to go through on the way, from find_stops or search_place.",
        inputSchema = schema {
            string("place_id", "A place_id from search_place or list_saved_places, or \"lat,lng\"", required = true)
            string("name", "What to call the destination, such as the place's name")
            string("mode", "car (default), two_wheeler or walk")
            string("stops", "Optional stops on the way, in order, up to $MAX_STOPS: each a place_id or \"lat,lng\", separated by \";\"")
            string("stop_names", "The stops' names in the same order, separated by \";\"")
        },
        readOnly = false,
    ) { args ->
        val id = args.optString("place_id").trim()
        require(id.isNotEmpty()) { "place_id is empty" }
        val name = args.optString("name").trim().take(80).ifEmpty { null }
        val modeKey = args.optString("mode").trim().lowercase(Locale.ROOT).ifEmpty { "car" }
        val mode = TravelMode.entries.firstOrNull { it.key == modeKey }
            ?: throw IllegalArgumentException("mode must be car, two_wheeler or walk")
        val target = when (val t = resolveTarget(id, name, 15_000)) {
            is Target.Found -> t
            is Target.Problem -> return@AgentTool ToolResult.error(t.message)
        }
        val point = target.point
        val savedPlace = target.saved
        val title = name ?: savedPlace?.label ?: describe(point)?.name ?: "Dropped pin"

        val stopIds = splitStops(args.optString("stops"))
        require(stopIds.size <= MAX_STOPS) { "At most $MAX_STOPS stops" }
        val stopNames = splitStops(args.optString("stop_names"))
        val stops = stopIds.mapIndexed { i, stopId ->
            val stop = when (val t = resolveTarget(stopId, stopNames.getOrNull(i), 15_000)) {
                is Target.Found -> t
                is Target.Problem -> return@AgentTool ToolResult.error("stops: " + t.message)
            }
            val label = stopNames.getOrNull(i)?.take(80) ?: stop.saved?.label ?: describe(stop.point)?.name ?: "Stop ${i + 1}"
            label to stop.point
        }

        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) {
            return@AgentTool ToolResult.error("Pinpoint's notifications are off, so it can't offer the navigation.")
        }
        nm.createNotificationChannel(NotificationChannel(CH_AGENT, getString(R.string.agent_channel), NotificationManager.IMPORTANCE_HIGH))
        val intent = Intent(this, MainActivity::class.java)
            .setAction(MainActivity.ACTION_AGENT_NAVIGATE)
            .putExtra(MainActivity.EXTRA_LAT, point.lat)
            .putExtra(MainActivity.EXTRA_LNG, point.lng)
            .putExtra(MainActivity.EXTRA_NAME, title)
            .putExtra(MainActivity.EXTRA_MODE, mode.key)
            .putExtra(MainActivity.EXTRA_STOP_NAMES, stops.map { it.first }.toTypedArray())
            .putExtra(MainActivity.EXTRA_STOP_LATS, stops.map { it.second.lat }.toDoubleArray())
            .putExtra(MainActivity.EXTRA_STOP_LNGS, stops.map { it.second.lng }.toDoubleArray())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        var text = getString(R.string.agent_nav_text, agentName(), getString(mode.label))
        // The stops are named, so the user knows what they're starting.
        if (stops.isNotEmpty()) text = getString(R.string.agent_nav_via, stops.joinToString(", ") { it.first }) + " " + text
        nm.notify(NOTIFY_NAV, NotificationCompat.Builder(this, CH_AGENT)
            .setSmallIcon(R.drawable.ic_navigation)
            .setContentTitle(getString(R.string.agent_nav_title, title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())
        ToolResult.json(JSONObject()
            .put("ready", true)
            .put("stops", JSONArray(stops.map { it.first }))
            .put("destination", title)
            .put("lat", point.lat)
            .put("lng", point.lng)
            .put("mode", mode.key)
            .put("note", "The user taps the notification on the phone to start guidance."))
    }

    private val shareMyLocation = AgentTool(
        name = "share_my_location",
        title = "Text my location",
        description = "Texts where the phone is now, as a Google Maps link, to a phone number (find it with a contacts " +
            "app's tools). It can't be taken back, so get the user's OK first. If " +
            "Pinpoint can't text by itself, it shows a notification that opens the messaging app with the text ready.",
        inputSchema = schema {
            string("number", "Phone number to text", required = true)
            string("message", "Words to put before the link (default \"My location:\")")
        },
        readOnly = false,
    ) { args ->
        val number = SosLogic.cleanNumber(args.optString("number"))
            ?: throw IllegalArgumentException("That isn't a phone number")
        val words = args.optString("message").trim().take(300).ifEmpty { "My location:" }
        val l = currentLocation()
        val link = mapsLink(Point(l.location.latitude, l.location.longitude))
        // A position more than two minutes old says when it was taken, so whoever gets it isn't misled.
        val asOf = if (l.ageSeconds > 120) {
            " (as of " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(l.location.time)) + ")"
        } else ""
        val text = "$words $link$asOf"
        val sent = withContext(Dispatchers.Default) { DirectSms.send(this@PinpointAgentTools, listOf(number), text) } > 0
        if (sent) {
            return@AgentTool ToolResult.json(JSONObject().put("texted", number).put("text", text).putFix(l))
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) {
            return@AgentTool ToolResult.error("Pinpoint can't text by itself and its notifications are off, so nothing was sent.")
        }
        nm.createNotificationChannel(NotificationChannel(CH_AGENT, getString(R.string.agent_channel), NotificationManager.IMPORTANCE_HIGH))
        val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
            .putExtra("sms_body", text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(this, number.hashCode(), sms, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(NOTIFY_SHARE, NotificationCompat.Builder(this, CH_AGENT)
            .setSmallIcon(R.drawable.ic_live)
            .setContentTitle(getString(R.string.agent_share_title, number))
            .setContentText(getString(R.string.agent_share_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())
        ToolResult.json(JSONObject()
            .put("texted", false)
            .put("shown", true)
            .putFix(l)
            .put("note", "Pinpoint can't text by itself (texting isn't allowed for it), so the user taps the notification and then Send in the messaging app."))
    }
}

private const val NOTIFY_NAV = 7100
private const val SAVED_PREFIX = "saved:"
/** Under the bridge's 20-second limit for read-only tools, with room for the address lookup. */
private const val LOCATION_WAIT_MS = 12_000L
private const val NOTIFY_SHARE = 7101
/** For route_eta: a shorter wait for the fix, then up to two lookups, under the 20-second limit. */
private const val ROUTE_LOCATION_WAIT_MS = 6_000L
private const val ROUTE_LOOKUP_MS = 6_000L
private const val ROUTE_WAIT_MS = 9_000L
/** For landmark_for: a short wait for the start (it only adds left and right), then the searches, under 20 seconds. */
private const val LANDMARK_LOCATION_WAIT_MS = 4_000L
private const val LANDMARK_FIND_MS = 10_000L
/** MainActivity's settings and daily caps, shared so Meetup and agents count against one cap. */
private const val APP_PREFS = "pinpoint"
private const val KEY_EXACT_TWO_WHEELER = "meetup_exact_two_wheeler"
private const val KEY_ROUTES_QUOTA = "quota_routes"
private const val KEY_STOPS_QUOTA = "quota_stops"
/** For find_stops: a short wait for the fix, then a route and a search, under the 20-second limit. */
private const val STOP_LOCATION_WAIT_MS = 5_000L
private const val STOP_STEP_MS = 6_000L
private val stopRoutes = java.util.concurrent.ConcurrentHashMap<String, PlanRoute>()
