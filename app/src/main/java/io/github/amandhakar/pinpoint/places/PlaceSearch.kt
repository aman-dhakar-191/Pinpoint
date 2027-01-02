package io.github.amandhakar.pinpoint.places

import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.amandhakar.pinpoint.BuildConfig
import io.github.amandhakar.pinpoint.live.DailyQuota
import io.github.amandhakar.pinpoint.live.Meetup
import io.github.amandhakar.pinpoint.live.MeetupRoutes
import io.github.amandhakar.pinpoint.live.PlanRoute
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.Spot
import io.github.amandhakar.pinpoint.live.SpotKind
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Finds places by name, and names a spot on the map.
 *
 * Search uses Google's Places API (New) with the app's Maps key, in sessions: typing sends
 * autocomplete requests and picking a result asks for that place's location only (Place Details
 * Essentials). Both have 10,000 free requests a month. If the key isn't allowed to use Places,
 * search falls back to Android's own geocoder, which is free but knows fewer businesses.
 * Naming a spot always uses Android's geocoder.
 */
class PlaceSearch(private val context: Context) {
    private val executor = Executors.newFixedThreadPool(3) // A slow lookup mustn't hold up typing.
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var placesWorks = BuildConfig.MAPS_API_KEY.isNotEmpty()
    @Volatile private var sessionToken = newToken()
    private var searchCount = 0

    /** The key isn't allowed to use this Google API. */
    class PlacesUnavailable(message: String) : IOException(message)

    /** Results for [query], nearest first where known. [onResult] gets null when search failed. */
    fun search(query: String, near: Point?, onResult: (List<Place>?) -> Unit) {
        val count = ++searchCount
        executor.execute {
            val result = try {
                val pillar = Pillars.parseQuery(query)
                when {
                    !placesWorks -> geocode(query, near)
                    pillar != null -> pillarSearch(query, pillar, near) ?: autocomplete(query, near)
                    else -> autocomplete(query, near)
                }
            } catch (e: PlacesUnavailable) {
                Log.w(TAG, "Places search unavailable, using the geocoder: ${e.message}")
                placesWorks = false
                runCatching { geocode(query, near) }.getOrNull()
            } catch (e: Exception) {
                Log.w(TAG, "Search failed", e)
                null
            }
            main.post { if (count == searchCount) onResult(result) }
        }
    }

    /** Looks up where a search suggestion is. Ends the search session. */
    fun resolve(place: Place, onResult: (Place?) -> Unit) {
        if (place.point != null) {
            onResult(place)
            return
        }
        val id = place.placeId ?: return onResult(null)
        val token = sessionToken
        sessionToken = newToken()
        executor.execute {
            val point = try {
                val url = "$PLACES/places/${URLEncoder.encode(id, "UTF-8")}?sessionToken=${URLEncoder.encode(token, "UTF-8")}"
                PlacesJson.location(request("GET", url, body = null, fieldMask = "location"))
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't look up the place", e)
                null
            }
            main.post { onResult(point?.let { place.copy(point = it) }) }
        }
    }

    /**
     * Places near [center] for a group to meet at: one Nearby Search request, which Pinpoint only
     * sends when someone taps Find spots. [onResult] gets the places, or null, and whether the key
     * isn't allowed to use Places.
     */
    fun nearby(center: Point, radiusM: Double, kind: SpotKind, onResult: (spots: List<Spot>?, placesOff: Boolean) -> Unit) {
        if (BuildConfig.MAPS_API_KEY.isEmpty()) {
            onResult(null, true)
            return
        }
        executor.execute {
            var off = false
            val spots = try {
                Meetup.nearbySpots(
                    request("POST", "$PLACES/places:searchNearby", Meetup.nearbyBody(center, radiusM, kind), fieldMask = Meetup.NEARBY_FIELDS),
                )
            } catch (e: PlacesUnavailable) {
                Log.w(TAG, "Nearby search unavailable: ${e.message}")
                off = true
                null
            } catch (e: Exception) {
                Log.w(TAG, "Nearby search failed", e)
                null
            }
            main.post { onResult(spots, off) }
        }
    }

