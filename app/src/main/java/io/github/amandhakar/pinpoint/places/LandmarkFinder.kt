package io.github.amandhakar.pinpoint.places

import android.content.Context
import android.util.Log
import io.github.amandhakar.pinpoint.BuildConfig
import io.github.amandhakar.pinpoint.live.DailyQuota
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.distanceMeters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Finds landmarks near a destination for "Tell the driver": Google Places (popular places, by review
 * count) and OpenStreetMap through the Overpass API (flyovers, bridges, stations, junctions, Wikidata
 * links), side by side. Results are kept per grid cell of about 220 m for 30 days, so going somewhere
 * again, or somewhere close, needs no new request. The public Overpass server limits how often it can
 * be asked, so after a refusal Pinpoint waits a minute before asking it again.
 */
class LandmarkFinder(private val context: Context, private val search: PlaceSearch) {

    data class Answer(
        val options: List<RankedLandmark>,
        val own: OwnLandmark?,
        val gaps: Set<LandmarkGap>,
    )

    /**
     * Landmarks for [dest], best first, within [budgetMs]. A search that's still running when time is up
     * keeps going and fills the cache, so asking again a little later finds it.
     */
    suspend fun find(dest: Point, destName: String?, from: Point?, budgetMs: Long = 12_000): Answer {
        val key = Landmarks.cellKey(dest)
        val center = Landmarks.cellCenter(dest)
        val gaps = mutableSetOf<LandmarkGap>()

        // Road landmarks come from the copy built into the app where it covers the destination, so they don't
        // depend on the public Overpass servers, which are often full. Elsewhere, from Overpass.
        val bundled = bundledNear(dest)
        val osmJob: Deferred<List<Landmark>?> = bundled?.let { CompletableDeferred<List<Landmark>?>(it) }
            ?: cache.get(context, key, OSM)?.let { CompletableDeferred<List<Landmark>?>(it) }
            ?: background.async { fetchOsm(center)?.also { cache.put(context, key, OSM, it) } }

        val cachedGoogle = cache.get(context, key, GOOGLE)
        val googleJob: Deferred<List<Landmark>?>? = when {
            cachedGoogle != null -> CompletableDeferred<List<Landmark>?>(cachedGoogle)
            BuildConfig.MAPS_API_KEY.isEmpty() || placesOff -> {
                gaps.add(LandmarkGap.GOOGLE_OFF)
                null
            }
            !spendGoogle() -> {
                gaps.add(LandmarkGap.GOOGLE_CAP)
                null
            }
            else -> background.async { fetchGoogle(center)?.also { cache.put(context, key, GOOGLE, it) } }
        }

        // Metro pillars, only for destinations along a metro line. Without them the answer is still good,
        // so a failure or a used-up cap isn't reported.
        val pillarJob: Deferred<List<Landmark>?>? = cache.get(context, key, PILLAR)?.let { CompletableDeferred<List<Landmark>?>(it) }
            ?: if (BuildConfig.MAPS_API_KEY.isNotEmpty() && !placesOff && nearMetro(dest) && search.spendPillarSearch(Pillars.LINES.size)) {
                background.async { fetchPillars(key, center) }
            } else {
                null
            }

        val started = System.currentTimeMillis()
        val osm = withTimeoutOrNull(budgetMs) { osmJob.await() }
        val left = (budgetMs - (System.currentTimeMillis() - started)).coerceAtLeast(500)
        val google = googleJob?.let { job -> withTimeoutOrNull(left) { job.await() } }
        val pillarTime = (budgetMs - (System.currentTimeMillis() - started)).coerceAtLeast(500)
        val pillars = pillarJob?.let { job -> withTimeoutOrNull(pillarTime) { job.await() } }.orEmpty()
        if (osm == null) gaps.add(LandmarkGap.OSM_FAILED)
        if (googleJob != null && google == null) gaps.add(if (placesOff) LandmarkGap.GOOGLE_OFF else LandmarkGap.GOOGLE_FAILED)

        val found = osm.orEmpty() + google.orEmpty() + pillars
        val options = Landmarks.rank(
            found, dest, destName, from,
            picked = memory.pickedNear(context, dest),
            own = memory.markedNear(context, dest) + savedNear(dest),
        )
        return Answer(options, memory.ownFor(context, dest), gaps)
    }

