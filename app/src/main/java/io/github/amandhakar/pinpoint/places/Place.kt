package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.json.JSONArray
import org.json.JSONObject

/**
 * A place to go: a search result, a tapped place on the map, or a recent destination.
 * [point] is null for a search suggestion until its location is looked up.
 */
data class Place(
    val name: String,
    val address: String?,
    val point: Point?,
    val placeId: String? = null,
)

/** Reading and writing Google's Places API (New) JSON. Plain org.json so it can be unit tested. */
object PlacesJson {
    /** The body of a places:autocomplete request, biased to 50 km around [near] when known. */
    fun autocompleteBody(input: String, sessionToken: String, near: Point?): String {
        val body = JSONObject()
            .put("input", input)
            .put("sessionToken", sessionToken)
        if (near != null) {
            val center = JSONObject().put("latitude", near.lat).put("longitude", near.lng)
            body.put("locationBias", JSONObject().put("circle", JSONObject().put("center", center).put("radius", 50_000.0)))
        }
        return body.toString()
    }

    /** Place suggestions from a places:autocomplete response. Query suggestions are skipped. */
    fun suggestions(json: String): List<Place> {
        val array = JSONObject(json).optJSONArray("suggestions") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val prediction = array.optJSONObject(i)?.optJSONObject("placePrediction") ?: return@mapNotNull null
            val placeId = prediction.optString("placeId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val format = prediction.optJSONObject("structuredFormat")
            val main = format?.textOf("mainText") ?: prediction.textOf("text") ?: return@mapNotNull null
            Place(name = main, address = format?.textOf("secondaryText"), point = null, placeId = placeId)
        }
    }

    /** The location from a Place Details response asked for the location field only. */
    fun location(json: String): Point? {
        val location = JSONObject(json).optJSONObject("location") ?: return null
        if (!location.has("latitude") || !location.has("longitude")) return null
        return Point(location.getDouble("latitude"), location.getDouble("longitude"))
    }

    fun toJson(places: List<Place>): String = JSONArray().apply {
        places.forEach { place ->
            val point = place.point ?: return@forEach
            put(
                JSONObject()
                    .put("name", place.name)
                    .put("address", place.address ?: "")
                    .put("lat", point.lat)
                    .put("lng", point.lng)
                    .apply { place.placeId?.let { put("placeId", it) } },
            )
        }
    }.toString()

    fun fromJson(json: String): List<Place> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            if (!o.has("lat") || !o.has("lng")) return@mapNotNull null
            Place(
                name = o.optString("name"),
                address = o.optString("address").takeIf { it.isNotBlank() },
                point = Point(o.getDouble("lat"), o.getDouble("lng")),
                placeId = o.optString("placeId").takeIf { it.isNotBlank() },
            )
        }
    }.getOrDefault(emptyList())

    private fun JSONObject.textOf(key: String): String? =
        optJSONObject(key)?.optString("text")?.takeIf { it.isNotBlank() }
}

/** Keeps the latest destination first, without repeats, at most [max]. */
fun addRecent(recent: List<Place>, place: Place, max: Int = 8): List<Place> {
    if (place.point == null) return recent
    val others = recent.filterNot { it.name == place.name && it.address == place.address }
    return (listOf(place) + others).take(max)
}
