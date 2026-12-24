package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.distanceMeters
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * "Tell the driver": the best-known spot near a destination (a flyover, metro station, mall, theatre,
 * temple, a named junction) and a ready line to say or show an auto or cab driver, such as
 * "Balanagar Flyover, then 200 m left, Maithri Theatre".
 *
 * Everything here is plain Kotlin and org.json so it can be unit tested. The network and the cache are
 * in [LandmarkFinder].
 */

/** What a landmark is. [key] is what agents see. */
enum class LandmarkKind(val key: String) {
    FLYOVER("flyover"),
    BRIDGE("bridge"),
    UNDERPASS("underpass"),
    METRO("metro_station"),
    RAIL("railway_station"),
    BUS_STATION("bus_station"),
    BUS_STOP("bus_stop"),
    PILLAR("metro_pillar"),
    JUNCTION("junction"),
    MALL("mall"),
    THEATRE("theatre"),
    TEMPLE("temple"),
    MOSQUE("mosque"),
    CHURCH("church"),
    HOSPITAL("hospital"),
    POLICE("police_station"),
    PETROL("petrol_pump"),
    COLLEGE("college"),
    PARK("park"),
    STADIUM("stadium"),
    ATTRACTION("attraction"),
    OTHER("place"),
    ;

    companion object {
        fun of(key: String?): LandmarkKind = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/** Where a landmark came from. */
enum class LandmarkSource(val key: String) {
    GOOGLE("google"),
    OSM("openstreetmap"),
    BOTH("google+openstreetmap"),

    /** One the user picked before for a place near here. */
    YOURS("yours"),

    /** One of the user's saved places in Pinpoint. */
    SAVED("saved"),

    /** One the user marked on the map as a landmark. */
    MARKED("marked"),
    ;

    companion object {
        fun of(key: String?): LandmarkSource = entries.firstOrNull { it.key == key } ?: OSM
    }
}

/**
 * A landmark as found, before it's measured against a destination. [shape] is a road's line (for a
 * flyover or bridge), so the distance is to its nearest part, not its middle; empty for a single spot.
 */
data class Landmark(
    val name: String,
    val kind: LandmarkKind,
    val point: Point,
    val source: LandmarkSource,
    /** Google review count, the main sign of how well known a place is. */
    val reviews: Int? = null,
    /** Whether OpenStreetMap links it to Wikipedia or Wikidata. */
    val wiki: Boolean = false,
    val nameTe: String? = null,
    val nameHi: String? = null,
    val shape: List<Point> = emptyList(),
)

/** How to get from the landmark to the destination. */
enum class Way { AT, NEXT_TO, LEFT, RIGHT, AHEAD, BEFORE, NORTH, NORTH_EAST, EAST, SOUTH_EAST, SOUTH, SOUTH_WEST, WEST, NORTH_WEST }

/** The steps from a landmark to the destination: [way] and a rounded distance in metres. */
data class Directions(val way: Way, val meters: Int) {
    /** Whether left/right was worked out from the rider's position (so it can be wrong). */
    val turn: Boolean get() = way == Way.LEFT || way == Way.RIGHT || way == Way.AHEAD || way == Way.BEFORE
}

/** A landmark measured against one destination. */
data class RankedLandmark(
    val landmark: Landmark,
    /** The landmark's spot nearest the destination. */
    val near: Point,
    val distanceM: Double,
    val directions: Directions,
    val score: Double,
    /** Whether the user picked it before for somewhere near here. */
    val picked: Boolean = false,
)

/** What the user typed for one destination, such as "Behind Ratnadeep supermarket". Always comes first. */
data class OwnLandmark(val text: String, val dest: Point)

/** Why an answer may be missing landmarks. */
enum class LandmarkGap {
    /** The Maps key isn't allowed to use Places, or the build has no key. */
    GOOGLE_OFF,

    /** Today's Google landmark searches are used up. */
    GOOGLE_CAP,

    /** Google didn't answer in time or failed. */
    GOOGLE_FAILED,

    /** OpenStreetMap (flyovers, bridges, junctions) didn't answer in time or failed. */
    OSM_FAILED,
}

enum class DriverLang(val key: String) {
    EN("en"),
    TE("te"),
    HI("hi"),
    ;

    companion object {
        fun of(key: String?): DriverLang = entries.firstOrNull { it.key == key } ?: EN
    }
}

object Landmarks {
    /** Landmarks further than this from the destination aren't offered. */
    const val MAX_DISTANCE_M = 450.0

    /** Searches cover a grid cell this many degrees wide (about 220 m), so nearby destinations share one search. */
    const val CELL_DEG = 0.002

    /** Around a cell's centre: covers [MAX_DISTANCE_M] from anywhere in the cell. */
    const val SEARCH_RADIUS_M = 650

    /** How many options to show. */
    const val MAX_OPTIONS = 4

    // --- Grid cells for the cache ------------------------------------------------------------

    fun cellKey(p: Point): String {
        val i = floor(p.lat / CELL_DEG).toLong()
        val j = floor(p.lng / CELL_DEG).toLong()
        return "$i:$j"
    }

    fun cellCenter(p: Point): Point {
        val i = floor(p.lat / CELL_DEG)
        val j = floor(p.lng / CELL_DEG)
        return Point((i + 0.5) * CELL_DEG, (j + 0.5) * CELL_DEG)
    }

    // --- Google Places (New) Nearby Search ---------------------------------------------------

    /** Kinds of place drivers tend to know, as Places API (New) types. */
    val GOOGLE_TYPES = listOf(
        "shopping_mall", "movie_theater", "hindu_temple", "mosque", "church", "subway_station", "train_station",
        "bus_station", "hospital", "university", "stadium", "tourist_attraction", "park", "police", "gas_station",
    )

    /** Review counts bill as Nearby Search Enterprise (1,000 free a month), so requests are capped and cached. */
    const val GOOGLE_FIELDS = "places.displayName,places.location,places.userRatingCount,places.primaryType,places.types"

    fun googleBody(center: Point, radiusM: Int = SEARCH_RADIUS_M): String = JSONObject()
        .put("includedTypes", JSONArray(GOOGLE_TYPES))
        .put("maxResultCount", 20)
        .put("rankPreference", "POPULARITY")
        .put("languageCode", "en")
        .put(
            "locationRestriction",
            JSONObject().put(
                "circle",
                JSONObject()
                    .put("center", JSONObject().put("latitude", center.lat).put("longitude", center.lng))
                    .put("radius", radiusM.toDouble()),
            ),
        )
        .toString()

    fun parseGoogle(json: String): List<Landmark> {
        val places = JSONObject(json).optJSONArray("places") ?: return emptyList()
        return (0 until places.length()).mapNotNull { i ->
            val o = places.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optJSONObject("displayName")?.optString("text")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val loc = o.optJSONObject("location") ?: return@mapNotNull null
            if (!loc.has("latitude") || !loc.has("longitude")) return@mapNotNull null
            val types = buildList {
                o.optString("primaryType").takeIf { it.isNotBlank() }?.let { add(it) }
                o.optJSONArray("types")?.let { a -> for (k in 0 until a.length()) add(a.optString(k)) }
            }
            Landmark(
                name = cleanName(name),
                kind = googleKind(types),
                point = Point(loc.getDouble("latitude"), loc.getDouble("longitude")),
                source = LandmarkSource.GOOGLE,
                reviews = if (o.has("userRatingCount")) o.optInt("userRatingCount") else 0,
            )
        }
    }

    /**
     * Google names often carry an advert after a bar: "RNC Hospitals | Best Hospital in Balanagar Hyderabad".
     * Keeps the part before it.
     */
    fun cleanName(name: String): String {
        var cut = name.split(Regex("""\s*(\|\||\||::)\s*""")).firstOrNull()?.trim().orEmpty().ifEmpty { name.trim() }
        // "Westin Hospitals (SRM) - Best MultiSpeciality Hospital in Madhapur, Hyderabad": a dash followed by a
        // long tail or a comma is a description. A short tail is part of the name ("Mythri Theatres – Vimal 70MM").
        val dash = Regex("""\s+[-–—]\s+""").find(cut)
        if (dash != null && dash.range.first > 0) {
            val tail = cut.substring(dash.range.last + 1)
            if (',' in tail || tail.trim().split(Regex("\\s+")).size >= 3) cut = cut.substring(0, dash.range.first).trim()
        }
        return cut
    }

    private fun googleKind(types: List<String>): LandmarkKind {
        for (t in types) {
            when (t) {
                "subway_station", "light_rail_station" -> return LandmarkKind.METRO
                "train_station" -> return LandmarkKind.RAIL
                "bus_station" -> return LandmarkKind.BUS_STATION
                "shopping_mall" -> return LandmarkKind.MALL
                "movie_theater" -> return LandmarkKind.THEATRE
                "hindu_temple" -> return LandmarkKind.TEMPLE
                "mosque" -> return LandmarkKind.MOSQUE
                "church" -> return LandmarkKind.CHURCH
                "hospital" -> return LandmarkKind.HOSPITAL
                "police" -> return LandmarkKind.POLICE
                "gas_station" -> return LandmarkKind.PETROL
                "university" -> return LandmarkKind.COLLEGE
                "stadium" -> return LandmarkKind.STADIUM
                "park" -> return LandmarkKind.PARK
                "tourist_attraction" -> return LandmarkKind.ATTRACTION
            }
        }
        return LandmarkKind.OTHER
    }

    // --- OpenStreetMap through the Overpass API ----------------------------------------------

    /** Words that make a road's name a landmark: "Balanagar Flyover", "Rail Over Bridge", "Panjagutta Underpass". */
    private val ROAD_WORDS = Regex("""flyover|fly over|fly-over|bridge|\bROB\b|\bRUB\b|underpass|skyway|elevated""", RegexOption.IGNORE_CASE)

    /**
     * Flyovers, bridges, stations, bus stops, named junctions and anything linked to Wikidata, around
     * [center]. Places that Google covers better (malls, theatres, temples) only come from OpenStreetMap
     * when they have a Wikidata link, which keeps the answer small.
     */
    fun overpassQuery(center: Point, radiusM: Int = SEARCH_RADIUS_M): String {
        val a = "around:$radiusM,${fmt(center.lat)},${fmt(center.lng)}"
        return """
            [out:json][timeout:25];
            (
              way($a)["highway"]["name"~"flyover|fly over|bridge|ROB|RUB|underpass|skyway",i];
              way($a)["highway"]["bridge:name"];
              node($a)["railway"="station"]["name"];
              way($a)["railway"="station"]["name"];
              node($a)["public_transport"="station"]["name"];
              way($a)["public_transport"="station"]["name"];
              node($a)["amenity"="bus_station"]["name"];
              way($a)["amenity"="bus_station"]["name"];
              node($a)["highway"="bus_stop"]["name"];
              node($a)["amenity"="police"]["name"];
              way($a)["amenity"="police"]["name"];
              node($a)["junction"]["name"];
              node($a)["highway"="traffic_signals"]["name"];
              node($a)["name"]["wikidata"][!"highway"][!"place"];
              way($a)["name"]["wikidata"][!"highway"][!"place"][!"boundary"][!"landuse"];
            );
            out body geom 120;
        """.trimIndent()
    }

    fun parseOverpass(json: String): List<Landmark> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val out = mutableListOf<Landmark>()
        for (i in 0 until elements.length()) {
            val e = elements.optJSONObject(i) ?: continue
            val tags = e.optJSONObject("tags") ?: continue
            val shape = mutableListOf<Point>()
            e.optJSONArray("geometry")?.let { g ->
                for (k in 0 until g.length()) {
                    val p = g.optJSONObject(k) ?: continue
                    if (p.has("lat") && p.has("lon")) shape.add(Point(p.getDouble("lat"), p.getDouble("lon")))
                }
            }
            val point = when {
                e.has("lat") && e.has("lon") -> Point(e.getDouble("lat"), e.getDouble("lon"))
                e.optJSONObject("center") != null -> e.getJSONObject("center").let { Point(it.getDouble("lat"), it.getDouble("lon")) }
                shape.isNotEmpty() -> Point(shape.sumOf { it.lat } / shape.size, shape.sumOf { it.lng } / shape.size)
                else -> continue
            }
            val l = osmLandmark(tags, point, if (e.optString("type") == "way") shape.take(200) else emptyList()) ?: continue
            out.add(l)
        }
        // A flyover is often several road pieces with one name: keep them as one, with all the pieces' points.
        return out.groupBy { it.kind to normalize(it.name) }.flatMap { (_, same) ->
            if (same.size == 1 || same.first().shape.isEmpty()) same
            else {
                // Pieces far apart (two bridges both called "Railway Bridge") stay separate.
                val groups = mutableListOf<MutableList<Landmark>>()
                for (l in same) {
                    val g = groups.firstOrNull { grp -> grp.any { distanceMeters(it.point, l.point) < 1500 } }
                    if (g != null) g.add(l) else groups.add(mutableListOf(l))
                }
                groups.map { g ->
                    val first = g.first()
                    val pts = g.flatMap { it.shape }.take(400)
                    first.copy(
                        shape = pts,
                        point = Point(pts.sumOf { it.lat } / pts.size, pts.sumOf { it.lng } / pts.size),
                        wiki = g.any { it.wiki },
                        nameTe = g.firstNotNullOfOrNull { it.nameTe },
                        nameHi = g.firstNotNullOfOrNull { it.nameHi },
                    )
                }
            }
        }
    }

    private fun osmLandmark(tags: JSONObject, point: Point, shape: List<Point>): Landmark? {
        fun tag(k: String) = tags.optString(k).trim().takeIf { it.isNotEmpty() }
        val wiki = tag("wikidata") != null || tag("wikipedia") != null
        val highway = tag("highway")
        var name: String? = tag("name:en") ?: tag("name")
        var te = tag("name:te")
        var hi = tag("name:hi")
        val kind: LandmarkKind = when {
            highway != null && highway != "bus_stop" && highway != "traffic_signals" -> {
                val bridgeName = tag("bridge:name:en") ?: tag("bridge:name")
                if (bridgeName != null) {
                    name = bridgeName
                    te = tag("bridge:name:te") ?: te
                    hi = tag("bridge:name:hi") ?: hi
                }
                val n = name ?: return null
                if (bridgeName == null && !ROAD_WORDS.containsMatchIn(n)) return null
                when {
                    Regex("underpass|\\bRUB\\b", RegexOption.IGNORE_CASE).containsMatchIn(n) -> LandmarkKind.UNDERPASS
                    Regex("fly ?-?over|skyway|elevated", RegexOption.IGNORE_CASE).containsMatchIn(n) -> LandmarkKind.FLYOVER
                    else -> LandmarkKind.BRIDGE
                }
            }
            tag("railway") == "station" || tag("public_transport") == "station" -> {
                val text = listOfNotNull(name, tag("network"), tag("operator"), tag("station"), tag("subway")).joinToString(" ")
                when {
                    tag("station") == "subway" || tag("subway") == "yes" || Regex("metro", RegexOption.IGNORE_CASE).containsMatchIn(text) -> LandmarkKind.METRO
                    tag("bus") == "yes" || tag("amenity") == "bus_station" -> LandmarkKind.BUS_STATION
                    tag("railway") == "station" || tag("train") == "yes" -> LandmarkKind.RAIL
                    else -> LandmarkKind.BUS_STATION
                }
            }
            tag("amenity") == "bus_station" -> LandmarkKind.BUS_STATION
            highway == "bus_stop" -> LandmarkKind.BUS_STOP
            tag("amenity") == "police" -> LandmarkKind.POLICE
            tag("junction") != null || highway == "traffic_signals" -> LandmarkKind.JUNCTION
            !wiki -> return null
            tag("amenity") == "cinema" -> LandmarkKind.THEATRE
            tag("shop") == "mall" -> LandmarkKind.MALL
            tag("amenity") == "place_of_worship" -> when (tag("religion")) {
                "hindu" -> LandmarkKind.TEMPLE
                "muslim" -> LandmarkKind.MOSQUE
                "christian" -> LandmarkKind.CHURCH
                else -> LandmarkKind.TEMPLE
            }
            tag("amenity") == "hospital" -> LandmarkKind.HOSPITAL
            tag("amenity") == "university" || tag("amenity") == "college" -> LandmarkKind.COLLEGE
            tag("leisure") == "stadium" -> LandmarkKind.STADIUM
            tag("leisure") == "park" -> LandmarkKind.PARK
            tag("tourism") != null || tag("historic") != null -> LandmarkKind.ATTRACTION
            else -> LandmarkKind.OTHER
        }
        val n = name ?: return null
        // Junction names like "Balanagar X Roads" are fine; a bare number isn't.
        if (n.all { it.isDigit() || it.isWhitespace() }) return null
        return Landmark(n, kind, point, LandmarkSource.OSM, wiki = wiki, nameTe = te, nameHi = hi, shape = shape)
    }

    // --- Ranking -----------------------------------------------------------------------------

    /**
     * How well known a landmark is, before distance. Google places go by their review count (a place with
     * 20,000 reviews is one drivers know); flyovers, stations and junctions, which Google doesn't rate, get a
     * fixed score that puts a flyover level with a place of about 15,000 reviews.
     */
    fun fame(l: Landmark): Double {
        val typeBonus = when (l.kind) {
            LandmarkKind.METRO, LandmarkKind.RAIL -> 1.0
            LandmarkKind.MALL -> 0.6
            LandmarkKind.STADIUM, LandmarkKind.BUS_STATION, LandmarkKind.POLICE -> 0.5
            LandmarkKind.THEATRE -> 0.4
            LandmarkKind.TEMPLE, LandmarkKind.MOSQUE, LandmarkKind.CHURCH, LandmarkKind.HOSPITAL, LandmarkKind.ATTRACTION -> 0.3
            LandmarkKind.COLLEGE, LandmarkKind.PETROL -> 0.2
            else -> 0.0
        }
        val base = when {
            l.reviews != null -> log10(1.0 + l.reviews) + typeBonus
            else -> when (l.kind) {
                LandmarkKind.FLYOVER -> 4.2
                LandmarkKind.METRO -> 4.0
                LandmarkKind.RAIL -> 4.0
                LandmarkKind.BRIDGE -> 3.6
                LandmarkKind.BUS_STATION -> 3.4
                LandmarkKind.JUNCTION -> 3.3
                LandmarkKind.UNDERPASS -> 3.2
                LandmarkKind.BUS_STOP -> 2.2
                LandmarkKind.PILLAR -> 4.0
                else -> 3.0 + typeBonus
            }
        }
        // "Madhapur Flyover Link": a road leading to the flyover, which drivers know less well than the flyover.
        val sideRoad = l.shape.isNotEmpty() && SIDE_ROAD.containsMatchIn(l.name)
        return base + (if (l.wiki) 0.8 else 0.0) + (if (l.source == LandmarkSource.BOTH) 0.3 else 0.0) - (if (sideRoad) 1.0 else 0.0)
    }

    private val SIDE_ROAD = Regex("""\b(link|road|service|approach|ramp|slip)\b""", RegexOption.IGNORE_CASE)

    /**
     * Each 150 m away costs as much as ten times fewer reviews, so a landmark next door beats a far one unless
     * the far one is much better known (a 16,000-review theatre 450 m away loses to a college 50 m away).
     */
    const val METERS_PER_POINT = 150.0

    /** A landmark the user picked before for somewhere near here. */
    const val PICKED_BONUS = 3.0

    /** One of the user's saved places: they know it, and it's often a spot they already tell drivers. */
    const val SAVED_BONUS = 3.0

    /** One the user marked on the map as a landmark: it comes first. */
    const val MARKED_BONUS = 5.0

    /** A metro pillar this close pins the spot down better than any landmark, so it gets [PILLAR_BONUS]. */
    const val PILLAR_CLOSE_M = 75.0
    const val PILLAR_BONUS = 2.5

    /** The nearest pillar this close is always offered, even when better known places fill the options. */
    const val PILLAR_SHOW_M = 200.0

    /**
     * The best landmarks for [dest], best first. [destName] keeps the destination itself out ("Maithri
     * Theatre" isn't a landmark for Maithri Theatre). [from] is where the rider is coming from, for left and
     * right. [picked] are landmarks the user chose before; [own] are their saved places and the landmarks they
     * marked on the map (sources [LandmarkSource.SAVED] and [LandmarkSource.MARKED]).
     */
    fun rank(
        found: List<Landmark>,
        dest: Point,
        destName: String?,
        from: Point?,
        picked: List<Landmark> = emptyList(),
        own: List<Landmark> = emptyList(),
        max: Int = MAX_OPTIONS,
    ): List<RankedLandmark> {
        val merged = merge(found)
        val withPicked = merged.toMutableList()
        for (p in picked) {
            if (withPicked.none { sameLandmark(it, p) }) withPicked.add(p.copy(source = LandmarkSource.YOURS))
        }
        withPicked.addAll(own)
        // Of the metro pillars only the nearest is worth offering, and none when the destination is one itself.
        val toPillar = destName != null && Pillars.fromName(destName) != null
        val nearestPillar = withPicked.filter { it.kind == LandmarkKind.PILLAR }.minByOrNull { distanceMeters(it.point, dest) }
        withPicked.removeAll { it.kind == LandmarkKind.PILLAR && (toPillar || it !== nearestPillar) }
        val ranked = withPicked.mapNotNull { l ->
            val near = nearestPoint(l, dest)
            val d = distanceMeters(near, dest)
            if (d > MAX_DISTANCE_M) return@mapNotNull null
            val mine = l.source == LandmarkSource.SAVED || l.source == LandmarkSource.MARKED
            // Your own place on top of the destination is the destination.
            if (mine && d < 40) return@mapNotNull null
            if (!mine && isDestination(l, d, destName)) return@mapNotNull null
            val wasPicked = !mine && picked.any { sameLandmark(it, l) }
            val bonus = when {
                l.source == LandmarkSource.MARKED -> MARKED_BONUS
                l.source == LandmarkSource.SAVED -> SAVED_BONUS
                wasPicked -> PICKED_BONUS
                else -> 0.0
            } + if (l.kind == LandmarkKind.PILLAR && d <= PILLAR_CLOSE_M) PILLAR_BONUS else 0.0
            val score = fame(l) - d / METERS_PER_POINT + bonus
            RankedLandmark(l, near, d, directions(from, near, dest), score, wasPicked)
        }
            .sortedByDescending { it.score }
            .distinctBy { normalize(it.landmark.name) }
        val top = ranked.take(max)
        val pillar = ranked.firstOrNull { it.landmark.kind == LandmarkKind.PILLAR && it.distanceM <= PILLAR_SHOW_M }
        return if (pillar == null || pillar in top) top else top + pillar
    }

    private fun isDestination(l: Landmark, d: Double, destName: String?): Boolean {
        // Right beside a pillar is exactly what a driver wants to hear; "is the destination" doesn't apply.
        if (l.kind == LandmarkKind.PILLAR) return false
        if (destName != null && similar(l.name, destName) && d < 200) return true
        // "Sri Maithri Theatre" for "Maithri Theatre": one name inside the other, close by. Not for roads, so a
        // pin called "Balanagar" still gets Balanagar Flyover.
        if (destName != null && l.shape.isEmpty() && d < 120 && nameInside(l.name, destName)) return true
        // A Google place right on top of the destination is most likely the destination under another name.
        return d < 15 && l.shape.isEmpty() && l.source == LandmarkSource.GOOGLE
    }

    /** One entry per real landmark: Google and OpenStreetMap often both have the same station or mall. */
    fun merge(found: List<Landmark>): List<Landmark> {
        val out = mutableListOf<Landmark>()
        for (l in found.sortedBy { if (it.source == LandmarkSource.GOOGLE) 0 else 1 }) {
            val i = out.indexOfFirst { sameLandmark(it, l) }
            if (i < 0) {
                out.add(l)
                continue
            }
            val a = out[i]
            if (a.source == l.source || a.source == LandmarkSource.BOTH) {
                if ((l.reviews ?: 0) > (a.reviews ?: 0)) out[i] = l
                continue
            }
            val google = if (a.source == LandmarkSource.GOOGLE) a else l
            val osm = if (a.source == LandmarkSource.GOOGLE) l else a
            out[i] = google.copy(
                source = LandmarkSource.BOTH,
                wiki = osm.wiki,
                nameTe = osm.nameTe,
                nameHi = osm.nameHi,
                shape = osm.shape,
                // A flyover or station keeps its own kind from the road data.
                kind = if (google.kind == LandmarkKind.OTHER) osm.kind else google.kind,
            )
        }
        return out
    }

    /** Same name, close by, and not two different things (Balanagar metro station and Balanagar bus stop). */
    private fun sameLandmark(a: Landmark, b: Landmark): Boolean =
        (a.kind == b.kind || a.kind == LandmarkKind.OTHER || b.kind == LandmarkKind.OTHER) &&
            similar(a.name, b.name) && distanceMeters(a.point, b.point) < 250

    fun normalize(name: String): String =
        name.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private val FILLER = setOf("the", "station", "metro", "stop", "bus", "temple", "mall", "theatre", "theater", "cinema", "hyderabad")

    /**
     * Same name, give or take words like "station" or "theatre" and punctuation: "Balanagar Metro Station"
     * and "Balanagar" match, but "Balanagar" and "Balanagar Flyover" don't.
     */
    fun similar(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val ta = na.split(' ').filter { it !in FILLER }.toSet()
        val tb = nb.split(' ').filter { it !in FILLER }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val shared = ta.intersect(tb).size.toDouble()
        return shared / (ta.union(tb).size) >= 0.6
    }

    private fun tokens(name: String) = normalize(name).split(' ').filter { it.isNotEmpty() && it !in FILLER }.toSet()

    /** Whether all of one name's main words are in the other. */
    private fun nameInside(a: String, b: String): Boolean {
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return false
        return tb.containsAll(ta) || ta.containsAll(tb)
    }

    /** The landmark's spot nearest [dest]: on a flyover's line, its nearest part. */
    fun nearestPoint(l: Landmark, dest: Point): Point {
        if (l.shape.size < 2) return l.shape.firstOrNull() ?: l.point
        var best = l.shape.first()
        var bestD = Double.MAX_VALUE
        for (k in 0 until l.shape.size - 1) {
            val p = nearestOnSegment(l.shape[k], l.shape[k + 1], dest)
            val d = distanceMeters(p, dest)
            if (d < bestD) {
                bestD = d
                best = p
            }
        }
        return best
    }

    private fun nearestOnSegment(a: Point, b: Point, p: Point): Point {
        // Flat enough over a few hundred metres: work in metres east and north of a.
        val k = cos(Math.toRadians(a.lat))
        val bx = (b.lng - a.lng) * k
        val by = b.lat - a.lat
        val px = (p.lng - a.lng) * k
        val py = p.lat - a.lat
        val len = bx * bx + by * by
        if (len == 0.0) return a
        val t = ((px * bx + py * by) / len).coerceIn(0.0, 1.0)
        return Point(a.lat + by * t, a.lng + bx * t / k)
    }

    // --- Directions --------------------------------------------------------------------------

    /** Compass bearing from [a] to [b], 0 to 360, 0 is north. */
    fun bearing(a: Point, b: Point): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /**
     * From the landmark's spot [near] to [dest]. Left, right, straight on or "before" assume the rider
     * reaches the landmark heading from [from]; with no [from], or when the rider is already at the landmark,
     * it gives a compass direction.
     */
    fun directions(from: Point?, near: Point, dest: Point): Directions {
        val d = distanceMeters(near, dest)
        val m = roundMeters(d)
        if (d <= 40) return Directions(Way.AT, m)
        if (d <= 90) return Directions(Way.NEXT_TO, m)
        val out = bearing(near, dest)
        if (from != null && distanceMeters(from, near) > 300) {
            val travel = bearing(from, near)
            val diff = ((out - travel + 540) % 360) - 180
            return Directions(
                when {
                    kotlin.math.abs(diff) <= 35 -> Way.AHEAD
                    kotlin.math.abs(diff) >= 145 -> Way.BEFORE
                    diff > 0 -> Way.RIGHT
                    else -> Way.LEFT
                },
                m,
            )
        }
        val compass = listOf(Way.NORTH, Way.NORTH_EAST, Way.EAST, Way.SOUTH_EAST, Way.SOUTH, Way.SOUTH_WEST, Way.WEST, Way.NORTH_WEST)
        return Directions(compass[(((out + 22.5) % 360) / 45).toInt()], m)
    }

    /** 10 m steps under 100 m, 50 m steps after. */
    fun roundMeters(d: Double): Int =
        if (d < 100) ((d / 10).roundToInt() * 10).coerceAtLeast(10) else (d / 50).roundToInt() * 50

    private fun fmt(v: Double) = String.format(Locale.ROOT, "%.6f", v)

    // --- Cache encoding ----------------------------------------------------------------------

    fun toJson(list: List<Landmark>): JSONArray = JSONArray().apply {
        list.forEach { l ->
            val o = JSONObject()
                .put("n", l.name)
                .put("k", l.kind.key)
                .put("lat", l.point.lat)
                .put("lng", l.point.lng)
                .put("s", l.source.key)
                .put("w", l.wiki)
            l.reviews?.let { o.put("r", it) }
            l.nameTe?.let { o.put("te", it) }
            l.nameHi?.let { o.put("hi", it) }
            if (l.shape.isNotEmpty()) {
                o.put("g", JSONArray().apply { l.shape.forEach { put(it.lat); put(it.lng) } })
            }
            put(o)
        }
    }

    fun fromJson(a: JSONArray?): List<Landmark> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            // Older versions cached Google names with their adverts.
            val name = o.optString("n").takeIf { it.isNotBlank() }?.let { cleanName(it) } ?: return@mapNotNull null
            if (!o.has("lat") || !o.has("lng")) return@mapNotNull null
            val g = o.optJSONArray("g")
            val shape = if (g == null) emptyList() else (0 until g.length() / 2).map { Point(g.getDouble(it * 2), g.getDouble(it * 2 + 1)) }
            Landmark(
                name = name,
                kind = LandmarkKind.of(o.optString("k")),
                point = Point(o.getDouble("lat"), o.getDouble("lng")),
                source = LandmarkSource.of(o.optString("s")),
                reviews = if (o.has("r")) o.optInt("r") else null,
                wiki = o.optBoolean("w"),
                nameTe = o.optString("te").takeIf { it.isNotBlank() },
                nameHi = o.optString("hi").takeIf { it.isNotBlank() },
                shape = shape,
            )
        }
    }
}

