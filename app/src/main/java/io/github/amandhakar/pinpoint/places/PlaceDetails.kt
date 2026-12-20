package io.github.amandhakar.pinpoint.places

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * What Google knows about a place, for the pin card and agents. Every field is optional: Google
 * leaves out whatever it doesn't have, and the card hides what's missing.
 */
data class PlaceDetails(
    val placeId: String,
    val name: String? = null,
    val address: String? = null,
    val rating: Double? = null,
    val ratingCount: Int? = null,
    /** Null when Google has no opening hours. */
    val openNow: Boolean? = null,
    /** When it next closes (while open) or opens (while closed), if Google says. */
    val nextChange: Instant? = null,
    /** One line a day, as Google writes them: "Monday: 7:00 AM – 11:00 PM". */
    val hours: List<String> = emptyList(),
    val phone: String? = null,
    /** The number to dial, with the country code. */
    val phoneDial: String? = null,
    val website: String? = null,
    val priceLevel: PriceLevel? = null,
    /** "₹200–400", when Google gives a price range. */
    val priceRange: String? = null,
    /** Google's short description of the place. */
    val summary: String? = null,
    /** "Restaurant", Google's main type for it. */
    val type: String? = null,
    val reviews: List<PlaceReview> = emptyList(),
    val photos: List<PlacePhoto> = emptyList(),
    val closedForGood: Boolean = false,
    val closedForNow: Boolean = false,
    val mapsLink: String? = null,
) {
    /** Whether there is anything to show beyond the name and address. */
    val hasAnything: Boolean
        get() = rating != null || openNow != null || hours.isNotEmpty() || phone != null || website != null ||
            priceLevel != null || priceRange != null || summary != null || reviews.isNotEmpty() || photos.isNotEmpty() ||
            closedForGood || closedForNow
}

enum class PriceLevel { FREE, INEXPENSIVE, MODERATE, EXPENSIVE, VERY_EXPENSIVE }

data class PlaceReview(
    val author: String,
    val rating: Int?,
    val text: String,
    /** "2 weeks ago". */
    val ago: String?,
)

/**
 * A photo of the place. [name] is Google's photo resource ("places/…/photos/…"); [author] must be
 * shown with the photo, as Google asks.
 */
data class PlacePhoto(val name: String, val width: Int, val height: Int, val author: String?)

/** Reading Google's Place Details (New) JSON. Plain org.json so it can be unit tested. */
object PlaceDetailsJson {
    /**
     * Everything the card shows, in one Place Details request. The richest fields here
     * (editorialSummary, reviews) make the whole request bill as Place Details Enterprise +
     * Atmosphere; the rest come with it at no extra cost. Photos themselves are separate
     * Place Photo requests, made only for the photos on screen.
     */
    const val FIELDS = "id,displayName,formattedAddress,primaryTypeDisplayName,rating,userRatingCount," +
        "currentOpeningHours,nationalPhoneNumber,internationalPhoneNumber,websiteUri,priceLevel,priceRange," +
        "editorialSummary,reviews,photos,businessStatus,googleMapsUri"

    /** At most this many photos and reviews are kept. */
    const val MAX_PHOTOS = 10
    const val MAX_REVIEWS = 5

