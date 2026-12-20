package io.github.amandhakar.pinpoint.live

import org.json.JSONArray
import org.json.JSONObject

/** What kind of place to meet at, as Places API (New) types. */
enum class SpotKind(val key: String, val types: List<String>) {
    CAFE("cafe", listOf("cafe", "coffee_shop")),
    FOOD("food", listOf("restaurant")),
    MALL("mall", listOf("shopping_mall")),
    PARK("park", listOf("park")),
    ;

    companion object {
        fun of(key: String?): SpotKind? = entries.firstOrNull { it.key == key }
    }
}

/** A place the group could meet at. */
data class Spot(
    val name: String,
    val address: String?,
    val point: Point,
    val rating: Double? = null,
    val ratings: Int? = null,
    /** Google's place id, so the pin card can show the spot's photos and details. */
    val placeId: String? = null,
)

/**
 * Finding a meetup spot: where to look, and which places are fair for everyone. Distances are
 * straight lines, worked out on the phone, so ranking costs nothing beyond the one search.
 */
object Meetup {
    /** At most this many spots are shared with the group. */
    const val MAX_SPOTS = 3

    /** Places rated lower than this, or with fewer ratings, are left out when there are enough others. */
    const val MIN_RATING = 3.8
    const val MIN_RATINGS = 20

    /** How many metres of extra travel one more star is worth, at full confidence. */
    private const val RATING_WEIGHT_M = 600.0

    /**
     * How far around the middle to look, in metres: wider for a spread-out group, so the spots
     * aren't all on one corner, but never so wide that "the middle" stops meaning anything.
     */
    fun searchRadius(center: Point, people: List<Point>): Double {
        val spread = people.maxOfOrNull { distanceMeters(center, it) } ?: 0.0
        return (spread * 0.4).coerceIn(800.0, 5_000.0)
    }

    /**
     * The best [max] spots for [people]: first the ones where the person who has furthest to go
     * doesn't go much further than the others, then a good rating with many reviews tips it.
     */
    fun rank(spots: List<Spot>, people: List<Point>, max: Int = MAX_SPOTS): List<Spot> {
        val good = spots.filter { (it.rating ?: 0.0) >= MIN_RATING && (it.ratings ?: 0) >= MIN_RATINGS }
        val pool = if (good.size >= max) good else spots
        if (people.isEmpty()) return pool.take(max)
        return pool.sortedBy { score(it, people) }.take(max)
    }

    /** Lower is better, in metres. */
    internal fun score(spot: Spot, people: List<Point>): Double {
        val distances = people.map { distanceMeters(it, spot.point) }
        val worst = distances.max()
        val best = distances.min()
        val confidence = ((spot.ratings ?: 0) / 50.0).coerceAtMost(1.0)
        val ratingBonus = ((spot.rating ?: 3.5) - 3.5) * RATING_WEIGHT_M * confidence
        return worst + 0.5 * (worst - best) - ratingBonus
    }

    /** The body of a places:searchNearby request. */
    fun nearbyBody(center: Point, radiusM: Double, kind: SpotKind, maxResults: Int = 15): String {
        val circle = JSONObject()
            .put("center", JSONObject().put("latitude", center.lat).put("longitude", center.lng))
            .put("radius", radiusM.coerceIn(1.0, 50_000.0))
        return JSONObject()
            .put("includedTypes", JSONArray(kind.types))
            .put("maxResultCount", maxResults)
            .put("rankPreference", "POPULARITY")
            .put("locationRestriction", JSONObject().put("circle", circle))
            .toString()
    }

    /** Only what the spot list shows (the id is free). Rating and ratings count make this Nearby Search Enterprise. */
    const val NEARBY_FIELDS =
        "places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.businessStatus"

    /** Open places from a places:searchNearby response. */
    fun nearbySpots(json: String): List<Spot> {
        val array = JSONObject(json).optJSONArray("places") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val p = array.optJSONObject(i) ?: return@mapNotNull null
            val status = p.optString("businessStatus")
            if (status.isNotEmpty() && status != "OPERATIONAL") return@mapNotNull null
            val location = p.optJSONObject("location") ?: return@mapNotNull null
            if (!location.has("latitude") || !location.has("longitude")) return@mapNotNull null
            val name = p.optJSONObject("displayName")?.optString("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Spot(
                name = name,
                address = p.optString("formattedAddress").takeIf { it.isNotBlank() },
                point = Point(location.getDouble("latitude"), location.getDouble("longitude")),
                rating = if (p.has("rating")) p.optDouble("rating") else null,
                ratings = if (p.has("userRatingCount")) p.optInt("userRatingCount") else null,
                placeId = p.optString("id").takeIf { it.isNotBlank() },
            )
        }
    }
}