    /**
     * Each of [from]'s road route to [to], one Routes API request each. [onResult] gets a route
     * per start (null where there's none), or null if the requests failed, and whether the key
     * isn't allowed to use the Routes API.
     */
    fun routes(
        from: List<Point>,
        to: Point,
        apiMode: String,
        via: List<Point> = emptyList(),
        timed: Boolean = false,
        onResult: (routes: List<PlanRoute?>?, routesOff: Boolean) -> Unit,
    ) {
        if (BuildConfig.MAPS_API_KEY.isEmpty()) {
            onResult(null, true)
            return
        }
        executor.execute {
            var off = false
            var failed = 0
            val routes = try {
                from.map { start ->
                    try {
                        val fields = if (timed) MeetupRoutes.TIMED_FIELDS else MeetupRoutes.FIELDS
                        MeetupRoutes.parse(request("POST", MeetupRoutes.URL, MeetupRoutes.body(start, to, apiMode, via), fieldMask = fields))
                    } catch (e: PlacesUnavailable) {
                        throw e
                    } catch (e: Exception) {
                        // One person with no road route (an island, say) shouldn't hide the others'.
                        Log.w(TAG, "A route failed", e)
                        failed++
                        null
                    }
                }.takeUnless { failed == from.size }
            } catch (e: PlacesUnavailable) {
                Log.w(TAG, "Routes unavailable: ${e.message}")
                off = true
                null
            }
            main.post { onResult(routes, off) }
        }
    }

    /**
     * Places to stop at along a stretch of a route: one Text Search request, best first. [onResult]
     * gets null if it failed.
     */
    fun alongRoute(
        kind: StopKind,
        slice: RouteTimes.Slice,
        origin: Point,
        travelMode: String,
        depart: Instant,
        onResult: (List<StopOption>?) -> Unit,
    ) {
        if (BuildConfig.MAPS_API_KEY.isEmpty()) {
            onResult(null)
            return
        }
        executor.execute {
            val found = try {
                val body = StopSearch.body(kind, slice, origin, travelMode)
                StopSearch.parse(request("POST", "$PLACES/places:searchText", body, StopSearch.FIELDS), kind, slice.endSeconds, depart)
            } catch (e: Exception) {
                Log.w(TAG, "Stop search failed", e)
                null
            }
            main.post { onResult(found) }
        }
    }

    /**
     * A Places API (New) POST to [path], such as "places:searchNearby", on the calling thread. For
     * [LandmarkFinder], which runs its own threads. Throws [PlacesUnavailable] when the key isn't allowed.
     */
    fun postBlocking(path: String, body: String, fieldMask: String): String =
        request("POST", "$PLACES/$path", body, fieldMask)

    /**
     * A Places API (New) GET of [path], such as "places/ID", on the calling thread. For
     * [PlaceDetailsFinder]. Throws [PlacesUnavailable] when the key isn't allowed.
     */
    fun getBlocking(path: String, fieldMask: String?): String =
        request("GET", "$PLACES/$path", body = null, fieldMask = fieldMask)

    /** A name and address for a spot on the map, or null. */
    fun describe(point: Point, onResult: (Place?) -> Unit) {
        executor.execute {
            val place = runCatching { reverseGeocode(point) }.getOrNull()
            main.post { onResult(place) }
        }
    }

