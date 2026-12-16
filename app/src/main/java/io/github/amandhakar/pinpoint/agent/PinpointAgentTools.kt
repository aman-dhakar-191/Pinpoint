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
            "OK first. search_place gives place ids; pass one to " +
            "start_navigation. Navigation starts when the user taps the notification Pinpoint shows."

    override fun tools(): List<AgentTool> = listOf(whereAmI, searchPlace, startNavigation, shareMyLocation)

    private companion object {
        const val CH_AGENT = "agent_actions"
    }

    private fun needLocation() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) throw SecurityException("Pinpoint isn't allowed to use location. Open Pinpoint and allow location.")
        if (!LocationFinder(this).isLocationOn()) throw IllegalStateException("Location is switched off on the phone.")
    }

    /** A fresh fix if one comes within 15 seconds, otherwise the last known one. */
    private suspend fun currentLocation(): Location {
        needLocation()
        val finder = LocationFinder(this)
        val fresh = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                finder.current { if (cont.isActive) cont.resume(it) }
            }
        }
        return fresh ?: finder.lastKnown() ?: throw IllegalStateException("The phone couldn't find its location just now.")
    }

    private suspend fun describe(point: Point): Place? = withTimeoutOrNull(8_000) {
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
            "Google Maps link.",
        readOnly = true,
    ) { _ ->
        val loc = currentLocation()
        val point = Point(loc.latitude, loc.longitude)
        val place = describe(point)
        ToolResult.json(JSONObject()
            .put("lat", loc.latitude)
            .put("lng", loc.longitude)
            .put("accuracyMeters", loc.accuracy.toInt())
            .put("fixTime", Instant.ofEpochMilli(loc.time).toString())
            .put("near", place?.name ?: JSONObject.NULL)
            .put("address", place?.address ?: JSONObject.NULL)
            .put("mapsLink", mapsLink(point)))
    }

    private val searchPlace = AgentTool(
        name = "search_place",
        title = "Search places",
        description = "Finds places by name or address (Google Places, or the phone's geocoder as a fallback). Returns " +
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
        val results = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<List<Place>?> { cont ->
                PlaceSearch(this@PinpointAgentTools).search(query, near) { if (cont.isActive) cont.resume(it) }
            }
        } ?: return@AgentTool ToolResult.error("Place search didn't work just now. Check the phone's internet and try again.")
        val list = JSONArray()
        results.take(5).forEach { p ->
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
            string("place_id", "A place_id from search_place, or \"lat,lng\"", required = true)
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
        val point = parseLatLng(id) ?: withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Place?> { cont ->
                PlaceSearch(this@PinpointAgentTools).resolve(Place(name ?: "", null, null, placeId = id)) { if (cont.isActive) cont.resume(it) }
            }
        }?.point ?: return@AgentTool ToolResult.error("Couldn't find where that place is. Search again and use a place_id from search_place.")
        val title = name ?: describe(point)?.name ?: "Dropped pin"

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
        val loc = currentLocation()
        val text = "$words ${mapsLink(Point(loc.latitude, loc.longitude))}"
        val sent = withContext(Dispatchers.Default) { DirectSms.send(this@PinpointAgentTools, listOf(number), text) } > 0
        if (sent) {
            return@AgentTool ToolResult.json(JSONObject().put("texted", number).put("text", text).put("accuracyMeters", loc.accuracy.toInt()))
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
            .put("note", "Pinpoint can't text by itself (texting isn't allowed for it), so the user taps the notification and then Send in the messaging app."))
    }
}

private const val NOTIFY_NAV = 7100
private const val NOTIFY_SHARE = 7101
