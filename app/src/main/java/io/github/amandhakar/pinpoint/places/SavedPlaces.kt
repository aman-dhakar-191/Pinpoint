package io.github.amandhakar.pinpoint.places

import android.content.Context
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.distanceMeters
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SavedKind(val key: String) {
    HOME("home"),
    WORK("work"),
    OTHER("other"),
    ;

    companion object {
        fun of(key: String?): SavedKind? = entries.firstOrNull { it.key == key }
    }
}

/** A place you saved. Home and Work have fixed names; [label] is the name of any other. */
data class SavedPlace(val id: String, val kind: SavedKind, val label: String, val place: Place) {
    val point: Point get() = place.point!!
}

/** Changes to the saved list. Plain Kotlin and org.json so they can be unit tested. */
object Saved {
    const val MAX_LABEL = 40

    /** Two saves closer than this are the same place. */
    private const val SAME_PLACE_METERS = 25.0

    /**
     * Saves [place] as [kind]. A new Home or Work replaces the old one. Saving a place already
     * saved under Other renames it rather than adding it twice.
     */
    fun save(
        list: List<SavedPlace>,
        kind: SavedKind,
        label: String,
        place: Place,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): List<SavedPlace> {
        val point = place.point ?: return list
        val cleanLabel = clean(label) ?: clean(place.name) ?: return list
        // Google's place id is kept (its terms allow that), so the card can show photos and details.
        val stored = place.copy(placeId = place.placeId?.takeIf { it.isNotBlank() })
        if (kind != SavedKind.OTHER) {
            return sorted(list.filterNot { it.kind == kind } + SavedPlace(newId(), kind, cleanLabel, stored))
        }
        val same = list.firstOrNull { it.kind == SavedKind.OTHER && distanceMeters(it.point, point) < SAME_PLACE_METERS }
        if (same != null) {
            return list.map { if (it.id == same.id) it.copy(label = cleanLabel, place = stored) else it }
        }
        return list + SavedPlace(newId(), kind, cleanLabel, stored)
    }

    /** Renames a place saved under Other. Home and Work keep their names. */
    fun rename(list: List<SavedPlace>, id: String, label: String): List<SavedPlace> {
        val cleanLabel = clean(label) ?: return list
        return list.map { if (it.id == id && it.kind == SavedKind.OTHER) it.copy(label = cleanLabel) else it }
    }

    fun remove(list: List<SavedPlace>, id: String): List<SavedPlace> = list.filterNot { it.id == id }

    /** The saved place at [point], if any. */
    fun at(list: List<SavedPlace>, point: Point): SavedPlace? =
        list.filter { distanceMeters(it.point, point) < SAME_PLACE_METERS }
            .minByOrNull { distanceMeters(it.point, point) }

    fun of(list: List<SavedPlace>, kind: SavedKind): SavedPlace? = list.firstOrNull { it.kind == kind }

    /** What [saveAndFind] did: the new list, the place as saved, and the Home or Work it pushed out. */
    data class Result(val list: List<SavedPlace>, val saved: SavedPlace?, val replaced: SavedPlace?)

    /**
     * Saves [place] the way the pin card does (a place already saved under another kind moves
     * rather than being kept twice) and says which entry holds it now, for agents.
     */
    fun saveAndFind(
        list: List<SavedPlace>,
        kind: SavedKind,
        label: String,
        place: Place,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): Result {
        val point = place.point ?: return Result(list, null, null)
        val before = at(list, point)
        val others = if (before != null && before.kind != kind) remove(list, before.id) else list
        val replaced = if (kind == SavedKind.OTHER) null
        else of(others, kind)?.takeIf { distanceMeters(it.point, point) >= SAME_PLACE_METERS }
        var created: String? = null
        val out = save(others, kind, label, place) { newId().also { created = it } }
        val saved = created?.let { id -> out.firstOrNull { it.id == id } }
            ?: at(out, point)?.takeIf { it.kind == kind }
        return Result(out, saved, replaced)
    }

    /** Home first, then Work, then the rest in the order they were saved. */
    fun sorted(list: List<SavedPlace>): List<SavedPlace> = list.sortedBy { it.kind.ordinal }

    fun toJson(list: List<SavedPlace>): String = JSONArray().apply {
        list.forEach { saved ->
            put(
                JSONObject()
                    .put("id", saved.id)
                    .put("kind", saved.kind.key)
                    .put("label", saved.label)
                    .put("name", saved.place.name)
                    .put("address", saved.place.address ?: "")
                    .put("lat", saved.point.lat)
                    .put("lng", saved.point.lng)
                    .apply { saved.place.placeId?.let { put("placeId", it) } },
            )
        }
    }.toString()

    fun fromJson(json: String): List<SavedPlace> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val kind = SavedKind.of(o.optString("kind")) ?: return@mapNotNull null
            if (!o.has("lat") || !o.has("lng")) return@mapNotNull null
            val place = Place(
                name = o.optString("name"),
                address = o.optString("address").takeIf { it.isNotBlank() },
                point = Point(o.getDouble("lat"), o.getDouble("lng")),
                placeId = o.optString("placeId").takeIf { it.isNotBlank() },
            )
            SavedPlace(
                id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                kind = kind,
                label = o.optString("label").takeIf { it.isNotBlank() } ?: place.name,
                place = place,
            )
        }
    }.getOrDefault(emptyList())

    private fun clean(label: String?): String? = label?.trim()?.take(MAX_LABEL)?.takeIf { it.isNotEmpty() }
}

/** Your saved places, kept on the phone only. */
class SavedPlaces(context: Context) {
    private val prefs = context.getSharedPreferences("pinpoint_saved", Context.MODE_PRIVATE)

    fun load(): List<SavedPlace> = Saved.sorted(Saved.fromJson(prefs.getString(KEY, "[]") ?: "[]"))

    fun store(list: List<SavedPlace>): List<SavedPlace> {
        prefs.edit().putString(KEY, Saved.toJson(list)).apply()
        return list
    }

    private companion object {
        const val KEY = "places"
    }
}