    /**
     * The user's saved places near [dest], as landmarks. Home and Work go by the place's own name, since a
     * driver doesn't know "Home"; other places by the name the user gave them.
     */
    private fun savedNear(dest: Point): List<Landmark> = SavedPlaces(context).load().mapNotNull { p ->
        if (distanceMeters(p.point, dest) > Landmarks.MAX_DISTANCE_M) return@mapNotNull null
        val name = when (p.kind) {
            SavedKind.OTHER -> p.label.ifBlank { p.place.name }
            else -> p.place.name.takeIf { it.isNotBlank() && it != p.label }
        }?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Landmark(name, LandmarkKind.OTHER, p.point, LandmarkSource.SAVED)
    }

    /** Saves a landmark the user marked on the map; it's offered first for any destination near it. */
    fun addMarked(name: String, point: Point) =
        memory.addMarked(context, Landmark(name.trim().take(80), LandmarkKind.OTHER, point, LandmarkSource.MARKED))

    fun removeMarked(landmark: Landmark) = memory.removeMarked(context, landmark)

    /** Remembers [option] as one the user told a driver, so it ranks first near here next time. */
    fun rememberPick(option: RankedLandmark) {
        // The user's own saved and marked places already come first.
        if (option.landmark.source == LandmarkSource.SAVED || option.landmark.source == LandmarkSource.MARKED) return
        memory.addPick(context, option.landmark.copy(point = option.near, shape = emptyList()))
    }

    /** The user's own line for a destination, available without searching. */
    fun own(dest: Point): OwnLandmark? = memory.ownFor(context, dest)

    fun saveOwn(dest: Point, text: String) = memory.setOwn(context, dest, text)

    fun removeOwn(dest: Point) = memory.removeOwn(context, dest)

    /** Road landmarks within the search radius of [dest] from the built-in city file, or null when no file covers it. */
    private fun bundledNear(dest: Point): List<Landmark>? {
        val city = bundledCities(context).firstOrNull { it.covers(dest) } ?: return null
        val reach = Landmarks.MAX_DISTANCE_M + 50
        return city.landmarks.filter { l ->
            // A cheap box check first: a degree of latitude is about 111 km.
            kotlin.math.abs(l.point.lat - dest.lat) < 0.05 && kotlin.math.abs(l.point.lng - dest.lng) < 0.05 &&
                distanceMeters(Landmarks.nearestPoint(l, dest), dest) <= reach
        }
    }

    /** Whether a built metro station in the city file is within [METRO_REACH_M] of [dest]. */
    private fun nearMetro(dest: Point): Boolean {
        val city = bundledCities(context).firstOrNull { it.covers(dest) } ?: return false
        return city.landmarks.any {
            it.kind == LandmarkKind.METRO && !it.name.contains("(u/c)") && distanceMeters(it.point, dest) <= METRO_REACH_M
        }
    }

    /** One request per corridor, side by side. Kept for the cell only when all of them answered. */
    private suspend fun fetchPillars(cell: String, center: Point): List<Landmark>? = coroutineScope {
        val answers = Pillars.LINES.map { line ->
            async {
                runCatching {
                    Pillars.parseHits(search.postBlocking("places:searchText", Pillars.aroundBody(center, line), Pillars.FIELDS))
                }.onFailure { Log.w(TAG, "Metro pillar lookup failed", it) }.getOrNull()
            }
        }.awaitAll()
        if (answers.all { it == null }) return@coroutineScope null
        val found = Pillars.landmarks(answers.filterNotNull().flatten())
        if (answers.none { it == null }) cache.put(context, cell, PILLAR, found)
        found
    }