    /**
     * A pillar by its number: autocomplete doesn't find pillars, Text Search does. The user's own marked
     * pillars come first. Null when today's lookups are used up, to fall back to an ordinary search.
     */
    private fun pillarSearch(query: String, code: Pillars.Code, near: Point?): List<Place>? {
        val own = LandmarkFinder.markedPillars(context, code)
        val key = query.trim().lowercase()
        pillarResults[key]?.let { return own + it }
        if (!spendPillarSearch()) return own.ifEmpty { null }
        val body = Pillars.searchBody(query, code, near)
        val found = try {
            Pillars.results(code, Pillars.parseHits(request("POST", "$PLACES/places:searchText", body, Pillars.FIELDS)))
        } catch (e: PlacesUnavailable) {
            Log.w(TAG, "Pillar search unavailable: ${e.message}")
            return own.ifEmpty { null }
        } catch (e: IOException) {
            if (own.isEmpty()) throw e
            return own
        }
        if (pillarResults.size >= MAX_PILLAR_RESULTS) pillarResults.clear()
        pillarResults[key] = found
        return own + found
    }

    /** Counts [n] metro pillar requests against today's cap; false when they don't fit in it. */
    fun spendPillarSearch(n: Int = 1): Boolean = synchronized(pillarResults) {
        val prefs = context.getSharedPreferences("pinpoint", Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val quota = DailyQuota.parse(prefs.getString("quota_pillars", null))
        if (!quota.allows(today, n, DailyQuota.PILLAR_SEARCHES_PER_DAY)) return false
        prefs.edit().putString("quota_pillars", quota.spend(today, n).encode()).apply()
        true
    }

    private fun autocomplete(query: String, near: Point?): List<Place> {
        val json = request("POST", "$PLACES/places:autocomplete", PlacesJson.autocompleteBody(query, sessionToken, near), fieldMask = null)
        return PlacesJson.suggestions(json)
    }

    @Suppress("DEPRECATION") // The listener versions need API 33.
    private fun geocode(query: String, near: Point?): List<Place> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context)
        val found = if (near != null) {
            // About 1 degree around you first, then anywhere.
            geocoder.getFromLocationName(query, 5, near.lat - 1, near.lng - 1, near.lat + 1, near.lng + 1)
                ?.takeIf { it.isNotEmpty() } ?: geocoder.getFromLocationName(query, 5)
        } else {
            geocoder.getFromLocationName(query, 5)
        }
        return found.orEmpty().map { it.toPlace(fallbackName = query) }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(point: Point): Place? {
        if (!Geocoder.isPresent()) return null
        val address = Geocoder(context).getFromLocation(point.lat, point.lng, 1)?.firstOrNull() ?: return null
        return address.toPlace(fallbackName = null)?.copy(point = point)
    }

    private fun Address.toPlace(fallbackName: String?): Place {
        val line = getAddressLine(0)
        val name = featureName?.takeIf { it.isNotBlank() && !it.all { c -> c.isDigit() || c == '+' } }
            ?: thoroughfare ?: subLocality ?: locality ?: fallbackName ?: line ?: ""
        return Place(
            name = name,
            address = line?.takeIf { it != name },
            point = if (hasLatitude() && hasLongitude()) Point(latitude, longitude) else null,
        )
    }

    private fun request(method: String, url: String, body: String?, fieldMask: String?): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("X-Goog-Api-Key", BuildConfig.MAPS_API_KEY)
            // The key is restricted to this Android app; Google checks these against it.
            connection.setRequestProperty("X-Android-Package", context.packageName)
            certificateSha1?.let { connection.setRequestProperty("X-Android-Cert", it) }
            fieldMask?.let { connection.setRequestProperty("X-Goog-FieldMask", it) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 403 || (code == 400 && "API_KEY" in text)) throw PlacesUnavailable("HTTP $code")
            if (code !in 200..299) throw IOException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }

    /** SHA-1 of the app's signing certificate, as the X-Android-Cert header wants it. */
    @Suppress("DEPRECATION")
    private val certificateSha1: String? by lazy {
        runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val bytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching null
            MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }

    private companion object {
        const val TAG = "PinpointSearch"
        const val PLACES = "https://places.googleapis.com/v1"
        const val MAX_PILLAR_RESULTS = 50

        /** Pillar searches answered in this run of the app, so typing one again costs nothing. */
        val pillarResults = java.util.concurrent.ConcurrentHashMap<String, List<Place>>()

        fun newToken() = UUID.randomUUID().toString()
    }
}
