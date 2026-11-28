package io.github.amandhakar.pinpoint.nav

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.google.android.libraries.navigation.RoutingOptions
import io.github.amandhakar.pinpoint.R

/**
 * How you're getting there. Cycling is left out: Google doesn't offer cycling routes in India,
 * where Pinpoint is used.
 */
enum class TravelMode(val key: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    CAR("car", R.string.mode_car, R.drawable.ic_car),
    TWO_WHEELER("two_wheeler", R.string.mode_two_wheeler, R.drawable.ic_two_wheeler),
    WALK("walk", R.string.mode_walk, R.drawable.ic_walk),
    ;

    /** The Navigation SDK's value for this mode. */
    val sdkMode: Int
        get() = when (this) {
            CAR -> RoutingOptions.TravelMode.DRIVING
            TWO_WHEELER -> RoutingOptions.TravelMode.TWO_WHEELER
            WALK -> RoutingOptions.TravelMode.WALKING
        }

    companion object {
        fun of(key: String?): TravelMode = entries.firstOrNull { it.key == key } ?: CAR
    }
}