/**
 * The line to read out or show the driver, in English, Telugu or Hindi. The landmark's own Telugu or Hindi
 * name is used where OpenStreetMap has one; the destination's name stays as given.
 */
object DriverLine {
    fun build(option: RankedLandmark, destName: String?, lang: DriverLang): String {
        val l = option.landmark
        val name = when (lang) {
            DriverLang.EN -> l.name
            DriverLang.TE -> l.nameTe ?: l.name
            DriverLang.HI -> l.nameHi ?: l.name
        }
        val m = option.directions.meters
        val line = when (lang) {
            DriverLang.EN -> english(name, option.directions.way, m)
            DriverLang.TE -> telugu(name, option.directions.way, m)
            DriverLang.HI -> hindi(name, option.directions.way, m)
        }
        return withDest(line, destName)
    }

    fun own(own: OwnLandmark, destName: String?): String = withDest(own.text, destName)

    private fun withDest(line: String, destName: String?): String {
        val d = destName?.trim()?.takeIf { it.isNotEmpty() } ?: return line
        return "$line, $d"
    }

    private fun english(l: String, way: Way, m: Int): String = when (way) {
        Way.AT -> "At $l"
        Way.NEXT_TO -> "Next to $l"
        Way.LEFT -> "$l, then $m m left"
        Way.RIGHT -> "$l, then $m m right"
        Way.AHEAD -> "$l, then $m m straight on"
        Way.BEFORE -> "$m m before $l"
        else -> "$l, then $m m ${compassEn(way)}"
    }

