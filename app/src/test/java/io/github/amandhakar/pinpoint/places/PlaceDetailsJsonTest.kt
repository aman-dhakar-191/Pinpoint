package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlaceDetailsJsonTest {
    private val full = """
        {"id": "ChIJabc",
         "displayName": {"text": "Sri Hari Dosa", "languageCode": "en"},
         "formattedAddress": "Mega Hills, Madhapur, Hyderabad, Telangana 500081, India",
         "primaryTypeDisplayName": {"text": "South Indian Restaurant"},
         "rating": 4.3, "userRatingCount": 1203,
         "currentOpeningHours": {"openNow": true, "nextCloseTime": "2026-12-20T17:30:00Z",
           "weekdayDescriptions": ["Monday: 7:00 AM – 11:00 PM", "Tuesday: 7:00 AM – 11:00 PM"]},
         "nationalPhoneNumber": "098765 43210", "internationalPhoneNumber": "+91 98765 43210",
         "websiteUri": "https://example.com/menu",
         "priceLevel": "PRICE_LEVEL_INEXPENSIVE",
         "priceRange": {"startPrice": {"currencyCode": "INR", "units": "200"}, "endPrice": {"currencyCode": "INR", "units": "400"}},
         "editorialSummary": {"text": "Busy dosa spot."},
         "businessStatus": "OPERATIONAL",
         "googleMapsUri": "https://maps.google.com/?cid=1",
         "reviews": [
           {"rating": 5, "relativePublishTimeDescription": "2 weeks ago", "text": {"text": "Crispy dosas."},
            "authorAttribution": {"displayName": "Ravi"}},
           {"rating": 3, "originalText": {"text": "Okay."}, "authorAttribution": {"displayName": "Meena"}},
           {"rating": 4}
         ],
         "photos": [
           {"name": "places/ChIJabc/photos/p1", "widthPx": 4000, "heightPx": 3000,
            "authorAttributions": [{"displayName": "Anil"}]},
           {"name": "places/ChIJabc/photos/p2"}
         ]}
    """.trimIndent()

    @Test
    fun readsEverythingTheCardShows() {
        val d = PlaceDetailsJson.parse(full, "fallback")
        assertEquals("ChIJabc", d.placeId)
        assertEquals("Sri Hari Dosa", d.name)
        assertEquals("South Indian Restaurant", d.type)
        assertEquals(4.3, d.rating!!, 0.001)
        assertEquals(1203, d.ratingCount)
        assertEquals(true, d.openNow)
        assertEquals(Instant.parse("2026-12-20T17:30:00Z"), d.nextChange)
        assertEquals(2, d.hours.size)
        assertEquals("098765 43210", d.phone)
        assertEquals("+919876543210", d.phoneDial)
        assertEquals("https://example.com/menu", d.website)
        assertEquals(PriceLevel.INEXPENSIVE, d.priceLevel)
        assertEquals("₹200–400", d.priceRange)
        assertEquals("Busy dosa spot.", d.summary)
        assertEquals("https://maps.google.com/?cid=1", d.mapsLink)
        assertFalse(d.closedForGood)
        assertTrue(d.hasAnything)
    }

    @Test
    fun keepsReviewsWithTextOnly() {
        val reviews = PlaceDetailsJson.parse(full, "x").reviews
        assertEquals(2, reviews.size)
        assertEquals(PlaceReview("Ravi", 5, "Crispy dosas.", "2 weeks ago"), reviews[0])
        assertEquals(PlaceReview("Meena", 3, "Okay.", null), reviews[1])
    }

    @Test
    fun readsPhotosWithWhoTookThem() {
        val photos = PlaceDetailsJson.parse(full, "x").photos
        assertEquals(PlacePhoto("places/ChIJabc/photos/p1", 4000, 3000, "Anil"), photos[0])
        assertNull(photos[1].author)
    }

    @Test
    fun missingFieldsStayEmpty() {
        val d = PlaceDetailsJson.parse("""{"displayName": {"text": "A spot"}}""", "id1")
        assertEquals("id1", d.placeId)
        assertNull(d.rating)
        assertNull(d.openNow)
        assertNull(d.nextChange)
        assertTrue(d.hours.isEmpty())
        assertTrue(d.reviews.isEmpty())
        assertTrue(d.photos.isEmpty())
        assertFalse(d.hasAnything)
    }

    @Test
    fun closedPlaceSaysWhenItOpens() {
        val d = PlaceDetailsJson.parse(
            """{"currentOpeningHours": {"openNow": false, "nextOpenTime": "2026-12-21T01:30:00Z", "nextCloseTime": "2026-12-21T17:30:00Z"}}""",
            "x",
        )
        assertEquals(false, d.openNow)
        assertEquals(Instant.parse("2026-12-21T01:30:00Z"), d.nextChange)
    }

    @Test
    fun knowsPermanentlyClosed() {
        assertTrue(PlaceDetailsJson.parse("""{"businessStatus": "CLOSED_PERMANENTLY"}""", "x").closedForGood)
        assertTrue(PlaceDetailsJson.parse("""{"businessStatus": "CLOSED_TEMPORARILY"}""", "x").closedForNow)
    }

    @Test
    fun ignoresNonWebLinks() {
        val d = PlaceDetailsJson.parse("""{"websiteUri": "javascript:alert(1)", "googleMapsUri": "http://x"}""", "x")
        assertNull(d.website)
        assertNull(d.mapsLink)
    }

    @Test
    fun photoRequestSkipsTheRedirect() {
        val path = PlaceDetailsJson.photoPath(PlacePhoto("places/a/photos/b", 0, 0, null), 1000)
        assertEquals("places/a/photos/b/media?maxWidthPx=1000&maxHeightPx=1000&skipHttpRedirect=true", path)
        assertEquals("https://lh3.googleusercontent.com/x", PlaceDetailsJson.photoUri("""{"photoUri": "https://lh3.googleusercontent.com/x"}"""))
        assertNull(PlaceDetailsJson.photoUri("{}"))
    }

    @Test
    fun agentJsonHasNoPhotoData() {
        val o = PlaceDetailsJson.toAgentJson(PlaceDetailsJson.parse(full, "x"))
        assertEquals(2, o.getInt("photoCount"))
        assertEquals("operational", o.getString("status"))
        assertEquals("inexpensive", o.getString("priceLevel"))
        assertFalse(o.has("photos"))
    }

    @Test
    fun recentPlacesKeepGooglesId() {
        val place = Place("Sri Hari Dosa", "Madhapur", Point(17.45, 78.39), "ChIJabc")
        assertEquals(listOf(place), PlacesJson.fromJson(PlacesJson.toJson(listOf(place))))
        val noId = Place("Pin", null, Point(17.0, 78.0))
        assertEquals(listOf(noId), PlacesJson.fromJson(PlacesJson.toJson(listOf(noId))))
    }

    @Test
    fun savedPlacesKeepGooglesId() {
        val place = Place("Sri Hari Dosa", "Madhapur", Point(17.45, 78.39), "ChIJabc")
        val list = Saved.save(emptyList(), SavedKind.OTHER, "Dosa", place) { "id1" }
        assertEquals("ChIJabc", list.single().place.placeId)
        assertEquals("ChIJabc", Saved.fromJson(Saved.toJson(list)).single().place.placeId)
    }
}
