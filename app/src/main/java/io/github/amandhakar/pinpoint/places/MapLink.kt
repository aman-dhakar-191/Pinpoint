package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import java.net.URI
import java.net.URLDecoder

/**
 * What a map link points at: a spot ([point]), something to search for ([query]), or both. [label]
 * is the name the link gives the place, if any.
 */
data class MapTarget(val point: Point?, val query: String?, val label: String?) {
    val isEmpty: Boolean get() = point == null && query.isNullOrBlank()
}

/**
 * Reads the map links other apps open, such as a calendar event's location: geo: links and Google
 * Maps links. Plain Kotlin and java.net so it can be unit tested.
 */
object MapLink {
    /** Hosts of Google's short map links, which have to be followed to find the place. */
    private val SHORT_HOSTS = setOf("maps.app.goo.gl", "goo.gl")

    /** Whether [link] is a short link that needs following before [parse] can read it. */
    fun isShort(link: String): Boolean {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in SHORT_HOSTS) return false
        return host == "maps.app.goo.gl" || (uri.rawPath ?: "").startsWith("/maps")
    }

    /** Whether [link] is a Google Maps web link Pinpoint reads. */
    fun isGoogleMaps(link: String): Boolean {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase() ?: return false
        val path = uri.rawPath ?: ""
        return when {
            host == "maps.google.com" || host.startsWith("maps.google.") -> true
            host == "google.com" || host == "www.google.com" || host.matches(Regex("(www\\.)?google\\.[a-z.]+")) ->
                path == "/maps" || path.startsWith("/maps/")
            else -> false
        }
    }

    /** The place [link] points at, or null if it isn't a map link Pinpoint can read. */
    fun parse(link: String): MapTarget? {
        val text = link.trim()
        if (text.startsWith("geo:", ignoreCase = true)) return parseGeo(text.substring(4))
        if (!isGoogleMaps(text)) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        return parseGoogle(uri)?.takeUnless { it.isEmpty }
    }

    /**
     * geo:lat,lng, geo:lat,lng?z=15, geo:0,0?q=address, geo:0,0?q=lat,lng(Label) and
     * geo:lat,lng?q=Name. A q gives the place; 0,0 alone means "no spot".
     */
    private fun parseGeo(rest: String): MapTarget? {
        val (path, queryString) = rest.split('?', limit = 2).let { it[0] to it.getOrNull(1) }
        val point = latLng(decode(path).substringBefore(';'))?.takeUnless { it.lat == 0.0 && it.lng == 0.0 }
        val q = queryString?.let { params(it)["q"] }?.trim()?.takeIf { it.isNotEmpty() }
        if (q != null) {
            // q=lat,lng(Label): a spot with a name.
            val named = Regex("^(-?[0-9.]+\\s*,\\s*-?[0-9.]+)\\s*(?:\\((.*)\\))?$").find(q)
            if (named != null) {
                val qPoint = latLng(named.groupValues[1])
                if (qPoint != null) return MapTarget(qPoint, null, named.groupValues[2].trim().ifEmpty { null })
            }
            return MapTarget(point, q, null)
        }
        return point?.let { MapTarget(it, null, null) }
    }

    private fun parseGoogle(uri: URI): MapTarget? {
        val params = uri.rawQuery?.let { params(it) }.orEmpty()
        val path = decode(uri.rawPath ?: "")
        // The place's own spot in a /maps/place/ link: data=!3d<lat>!4d<lng>.
        val dataPoint = Regex("!3d(-?[0-9.]+)!4d(-?[0-9.]+)").find(path + "?" + (uri.rawQuery ?: ""))?.let {
            latLng(it.groupValues[1] + "," + it.groupValues[2])
        }
        // The map's centre: /@lat,lng,17z.
        val atPoint = Regex("/@(-?[0-9.]+),(-?[0-9.]+)").find(path)?.let { latLng(it.groupValues[1] + "," + it.groupValues[2]) }

        // /maps/place/Name/..., /maps/search/Query/..., /maps/dir/From/To/...
        val segments = path.split('/').filter { it.isNotEmpty() }
        fun after(word: String): String? {
            val i = segments.indexOf(word)
            return segments.getOrNull(i + 1)?.takeIf { i >= 0 && !it.startsWith("@") && !it.startsWith("data=") }
                ?.replace('+', ' ')
        }
        val placeName = after("place")
        val searchText = after("search")
        val dirTo = segments.indexOf("dir").takeIf { it >= 0 }?.let { i ->
            segments.drop(i + 1).filterNot { it.startsWith("@") || it.startsWith("data=") }.lastOrNull()?.replace('+', ' ')
        }

        val q = listOf("destination", "daddr", "query", "q").firstNotNullOfOrNull { params[it]?.trim()?.takeIf { v -> v.isNotEmpty() } }
            ?: dirTo ?: searchText
        val ll = listOf("ll", "center", "sll").firstNotNullOfOrNull { params[it]?.let(::latLng) }

        if (q != null) {
            latLng(q)?.let { return MapTarget(it, null, placeName) }
            return MapTarget(dataPoint, q, placeName)
        }
        if (placeName != null) {
            latLng(placeName)?.let { return MapTarget(it, null, null) }
            return MapTarget(dataPoint, if (dataPoint == null) placeName else null, placeName)
        }
        val point = dataPoint ?: ll ?: atPoint ?: return null
        return MapTarget(point, null, null)
    }

    /** "17.44,78.38" (spaces allowed), in range, else null. */
    fun latLng(raw: String): Point? {
        val parts = raw.split(',').map { it.trim() }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lng = parts[1].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return Point(lat, lng)
    }

    private fun params(query: String): Map<String, String> = query.split('&').mapNotNull { pair ->
        if (pair.isEmpty()) return@mapNotNull null
        val key = decode(pair.substringBefore('=')).lowercase()
        val value = if ('=' in pair) decode(pair.substringAfter('=')) else ""
        key to value
    }.toMap()

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