    private fun spendGoogle(): Boolean {
        val prefs = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val quota = DailyQuota.parse(prefs.getString(KEY_QUOTA, null))
        if (!quota.allows(today, 1, DailyQuota.LANDMARK_SEARCHES_PER_DAY)) return false
        prefs.edit().putString(KEY_QUOTA, quota.spend(today, 1).encode()).apply()
        return true
    }

    private fun fetchGoogle(center: Point): List<Landmark>? = try {
        Landmarks.parseGoogle(search.postBlocking("places:searchNearby", Landmarks.googleBody(center), Landmarks.GOOGLE_FIELDS))
    } catch (e: PlaceSearch.PlacesUnavailable) {
        Log.w(TAG, "Places not allowed for landmarks: ${e.message}")
        placesOff = true
        null
    } catch (e: Exception) {
        Log.w(TAG, "Google landmarks failed", e)
        null
    }

    private fun fetchOsm(center: Point): List<Landmark>? {
        val query = Landmarks.overpassQuery(center)
        for (server in OVERPASS_SERVERS) {
            if (System.currentTimeMillis() < (osmWaitUntil[server] ?: 0L)) continue
            val host = URL(server).host
            try {
                val body = overpass(server, query)
                if (!body.trimStart().startsWith("{")) throw IOException("not JSON: " + plain(body))
                return Landmarks.parseOverpass(body).also { osmProblems.clear() }
            } catch (e: Busy) {
                Log.w(TAG, "$server is busy: ${e.message}")
                osmProblems[host] = "busy (${e.message})"
                osmWaitUntil[server] = System.currentTimeMillis() + OSM_BACKOFF_MS
            } catch (e: Exception) {
                Log.w(TAG, "$server failed", e)
                osmProblems[host] = "${e.javaClass.simpleName} ${e.message.orEmpty()}".trim().take(220)
            }
        }
        return null
    }

    private class Busy(message: String) : IOException(message)

    /** An error page as plain words, for the logs and agents: Overpass explains what it didn't like. */
    private fun plain(page: String): String =
        page.replace(Regex("(?s)<head>.*?</head>"), " ").replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\s+"), " ").trim().take(200)

