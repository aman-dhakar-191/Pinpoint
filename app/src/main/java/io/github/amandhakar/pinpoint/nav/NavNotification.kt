package io.github.amandhakar.pinpoint.nav

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import androidx.core.app.NotificationCompat
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import com.google.android.libraries.navigation.NotificationContentProvider
import com.google.android.libraries.navigation.NotificationContentProviderBase
import io.github.amandhakar.pinpoint.MainActivity
import io.github.amandhakar.pinpoint.R
import kotlin.math.roundToInt

/**
 * The notification shown while navigating, in place of the Navigation SDK's own.
 *
 * It shows the next turn and the time left, and asks to be a Live Update (Android 16's promoted
 * ongoing notifications), which shows it as a chip in the status bar. Phones that don't support
 * Live Updates show it as an ordinary ongoing notification.
 */
class NavNotification(private val app: Application) :
    NotificationContentProviderBase(app),
    NotificationContentProvider {

    /** Where we're heading, such as a place's name or a friend's. */
    @Volatile var destination: String? = null
        set(value) {
            field = value
            updateNotification()
        }

    @Volatile private var info: NavInfo? = null

    @Volatile var muted: Boolean = false
        set(value) {
            field = value
            updateNotification()
        }

    /** End was pressed and can still be taken back. */
    @Volatile var ending: Boolean = false
        set(value) {
            field = value
            updateNotification()
        }

    init {
        app.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.nav_channel), NotificationManager.IMPORTANCE_LOW),
        )
        NavInfoService.listen { navInfo ->
            info = navInfo
            updateNotification()
        }
    }

    override fun getNotification(): Notification {
        val navInfo = info
        val step = navInfo?.currentStep
        val toStep = navInfo?.distanceToCurrentStepMeters
        val left = timeLeft(navInfo?.timeToFinalDestinationSeconds, navInfo?.distanceToFinalDestinationMeters)
        val (title, text, chip) = when {
            ending -> Triple(app.getString(R.string.nav_ending), left, null)
            navInfo?.navState == NavState.REROUTING ->
                Triple(app.getString(R.string.nav_rerouting), left, app.getString(R.string.nav_rerouting_short))
            step != null && toStep != null -> {
                // Distance and turn in the title, the road in the text.
                val instruction = step.fullInstructionText?.takeIf { it.isNotBlank() } ?: app.getString(R.string.nav_continue)
                val distance = shortDistance(toStep)
                val turn = turnWords(TurnKind.ofManeuver(step.maneuver))
                Triple(if (turn == null) distance else "$distance · $turn", instruction, distance)
            }
            else -> Triple(
                destination?.let { app.getString(R.string.nav_heading_to, it) } ?: app.getString(R.string.nav_navigating),
                null,
                null,
            )
        }
        val open = PendingIntent.getActivity(
            app, 0,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_navigation)
            .setContentTitle(title)
            .setContentText(text ?: destination?.let { app.getString(R.string.nav_heading_to, it) })
            .setSubText(if (step != null && !ending) left else if (text != null) destination else null)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
            .apply {
                if (ending) {
                    addAction(0, app.getString(R.string.nav_keep_going), action(NavActionReceiver.KEEP_GOING))
                } else {
                    addAction(0, app.getString(R.string.nav_end), action(NavActionReceiver.END))
                    addAction(0, app.getString(if (muted) R.string.nav_unmute_short else R.string.nav_mute_short), action(NavActionReceiver.MUTE))
                }
            }
            .build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getBroadcast(
        app, 0,
        Intent(app, NavActionReceiver::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun turnWords(kind: TurnKind): String? {
        val words = when (kind) {
            TurnKind.LEFT, TurnKind.SHARP_LEFT -> R.string.voice_then_left
            TurnKind.RIGHT, TurnKind.SHARP_RIGHT -> R.string.voice_then_right
            TurnKind.SLIGHT_LEFT -> R.string.voice_then_slight_left
            TurnKind.SLIGHT_RIGHT -> R.string.voice_then_slight_right
            TurnKind.U_TURN -> R.string.voice_then_u_turn
            else -> return null
        }
        return app.getString(words).replaceFirstChar { it.uppercase() }
    }

    private fun shortDistance(meters: Int): String {
        val m = meters.coerceAtLeast(0)
        return when {
            m < 1000 -> app.getString(R.string.nav_dist_m, ((m / 10.0).roundToInt() * 10).coerceAtLeast(10))
            else -> app.getString(R.string.nav_dist_km, String.format("%.1f", m / 1000.0))
        }
    }

    private fun timeLeft(seconds: Int?, meters: Int?): String? {
        if (seconds == null || meters == null) return null
        val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
        val time = if (minutes < 60) {
            app.getString(R.string.nav_minutes, minutes)
        } else {
            app.getString(R.string.nav_hours_minutes, minutes / 60, minutes % 60)
        }
        return app.getString(R.string.nav_left, time, shortDistance(meters))
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        private const val CHANNEL = "navigation"
    }
}

/** The End, Keep going and Mute buttons on the navigation notification. Only Pinpoint can send these. */
class NavActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.action?.let { onAction?.invoke(it) }
    }

    companion object {
        const val END = "io.github.amandhakar.pinpoint.NAV_END"
        const val KEEP_GOING = "io.github.amandhakar.pinpoint.NAV_KEEP_GOING"
        const val MUTE = "io.github.amandhakar.pinpoint.NAV_MUTE"

        /** Set by the screen that's guiding. */
        @Volatile var onAction: ((String) -> Unit)? = null
    }
}

/** Receives turn-by-turn updates from the Navigation SDK for [NavNotification]. */
class NavInfoService : Service() {
    private lateinit var messenger: Messenger
    private var thread: HandlerThread? = null

    private class Incoming(looper: Looper) : Handler(looper) {
        private val turnByTurn = TurnByTurnManager.createInstance()

        override fun handleMessage(msg: Message) {
            if (msg.what == TurnByTurnManager.MSG_NAV_INFO) {
                publish(turnByTurn.readNavInfoFromBundle(msg.data))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val started = HandlerThread("NavInfoService", Process.THREAD_PRIORITY_DEFAULT).also { it.start() }
        thread = started
        messenger = Messenger(Incoming(started.looper))
    }

    override fun onBind(intent: Intent): IBinder = messenger.binder

    override fun onUnbind(intent: Intent): Boolean {
        publish(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        thread?.quitSafely()
        super.onDestroy()
    }

    companion object {
        private val listeners = java.util.concurrent.CopyOnWriteArrayList<(NavInfo?) -> Unit>()

        /** The last update, or null when guidance isn't sending any. */
        @Volatile var latest: NavInfo? = null
            private set

        /**
         * Calls [listener] with each update, on a background thread: the notification, the
         * spoken turns and the picture-in-picture window. Null means updates stopped.
         */
        fun listen(listener: (NavInfo?) -> Unit) {
            listeners += listener
        }

        fun stopListening(listener: (NavInfo?) -> Unit) {
            listeners -= listener
        }

        private fun publish(info: NavInfo?) {
            latest = info
            listeners.forEach { runCatching { it(info) } }
        }
    }
}
