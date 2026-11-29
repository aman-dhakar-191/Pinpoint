package io.github.amandhakar.pinpoint.live

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A position in degrees. Plain numbers so it can be tested without Android or the Maps SDK. */
data class Point(val lat: Double, val lng: Double)

private const val EARTH_RADIUS_M = 6_371_000.0

/** Great-circle distance in metres. */
fun distanceMeters(a: Point, b: Point): Double {
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val dLat = lat2 - lat1
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** The point halfway between [a] and [b] along the great circle. */
fun midpoint(a: Point, b: Point): Point {
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val lng1 = Math.toRadians(a.lng)
    val dLng = Math.toRadians(b.lng - a.lng)
    val bx = cos(lat2) * cos(dLng)
    val by = cos(lat2) * sin(dLng)
    val lat = atan2(sin(lat1) + sin(lat2), sqrt((cos(lat1) + bx) * (cos(lat1) + bx) + by * by))
    val lng = lng1 + atan2(by, cos(lat1) + bx)
    return Point(Math.toDegrees(lat), (Math.toDegrees(lng) + 540) % 360 - 180)
}

/**
 * The middle of a group: the average of their positions on the globe, so it works across the
 * date line too. With two people it is the point halfway.
 */
fun centroid(points: List<Point>): Point? {
    if (points.isEmpty()) return null
    var x = 0.0
    var y = 0.0
    var z = 0.0
    for (p in points) {
        val lat = Math.toRadians(p.lat)
        val lng = Math.toRadians(p.lng)
        x += cos(lat) * cos(lng)
        y += cos(lat) * sin(lng)
        z += sin(lat)
    }
    x /= points.size
    y /= points.size
    z /= points.size
    val lng = atan2(y, x)
    val lat = atan2(z, sqrt(x * x + y * y))
    return Point(Math.toDegrees(lat), Math.toDegrees(lng))
}