    private fun overpass(server: String, query: String): String {
        val connection = URL(server).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5_000
            // Longer than any caller waits: a slow answer still lands in the cache for the next ask.
            connection.readTimeout = 30_000
            // Overpass asks apps to say who they are.
            connection.setRequestProperty("User-Agent", "Pinpoint/${BuildConfig.VERSION_NAME} (Android)")
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            connection.doOutput = true
            connection.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            val code = connection.responseCode
            if (code == 429 || code == 502 || code == 503 || code == 504) throw Busy("HTTP $code")
            if (code !in 200..299) {
                val why = plain(connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
                throw IOException("HTTP $code $why".trim())
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TAG = "PinpointLandmarks"
        private const val OSM = "osm"
        private const val GOOGLE = "google"
        private const val PILLAR = "pillar2"
        /** Stations are about 1 km apart, so anywhere along a line is this close to one. */
        private const val METRO_REACH_M = 1_000.0
        private const val APP_PREFS = "pinpoint"
        private const val KEY_QUOTA = "quota_landmarks"
        private const val OSM_BACKOFF_MS = 60_000L

        /** The main public server first, then a well-known mirror. */
        private val OVERPASS_SERVERS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
        )

        /** Searches outlive the screen or the agent call that started them, so a late answer still fills the cache. */
        private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val osmWaitUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
        @Volatile private var placesOff = false

        private val osmProblems = java.util.concurrent.ConcurrentHashMap<String, String>()

        /** Why the OpenStreetMap servers last failed, for agents and the logs; null once one answers. */
        val lastOsmProblem: String?
            get() = osmProblems.entries.joinToString("; ") { "${it.key}: ${it.value}" }.ifEmpty { null }
        private val cache = LandmarkCache()
        private val memory = LandmarkMemory()

        /** A city's road landmarks built into the app (app/src/main/assets/landmarks, made by scripts/build-landmarks.py). */
        private class City(val south: Double, val west: Double, val north: Double, val east: Double, val landmarks: List<Landmark>) {
            fun covers(p: Point) = p.lat in south..north && p.lng in west..east
        }

        @Volatile private var cities: List<City>? = null

        /** Read once, on first use (about a second for a big city), then kept in memory. */
        @Synchronized
        private fun bundledCities(context: Context): List<City> {
            cities?.let { return it }
            val files = runCatching { context.assets.list("landmarks")?.toList() }.getOrNull().orEmpty().filter { it.endsWith(".json") }
            val read = files.mapNotNull { file ->
                runCatching {
                    val text = context.assets.open("landmarks/$file").bufferedReader().use { it.readText() }
                    val box = JSONObject(text).getJSONArray("bbox")
                    City(box.getDouble(0), box.getDouble(1), box.getDouble(2), box.getDouble(3), Landmarks.parseOverpass(text))
                }.onFailure { Log.w(TAG, "Couldn't read landmarks/$file", it) }.getOrNull()
            }
            cities = read
            return read
        }

        /** Landmarks the user marked and named as a metro pillar that matches [code]: theirs to trust first. */
        fun markedPillars(context: Context, code: Pillars.Code): List<Place> = memory.marked(context).mapNotNull { l ->
            val named = Pillars.fromName(l.name) ?: Pillars.parseQuery(l.name) ?: return@mapNotNull null
            if (named.number != code.number || (code.line != null && named.line != null && named.line != code.line)) return@mapNotNull null
            Place(l.name, "Your landmark", l.point)
        }

        /** Used today out of the daily cap, for the settings screen. */
        fun googleUsedToday(context: Context): Int {
            val prefs = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
            return DailyQuota.parse(prefs.getString(KEY_QUOTA, null)).usedOn(java.time.LocalDate.now().toString())
        }
    }
}

/** Search results per grid cell and source, in one small file, for 30 days. */
private class LandmarkCache {
    private var loaded: JSONObject? = null

    @Synchronized
    fun get(context: Context, cell: String, source: String): List<Landmark>? {
        val entry = data(context).optJSONObject(cell)?.optJSONObject(source) ?: return null
        if (System.currentTimeMillis() - entry.optLong("t") > TTL_MS) return null
        return Landmarks.fromJson(entry.optJSONArray("l"))
    }

    @Synchronized
    fun put(context: Context, cell: String, source: String, list: List<Landmark>) {
        val all = data(context)
        val cellObj = all.optJSONObject(cell) ?: JSONObject().also { all.put(cell, it) }
        cellObj.put(source, JSONObject().put("t", System.currentTimeMillis()).put("l", Landmarks.toJson(list)))
        // Keep the newest cells only.
        if (all.length() > MAX_CELLS) {
            val keys = all.keys().asSequence().toList()
            val byAge = keys.sortedBy { k ->
                val c = all.optJSONObject(k)
                maxOf(c?.optJSONObject("osm")?.optLong("t") ?: 0L, c?.optJSONObject("google")?.optLong("t") ?: 0L)
            }
            byAge.take(all.length() - MAX_CELLS).forEach { all.remove(it) }
        }
        runCatching { file(context).writeText(all.toString()) }.onFailure { Log.w("PinpointLandmarks", "Couldn't save the cache", it) }
    }

    private fun data(context: Context): JSONObject {
        loaded?.let { return it }
        val read = runCatching { JSONObject(file(context).readText()) }.getOrNull() ?: JSONObject()
        loaded = read
        return read
    }

    private fun file(context: Context) = File(context.filesDir, "landmark-cache.json")

