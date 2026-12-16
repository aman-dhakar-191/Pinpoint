package io.github.amandhakar.pinpoint.agent

import android.content.Context

/** Whether AI agent apps may use Pinpoint's tools. Off by default. */
object AgentPrefs {
    private const val PREFS = "pinpoint_agents"
    private const val KEY_ON = "tools_on"

    fun toolsOn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, false)

    fun setToolsOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
    }
}
