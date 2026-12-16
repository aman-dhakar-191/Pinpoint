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
import io.github.amandhakar.pinpoint.live.DirectSms
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.SosLogic
import io.github.amandhakar.pinpoint.location.LocationFinder
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.PlaceSearch
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.SavedPlaces
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.Locale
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
            "list_saved_places lists them all. Pass a place id to start_navigation. Navigation starts when the user " +
            "taps the notification Pinpoint shows."

    override fun tools(): List<AgentTool> = listOf(whereAmI, searchPlace, listSavedPlaces, startNavigation, shareMyLocation)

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
            "it never uses the phone's location by itself.",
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

    private val startNavigation = AgentTool(
        name = "start_navigation",
        title = "Start navigation",
        description = "Gets turn-by-turn navigation ready in Pinpoint to a place, and shows a notification on the phone; " +
            "guidance starts when the user taps it. Give place_id from search_place (or \"lat,lng\"), and a name.",
        inputSchema = schema {
            string("place_id", "A place_id from search_place or list_saved_places, or \"lat,lng\"", required = true)
            string("name", "What to call the destination, such as the place's name")
            string("mode", "car (default), two_wheeler or walk")
        },
        readOnly = false,
    ) { args ->
        val id = args.optString("place_id").trim()
        require(id.isNotEmpty()) { "place_id is empty" }
        val name = args.optString("name").trim().take(80).ifEmpty { null }
        val modeKey = args.optString("mode").trim().lowercase(Locale.ROOT).ifEmpty { "car" }
        val mode = TravelMode.entries.firstOrNull { it.key == modeKey }
            ?: throw IllegalArgumentException("mode must be car, two_wheeler or walk")
        val savedPlace = id.takeIf { it.startsWith(SAVED_PREFIX) }?.let { sid ->
            SavedPlaces(this).load().firstOrNull { it.id == sid.removePrefix(SAVED_PREFIX) }
                ?: return@AgentTool ToolResult.error("That saved place isn't in Pinpoint any more. Use list_saved_places again.")
        }
        val point = savedPlace?.point ?: parseLatLng(id) ?: withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Place?> { cont ->
                PlaceSearch(this@PinpointAgentTools).resolve(Place(name ?: "", null, null, placeId = id)) { if (cont.isActive) cont.resume(it) }
            }
        }?.point ?: return@AgentTool ToolResult.error("Couldn't find where that place is. Search again and use a place_id from search_place.")
        val title = name ?: savedPlace?.label ?: describe(point)?.name ?: "Dropped pin"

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
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = getString(R.string.agent_nav_text, agentName(), getString(mode.label))
        nm.notify(NOTIFY_NAV, NotificationCompat.Builder(this, CH_AGENT)
            .setSmallIcon(R.drawable.ic_navigation)
            .setContentTitle(getString(R.string.agent_nav_title, title))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())
        ToolResult.json(JSONObject()
            .put("ready", true)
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