    private companion object {
        const val TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_CELLS = 300
    }
}

/**
 * The user's own landmarks: ones they told a driver before (which rank first nearby), and text they typed
 * for one destination, such as "Behind Ratnadeep supermarket". Kept on the phone only.
 */
private class LandmarkMemory {
    private fun prefs(context: Context) = context.getSharedPreferences("landmarks", Context.MODE_PRIVATE)

    @Synchronized
    fun pickedNear(context: Context, dest: Point): List<Landmark> =
        Landmarks.fromJson(runCatching { JSONArray(prefs(context).getString(KEY_PICKS, "[]")) }.getOrNull())
            .filter { distanceMeters(it.point, dest) <= Landmarks.MAX_DISTANCE_M }

    @Synchronized
    fun addPick(context: Context, landmark: Landmark) {
        val all = Landmarks.fromJson(runCatching { JSONArray(prefs(context).getString(KEY_PICKS, "[]")) }.getOrNull())
        val others = all.filterNot { Landmarks.similar(it.name, landmark.name) && distanceMeters(it.point, landmark.point) < 250 }
        val kept = (listOf(landmark) + others).take(MAX_PICKS)
        prefs(context).edit().putString(KEY_PICKS, Landmarks.toJson(kept).toString()).apply()
    }

    @Synchronized
    fun markedNear(context: Context, dest: Point): List<Landmark> = marked(context)
        .filter { distanceMeters(it.point, dest) <= Landmarks.MAX_DISTANCE_M }

    @Synchronized
    fun addMarked(context: Context, landmark: Landmark) {
        val others = marked(context).filterNot { distanceMeters(it.point, landmark.point) < 30 }
        storeMarked(context, (listOf(landmark) + others).take(MAX_MARKED))
    }

    @Synchronized
    fun removeMarked(context: Context, landmark: Landmark) {
        storeMarked(context, marked(context).filterNot { it.name == landmark.name && distanceMeters(it.point, landmark.point) < 30 })
    }

    @Synchronized
    fun marked(context: Context): List<Landmark> =
        Landmarks.fromJson(runCatching { JSONArray(prefs(context).getString(KEY_MARKED, "[]")) }.getOrNull())
            .map { it.copy(source = LandmarkSource.MARKED) }

    private fun storeMarked(context: Context, list: List<Landmark>) {
        prefs(context).edit().putString(KEY_MARKED, Landmarks.toJson(list).toString()).apply()
    }

    @Synchronized
    fun ownFor(context: Context, dest: Point): OwnLandmark? = owns(context)
        .filter { distanceMeters(it.dest, dest) <= OWN_RADIUS_M }
        .minByOrNull { distanceMeters(it.dest, dest) }

    @Synchronized
    fun setOwn(context: Context, dest: Point, text: String) {
        val others = owns(context).filterNot { distanceMeters(it.dest, dest) <= OWN_RADIUS_M }
        storeOwns(context, (listOf(OwnLandmark(text.trim().take(120), dest)) + others).take(MAX_OWN))
    }

    @Synchronized
    fun removeOwn(context: Context, dest: Point) {
        storeOwns(context, owns(context).filterNot { distanceMeters(it.dest, dest) <= OWN_RADIUS_M })
    }

    private fun owns(context: Context): List<OwnLandmark> = runCatching {
        val a = JSONArray(prefs(context).getString(KEY_OWN, "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            OwnLandmark(text, Point(o.getDouble("lat"), o.getDouble("lng")))
        }
    }.getOrDefault(emptyList())

    private fun storeOwns(context: Context, list: List<OwnLandmark>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("text", it.text).put("lat", it.dest.lat).put("lng", it.dest.lng)) }
        prefs(context).edit().putString(KEY_OWN, a.toString()).apply()
    }

    private companion object {
        const val KEY_PICKS = "picks"
        const val KEY_OWN = "own"
        const val KEY_MARKED = "marked"
        const val MAX_MARKED = 200
        const val MAX_PICKS = 100
        const val MAX_OWN = 100

        /** A typed landmark belongs to destinations this close to where it was typed. */
        const val OWN_RADIUS_M = 100.0
    }
}
