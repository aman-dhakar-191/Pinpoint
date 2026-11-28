package io.github.amandhakar.pinpoint.live

import android.content.Context

/**
 * The live location you're part of, kept so it survives the app being closed. [sharing] is true
 * when this phone sends its own location (always for the person who started it, and for a friend
 * who agreed to meet in the middle).
 */
data class ActiveLive(
    val code: String,
    val mode: LiveMode,
    val expiresAt: Long,
    val isOwner: Boolean,
    val sharing: Boolean,
    val name: String,
)

object LiveStore {
    private const val PREFS = "pinpoint_live"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The current live location, or null if there is none or it has run out. */
    fun load(context: Context, now: Long = System.currentTimeMillis()): ActiveLive? {
        val p = prefs(context)
        val code = p.getString("code", null) ?: return null
        val mode = LiveMode.of(p.getString("mode", null)) ?: return null
        val expiresAt = p.getLong("expiresAt", 0)
        if (expiresAt <= now) {
            clear(context)
            return null
        }
        return ActiveLive(
            code = code,
            mode = mode,
            expiresAt = expiresAt,
            isOwner = p.getBoolean("isOwner", false),
            sharing = p.getBoolean("sharing", false),
            name = p.getString("name", "").orEmpty(),
        )
    }

    fun save(context: Context, live: ActiveLive) {
        prefs(context).edit()
            .putString("code", live.code)
            .putString("mode", live.mode.key)
            .putLong("expiresAt", live.expiresAt)
            .putBoolean("isOwner", live.isOwner)
            .putBoolean("sharing", live.sharing)
            .putString("name", live.name)
            .apply()
    }

    /** Forgets the live location, but keeps the name for next time. */
    fun clear(context: Context) {
        prefs(context).edit()
            .remove("code").remove("mode").remove("expiresAt")
            .remove("isOwner").remove("sharing").remove("name")
            .apply()
    }

    fun savedName(context: Context): String = prefs(context).getString("savedName", "").orEmpty()

    fun saveName(context: Context, name: String) {
        prefs(context).edit().putString("savedName", name).apply()
    }
}
