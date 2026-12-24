package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Metro pillar numbers, which Hyderabad riders and drivers use as addresses ("near pillar C1440").
 *
 * OpenStreetMap has none for Hyderabad, so they come from Google Places, which lists many pillars as
 * places of their own, but not every one. Pinpoint never works out where a pillar should be from its
 * neighbours: a number Google doesn't have simply isn't found.
 */
object Pillars {
    /** A pillar's number and, when known, its corridor letter (A, B or C). */
    data class Code(val line: Char?, val number: Int) {
        val text: String get() = "${line ?: ""}$number"
        val label: String get() = "Metro pillar $text"
    }

    /** One Text Search answer. */
    data class Hit(val id: String?, val name: String, val address: String?, val point: Point)

    private const val WORD = """(?:pillar|piller|pilar)\s*(?:numbers?|num|no)?\s*[.:#-]?\s*"""
    private const val NUMBER = """(?:([abc])\s*[-.,]?\s*)?(\d{1,4})(?![\p{L}\p{N}])"""

    /** "Pillar C1440", "pillar no.1055", "PILLAR NO 1082", anywhere in a text. */
    private val MENTION = Regex(WORD + NUMBER, RegexOption.IGNORE_CASE)

    /** What someone types: "pillar 1055", "metro pillar no. A 1080 ameerpet". */
    private val QUERY = Regex("""^(?:(?:near|opp\.?|opposite)\s+)?(?:hyderabad\s+)?(?:metro\s+)?(?:rail\s+)?$WORD$NUMBER.*$""", RegexOption.IGNORE_CASE)

    /** A code on its own, such as "C1440" or "a-750". */
    private val BARE = Regex("""^([abc])\s*-?\s*(\d{3,4})$""", RegexOption.IGNORE_CASE)

    /** Words a pillar's own name may carry besides its number. */
    private val NAME_FILLER = Regex("""\b(hyderabad|metro|station|rail|the|l&t)\b""", RegexOption.IGNORE_CASE)

    private fun code(m: MatchResult) = Code(m.groupValues[1].firstOrNull()?.uppercaseChar(), m.groupValues[2].toInt())

    /** The pillar [query] asks for, or null when it's an ordinary search. */
    fun parseQuery(query: String): Code? {
        val q = query.trim()
        BARE.matchEntire(q)?.let { return code(it) }
        // One digit is almost always someone still typing.
        return QUERY.matchEntire(q)?.takeIf { it.groupValues[2].length >= 2 }?.let { code(it) }
    }

    /** The pillar a place is, going by its name: "Metro Pillar Number C1440", not "Cafe, Pillar 12". */
    fun fromName(name: String): Code? {
        val m = MENTION.find(name) ?: return null
        val rest = name.removeRange(m.range).replace(NAME_FILLER, " ")
        return if (rest.any { it.isLetterOrDigit() }) null else code(m)
    }

    /** Every pillar a text such as a shop's address talks about. */
    fun mentionedIn(text: String): List<Code> = MENTION.findAll(text).map { code(it) }.toList()

    /**
     * Search results for [want] from what Google answered: the pillar itself first, then pillars with that
     * number but no letter in their name, then places whose address mentions it (marked as such, since a
     * shop's spot is only near the pillar). Anything else Google threw in is dropped.
     */
    fun results(want: Code, hits: List<Hit>, max: Int = 5): List<Place> {
        val exact = mutableListOf<Place>()
        val unlettered = mutableListOf<Place>()
        val near = mutableListOf<Place>()
        val seen = mutableSetOf<Code>()
        for (hit in hits) {
            val own = fromName(hit.name)
            if (own != null) {
                if (own.number != want.number) continue
                val place = Place(own.label, hit.address, hit.point, hit.id)
                when {
                    want.line == null || own.line == want.line -> if (seen.add(own)) exact.add(place)
                    own.line == null -> if (seen.add(own)) unlettered.add(place)
                }
            } else {
                val said = mentionedIn(hit.name + " , " + hit.address.orEmpty())
                    .firstOrNull { it.number == want.number && (want.line == null || it.line == want.line) }
                    ?: continue
                val address = listOfNotNull("Address mentions pillar ${said.text}", hit.address).joinToString(" · ")
                near.add(Place(hit.name, address, hit.point, hit.id))
            }
        }
        return (exact + unlettered + near).take(max)
    }