    fun parse(json: String, placeId: String): PlaceDetails {
        val o = JSONObject(json)
        val hours = o.optJSONObject("currentOpeningHours")
        val status = o.optString("businessStatus")
        return PlaceDetails(
            placeId = o.optString("id").takeIf { it.isNotBlank() } ?: placeId,
            name = o.textOf("displayName"),
            address = o.str("formattedAddress"),
            rating = o.optDouble("rating").takeUnless { it.isNaN() || it <= 0.0 },
            ratingCount = o.optInt("userRatingCount", 0).takeIf { it > 0 },
            openNow = hours?.takeIf { it.has("openNow") }?.optBoolean("openNow"),
            nextChange = hours?.let { h ->
                val key = if (h.optBoolean("openNow")) "nextCloseTime" else "nextOpenTime"
                h.str(key)?.let { runCatching { Instant.parse(it) }.getOrNull() }
            },
            hours = hours?.optJSONArray("weekdayDescriptions").strings(),
            phone = o.str("nationalPhoneNumber") ?: o.str("internationalPhoneNumber"),
            phoneDial = (o.str("internationalPhoneNumber") ?: o.str("nationalPhoneNumber"))?.filter { it.isDigit() || it == '+' },
            website = o.str("websiteUri")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            priceLevel = when (o.optString("priceLevel")) {
                "PRICE_LEVEL_FREE" -> PriceLevel.FREE
                "PRICE_LEVEL_INEXPENSIVE" -> PriceLevel.INEXPENSIVE
                "PRICE_LEVEL_MODERATE" -> PriceLevel.MODERATE
                "PRICE_LEVEL_EXPENSIVE" -> PriceLevel.EXPENSIVE
                "PRICE_LEVEL_VERY_EXPENSIVE" -> PriceLevel.VERY_EXPENSIVE
                else -> null
            },
            priceRange = o.optJSONObject("priceRange")?.let(::priceRange),
            summary = o.textOf("editorialSummary"),
            type = o.textOf("primaryTypeDisplayName"),
            reviews = o.optJSONArray("reviews").objects().mapNotNull { r ->
                val text = r.textOf("text") ?: r.textOf("originalText") ?: return@mapNotNull null
                PlaceReview(
                    author = r.optJSONObject("authorAttribution")?.str("displayName") ?: "",
                    rating = r.optInt("rating", 0).takeIf { it in 1..5 },
                    text = text,
                    ago = r.str("relativePublishTimeDescription"),
                )
            }.take(MAX_REVIEWS),
            photos = o.optJSONArray("photos").objects().mapNotNull { p ->
                val name = p.str("name") ?: return@mapNotNull null
                PlacePhoto(
                    name = name,
                    width = p.optInt("widthPx", 0),
                    height = p.optInt("heightPx", 0),
                    author = p.optJSONArray("authorAttributions").objects().firstNotNullOfOrNull { it.str("displayName") },
                )
            }.take(MAX_PHOTOS),
            closedForGood = status == "CLOSED_PERMANENTLY",
            closedForNow = status == "CLOSED_TEMPORARILY",
            mapsLink = o.str("googleMapsUri")?.takeIf { it.startsWith("https://") },
        )
    }

    /**
     * The path of a Place Photo request for [photo], no wider or taller than [maxPx]. It answers
     * with a short-lived image address instead of redirecting, so errors come back as JSON.
     */
    fun photoPath(photo: PlacePhoto, maxPx: Int): String =
        "${photo.name}/media?maxWidthPx=$maxPx&maxHeightPx=$maxPx&skipHttpRedirect=true"

    /** The image address from a Place Photo answer. */
    fun photoUri(json: String): String? =
        JSONObject(json).str("photoUri")?.takeIf { it.startsWith("https://") }

    /** For agents: the details as JSON, without photos' image data. */
    fun toAgentJson(d: PlaceDetails): JSONObject = JSONObject()
        .put("place_id", d.placeId)
        .put("name", d.name ?: JSONObject.NULL)
        .put("type", d.type ?: JSONObject.NULL)
        .put("address", d.address ?: JSONObject.NULL)
        .put("rating", d.rating ?: JSONObject.NULL)
        .put("ratingCount", d.ratingCount ?: JSONObject.NULL)
        .put("status", when {
            d.closedForGood -> "closed permanently"
            d.closedForNow -> "closed temporarily"
            else -> "operational"
        })
        .put("openNow", d.openNow ?: JSONObject.NULL)
        .put("nextChange", d.nextChange?.toString() ?: JSONObject.NULL)
        .put("hours", JSONArray(d.hours))
        .put("phone", d.phone ?: JSONObject.NULL)
        .put("website", d.website ?: JSONObject.NULL)
        .put("priceLevel", d.priceLevel?.name?.lowercase() ?: JSONObject.NULL)
        .put("priceRange", d.priceRange ?: JSONObject.NULL)
        .put("description", d.summary ?: JSONObject.NULL)
        .put("reviews", JSONArray().apply {
            d.reviews.forEach { r ->
                put(JSONObject().put("author", r.author).put("rating", r.rating ?: JSONObject.NULL)
                    .put("when", r.ago ?: JSONObject.NULL).put("text", r.text))
            }
        })
        .put("photoCount", d.photos.size)
        .put("googleMapsLink", d.mapsLink ?: JSONObject.NULL)

    private fun priceRange(range: JSONObject): String? {
        val start = range.optJSONObject("startPrice")
        val end = range.optJSONObject("endPrice")
        val currency = (start ?: end)?.str("currencyCode") ?: return null
        // Fixed symbols for the usual ones, since the phone's locale can spell them differently.
        val symbol = when (currency) {
            "INR" -> "₹"
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            else -> "$currency "
        }
        fun units(p: JSONObject?) = p?.optString("units")?.takeIf { it.isNotBlank() && it != "0" }
        val from = units(start)
        val to = units(end)
        return when {
            from != null && to != null -> "$symbol$from–$to"
            from != null -> "$symbol$from+"
            to != null -> "Up to $symbol$to"
            else -> null
        }
    }

    private fun JSONObject.str(key: String): String? = optString(key).takeIf { has(key) && it.isNotBlank() }

    private fun JSONObject.textOf(key: String): String? = optJSONObject(key)?.str("text")

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
}
