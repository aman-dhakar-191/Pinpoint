package io.github.amandhakar.pinpoint.places

import android.content.Context

/** The last few places you navigated to, kept on the phone only. */
class RecentPlaces(context: Context) {
    private val prefs = context.getSharedPreferences("pinpoint_recent", Context.MODE_PRIVATE)

    fun load(): List<Place> = PlacesJson.fromJson(prefs.getString(KEY, "[]") ?: "[]")

    fun add(place: Place): List<Place> {
        val updated = addRecent(load(), place)
        prefs.edit().putString(KEY, PlacesJson.toJson(updated)).apply()
        return updated
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "places"
    }
}