    /** The pillars among [hits], as landmarks for Tell the driver. Only places that are pillars count. */
    fun landmarks(hits: List<Hit>): List<Landmark> = hits.mapNotNull { hit ->
        val code = fromName(hit.name) ?: return@mapNotNull null
        Landmark(
            name = code.label,
            kind = LandmarkKind.PILLAR,
            point = hit.point,
            source = LandmarkSource.GOOGLE,
            nameTe = "మెట్రో పిల్లర్ ${code.text}",
            nameHi = "मेट्रो पिलर ${code.text}",
        )
    }.distinctBy { it.name }

    // --- Google Places (New) Text Search -----------------------------------------------------

    /** Bills as Text Search Pro. */
    const val FIELDS = "places.id,places.displayName,places.formattedAddress,places.location"

    /** Looks for one pillar, preferring ones within 50 km of [near]. */
    fun searchBody(query: String, code: Code, near: Point?): String {
        // Words typed after the number ("pillar 1055 ameerpet") narrow the area.
        val area = QUERY.matchEntire(query.trim())?.let { query.trim().substring(it.groups[2]!!.range.last + 1).trim() }.orEmpty()
        val body = JSONObject()
            .put("textQuery", listOf(code.label, area).filter { it.isNotEmpty() }.joinToString(" "))
            .put("pageSize", 20)
            .put("languageCode", "en")
        if (near != null) {
            body.put("locationBias", JSONObject().put("circle", JSONObject().put("center", latLng(near.lat, near.lng)).put("radius", 50_000.0)))
        }
        return body.toString()
    }

    /** Half the side of the box searched around a destination's grid cell, in degrees (about 250 m). */
    private const val BOX_DEG = 0.0023

    /** The corridor letters: A is Miyapur to LB Nagar, B is JBS to MGBS, C is Nagole to Raidurg. */
    val LINES = listOf('A', 'B', 'C')

    /**
     * Looks for the pillars of one [line] around [center]. Google answers "metro pillar" or "metro pillar
     * number" with next to nothing, but the same words with a corridor letter bring the pillars there.
     */
    fun aroundBody(center: Point, line: Char): String = JSONObject()
        .put("textQuery", "Metro Pillar Number $line")
        .put("pageSize", 20)
        .put("languageCode", "en")
        .put(
            "locationRestriction",
            JSONObject().put(
                "rectangle",
                JSONObject()
                    .put("low", latLng(center.lat - BOX_DEG, center.lng - BOX_DEG))
                    .put("high", latLng(center.lat + BOX_DEG, center.lng + BOX_DEG)),
            ),
        )
        .toString()

    private fun latLng(lat: Double, lng: Double) = JSONObject()
        .put("latitude", String.format(Locale.ROOT, "%.6f", lat).toDouble())
        .put("longitude", String.format(Locale.ROOT, "%.6f", lng).toDouble())

    fun parseHits(json: String): List<Hit> {
        val places: JSONArray = JSONObject(json).optJSONArray("places") ?: return emptyList()
        return (0 until places.length()).mapNotNull { i ->
            val o = places.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optJSONObject("displayName")?.optString("text")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val loc = o.optJSONObject("location") ?: return@mapNotNull null
            if (!loc.has("latitude") || !loc.has("longitude")) return@mapNotNull null
            Hit(
                id = o.optString("id").takeIf { it.isNotBlank() },
                name = name,
                address = o.optString("formattedAddress").takeIf { it.isNotBlank() },
                point = Point(loc.getDouble("latitude"), loc.getDouble("longitude")),
            )
        }
    }
}
