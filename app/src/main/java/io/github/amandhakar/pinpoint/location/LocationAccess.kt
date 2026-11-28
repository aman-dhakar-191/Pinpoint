package io.github.amandhakar.pinpoint.location

import java.util.Locale

/** How much of the phone's location Pinpoint may use. */
enum class LocationAccess {
    /** Precise location: the blue dot and navigation both work. */
    PRECISE,

    /** Approximate only (Android 12+ lets people pick this): the dot works, navigation doesn't. */
    APPROXIMATE,

    /** No location permission. */
    NONE,
}

fun locationAccess(fineGranted: Boolean, coarseGranted: Boolean): LocationAccess = when {
    fineGranted -> LocationAccess.PRECISE
    coarseGranted -> LocationAccess.APPROXIMATE
    else -> LocationAccess.NONE
}

/**
 * Whether asking again would be pointless because Android won't show its permission dialog any
 * more, so the only way forward is the app's page in Settings.
 *
 * Android shows no rationale before the first request, shows one after a first "Don't allow", and
 * stops showing both the rationale and the dialog after a second one.
 */
fun mustUseSettings(access: LocationAccess, askedBefore: Boolean, showRationale: Boolean): Boolean =
    access != LocationAccess.PRECISE && askedBefore && !showRationale

/** A dropped pin's position, short enough for a card. */
fun formatLatLng(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