    private fun hindi(l: String, way: Way, m: Int): String = when (way) {
        Way.AT -> "$l पर"
        Way.NEXT_TO -> "$l के पास"
        Way.LEFT -> "$l से $m मीटर बाएँ"
        Way.RIGHT -> "$l से $m मीटर दाएँ"
        Way.AHEAD -> "$l से $m मीटर सीधे"
        Way.BEFORE -> "$l से $m मीटर पहले"
        else -> "$l से $m मीटर ${compassHi(way)} की ओर"
    }

    private fun telugu(l: String, way: Way, m: Int): String = when (way) {
        Way.AT -> "$l దగ్గరే"
        Way.NEXT_TO -> "$l పక్కన"
        Way.LEFT -> "$l నుండి ఎడమ వైపు $m మీటర్లు"
        Way.RIGHT -> "$l నుండి కుడి వైపు $m మీటర్లు"
        Way.AHEAD -> "$l నుండి నేరుగా $m మీటర్లు"
        Way.BEFORE -> "$l కంటే $m మీటర్లు ముందు"
        else -> "$l నుండి ${compassTe(way)} వైపు $m మీటర్లు"
    }

    fun compassEn(way: Way): String = when (way) {
        Way.NORTH -> "north"
        Way.NORTH_EAST -> "north-east"
        Way.EAST -> "east"
        Way.SOUTH_EAST -> "south-east"
        Way.SOUTH -> "south"
        Way.SOUTH_WEST -> "south-west"
        Way.WEST -> "west"
        Way.NORTH_WEST -> "north-west"
        else -> ""
    }

    private fun compassHi(way: Way): String = when (way) {
        Way.NORTH -> "उत्तर"
        Way.NORTH_EAST -> "उत्तर-पूर्व"
        Way.EAST -> "पूर्व"
        Way.SOUTH_EAST -> "दक्षिण-पूर्व"
        Way.SOUTH -> "दक्षिण"
        Way.SOUTH_WEST -> "दक्षिण-पश्चिम"
        Way.WEST -> "पश्चिम"
        Way.NORTH_WEST -> "उत्तर-पश्चिम"
        else -> ""
    }

    private fun compassTe(way: Way): String = when (way) {
        Way.NORTH -> "ఉత్తరం"
        Way.NORTH_EAST -> "ఈశాన్యం"
        Way.EAST -> "తూర్పు"
        Way.SOUTH_EAST -> "ఆగ్నేయం"
        Way.SOUTH -> "దక్షిణం"
        Way.SOUTH_WEST -> "నైరుతి"
        Way.WEST -> "పడమర"
        Way.NORTH_WEST -> "వాయువ్యం"
        else -> ""
    }
}
