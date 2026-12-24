package io.github.amandhakar.pinpoint.live

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import io.github.amandhakar.pinpoint.MainActivity
import io.github.amandhakar.pinpoint.R
import java.util.Date
import kotlin.math.roundToInt

/**
 * Sends this phone's location to the live session while you share it. Runs as a foreground
 * service with a notification (with a Stop button), so it keeps going when Pinpoint is in the
 * background, and stops by itself when the time you picked runs out.
 *
 * It only starts from the app while it's on screen, after you chose to share. If Android kills
 * it, it doesn't restart on its own.
 */
class LiveShareService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var active: ActiveLive? = null
    private var uid: String? = null
    private var listener: LocationListenerCompat? = null
    private var lastWriteAt = 0L
    private var unwatch: (() -> Unit)? = null
    /** Whether stopping from the notification must ask first, because others would lose the group. */
    private var asksToEnd = false
    private var groupWatch: GroupWatch? = null
    private var lastSession: LiveSession? = null
    private var lastPoint: Point? = null
    private var arrivalSentFor: Long? = null
    private var endingFor: Long? = null
    /** Ends the group a little after everyone reached the leader's last stop. */
    private val endAllIn = Runnable { finish(notify = true) }
    private val expire = Runnable { finish(notify = true) }
    private var lastLocation: Location? = null
    private val warnEnding = Runnable { tellEnding() }
    /**
     * A phone that isn't moving gets no new fixes, so its last one is sent again each minute.
     * Without this a friend standing still would look like a dead phone.
     */
    private val heartbeat = object : Runnable {
        override fun run() {
            val manager = getSystemService(LocationManager::class.java)
            val last = lastLocation
            if (last != null && manager != null && LocationManagerCompat.isLocationEnabled(manager) &&
                System.currentTimeMillis() - lastWriteAt >= HEARTBEAT_MS
            ) {
                write(last, force = true)
            }
            handler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish(notify = true)
            return START_NOT_STICKY
        }
        val live = LiveStore.load(this)
        if (live == null || !live.sharing || !LiveCloud.available || !goForeground(live)) {
            stopEverything()
            return START_NOT_STICKY
        }
        if (active?.code == live.code) return START_NOT_STICKY
        stopUpdates()
        active = live
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, (live.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
        handler.removeCallbacks(warnEnding)
        val warnIn = live.expiresAt - System.currentTimeMillis() - WARN_BEFORE_MS
        if (warnIn > 0) handler.postDelayed(warnEnding, warnIn)
        LiveCloud.signIn { id ->
            if (active?.code != live.code) return@signIn
            if (id == null) {
                finish(notify = true)
            } else {
                uid = id
                startUpdates(live, id)
                watchGroup(live, id)
            }
        }
        return START_NOT_STICKY
    }

    private fun goForeground(live: ActiveLive): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.live_channel), NotificationManager.IMPORTANCE_LOW),
        )
        // A leader's Stop asks first until the group is known to have nobody else in it.
        asksToEnd = live.isOwner
        val notification = sharingNotification(live, asksToEnd)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            true
        } catch (e: RuntimeException) {
            // No location permission any more, or started from the background.
            Log.w(TAG, "Couldn't start sharing", e)
            false
        }
    }

    private fun sharingNotification(live: ActiveLive, askFirst: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Ending for everyone needs a yes, which only a screen can ask for.
        val stop = if (askFirst) {
            PendingIntent.getActivity(
                this, 2,
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_END_GROUP)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } else {
            PendingIntent.getService(
                this, 1,
                Intent(this, LiveShareService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val until = DateFormat.getTimeFormat(this).format(Date(live.expiresAt))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_live)
            .setContentTitle(
                getString(R.string.live_notification_title),
            )
            .setContentText(getString(R.string.live_notification_body, until))
            .setContentIntent(open)
            .addAction(0, getString(if (askFirst) R.string.live_end_for_all else R.string.live_stop), stop)
            .setCategory(NotificationCompat.CATEGORY_LOCATION_SHARING)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // A Live Update on Android 16: a "Sharing" chip in the status bar while it's on.
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(getString(R.string.live_notification_short))
            .build()
    }

    @SuppressLint("MissingPermission") // Checked just before.
    private fun startUpdates(live: ActiveLive, id: String) {
        val manager = getSystemService(LocationManager::class.java)
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val provider = manager?.let { pickProvider(it, fine) }
        if (manager == null || provider == null || !(fine || coarse)) {
            finish(notify = true)
            return
        }
        val newListener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) = write(location)
        }
        listener = newListener
        try {
            manager.getProviders(true)
                .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
                ?.let { write(it, force = true) }
            LocationManagerCompat.requestLocationUpdates(
                manager,
                provider,
                LocationRequestCompat.Builder(UPDATE_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(MIN_MOVE_METERS)
                    .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                    .build(),
                ContextCompat.getMainExecutor(this),
                newListener,
            )
            handler.removeCallbacks(heartbeat)
            handler.postDelayed(heartbeat, HEARTBEAT_MS)
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission gone", e)
            finish(notify = true)
        }
    }

    private fun write(location: Location, force: Boolean = false) {
        val live = active ?: return
        val id = uid ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastWriteAt < MIN_WRITE_GAP_MS) return
        lastWriteAt = now
        lastLocation = location
        val point = Point(location.latitude, location.longitude)
        lastPoint = point
        val battery = getSystemService(BatteryManager::class.java)
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        LiveCloud.writeLocation(live.code, id, live.name, point, level, battery?.isCharging == true) {
            // Refused: the session ended (deleted or out of time).
            finish(notify = true)
        }
        checkArrival()
    }

    /** Records reaching the leader's stop, once for each stop. */
    private fun checkArrival() {
        val live = active ?: return
        val id = uid ?: return
        val session = lastSession ?: return
        val stopAt = GroupWatch.arrivalDue(session, id, lastPoint) ?: return
        if (arrivalSentFor == stopAt) return
        arrivalSentFor = stopAt
        LiveCloud.writeArrival(live.code, id, stopAt)
    }

    /** The leader's phone ends the group once everyone reached the last stop, unless that changes first. */
    private fun checkAllIn(session: LiveSession) {
        val live = active ?: return
        val stop = session.stops[session.owner]
        val allIn = live.isOwner && stop != null && stop.final && session.members.size >= 2 &&
            session.arrivedInOrder.size == session.members.size
        if (allIn && endingFor != stop?.updatedAt) {
            endingFor = stop?.updatedAt
            handler.removeCallbacks(endAllIn)
            handler.postDelayed(endAllIn, END_AFTER_ALL_IN_MS)
        } else if (!allIn && endingFor != null) {
            endingFor = null
            handler.removeCallbacks(endAllIn)
        }
    }

    /**
     * Watches the group while you share, so stops, arrivals at the leader's stop and drifting past
     * the gap are told as notifications even with Pinpoint in the background. The app on screen
     * watches the same session, and Firebase sends it once for both.
     */
    private fun watchGroup(live: ActiveLive, id: String) {
        unwatch?.invoke()
        val watch = GroupWatch(id)
        groupWatch = watch
        val acks = SosAcks(id)
        unwatch = LiveCloud.watch(live.code, onChange = { session ->
            if (session != null && groupWatch === watch) {
                lastSession = session
                updateStopAction(live, session, id)
                val now = System.currentTimeMillis()
                watch.update(session, now).forEach(::tell)
                // Tells each sender this phone got their SOS, for their "reached N of M".
                acks.due(session, now).forEach { (sender, at) -> LiveCloud.ackSos(live.code, id, sender, at) }
                checkArrival()
                checkAllIn(session)
            }
        }, onDenied = {})
    }

    /** For the leader: Stop sharing while alone, End for everyone (which asks) once others join. */
    private fun updateStopAction(live: ActiveLive, session: LiveSession, id: String) {
        if (!live.isOwner) return
        val others = session.members.any { it.uid != id }
        if (others == asksToEnd) return
        asksToEnd = others
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, sharingNotification(live, others))
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't update the sharing notification", e)
        }
    }

    /** Five minutes before sharing runs out. */
    private fun tellEnding() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(GROUP_CHANNEL, getString(R.string.group_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, GROUP_CHANNEL)
            .setSmallIcon(R.drawable.ic_group)
            .setContentTitle(getString(R.string.live_ending_title))
            .setContentText(getString(R.string.live_ending_body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        try {
            manager.notify("ending", GROUP_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't notify", e)
        }
    }

    private fun tell(event: GroupEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(GROUP_CHANNEL, getString(R.string.group_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        createSosChannel(manager)
        val (tag, title, body) = when (event) {
            is GroupEvent.StopAdded -> Triple(
                "stop:${event.uid}",
                getString(if (event.byLeader) R.string.group_leader_stop_title else R.string.group_stop_title, event.name),
                listOfNotNull(event.reason, event.placeName).joinToString(" · ").ifEmpty { getString(R.string.group_stop_body) },
            )
            is GroupEvent.ReachedStop -> Triple(
                "reached",
                getString(R.string.group_reached_title, event.name, event.leaderName),
                resources.getQuantityString(R.plurals.group_reached_body, event.reached, event.reached, event.total),
            )
            is GroupEvent.AllArrived -> Triple(
                "reached",
                getString(R.string.group_all_in_title),
                getString(if (event.final && active?.isOwner == true) R.string.group_all_in_ending else R.string.group_all_in_body),
            )
            is GroupEvent.StatusPosted -> Triple("status:${event.uid}", getString(R.string.group_status_title, event.name, event.text), getString(R.string.group_stop_body))
            is GroupEvent.BatteryLow -> Triple(
                "battery:${event.uid}",
                getString(R.string.group_battery_title, event.name, event.level),
                getString(R.string.group_battery_body),
            )
            is GroupEvent.SosSent -> Triple(
                "sos:${event.uid}",
                getString(R.string.group_sos_title, event.name),
                getString(R.string.group_sos_body, DateFormat.getTimeFormat(this).format(Date(event.at))),
            )
            is GroupEvent.YouDrifted -> Triple(
                "gap:me",
                getString(R.string.group_you_drifted_title, distance(event.distanceM), event.leaderName),
                getString(R.string.group_gap_body, gapText(event.maxGapM)),
            )
            is GroupEvent.MemberDrifted -> Triple(
                "gap:${event.uid}",
                getString(R.string.group_member_drifted_title, event.name, distance(event.distanceM)),
                getString(R.string.group_gap_body, gapText(event.maxGapM)),
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val sos = event is GroupEvent.SosSent
        val builder = NotificationCompat.Builder(this, if (sos) SOS_CHANNEL else GROUP_CHANNEL)
            .setSmallIcon(R.drawable.ic_group)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(if (sos) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (sos) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
        if (event is GroupEvent.SosSent) {
            // Shows on the lock screen, and opens where they are in any maps app.
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            val where = PendingIntent.getActivity(
                this, event.uid.hashCode(),
                Intent(Intent.ACTION_VIEW, Uri.parse(SosLogic.mapsLink(event.point))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, getString(R.string.sos_open_in_maps), where)
        }
        val notification = builder.build()
        try {
            manager.notify(tag, GROUP_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't notify", e)
        }
    }

    /**
     * The SOS channel: an alarm sound, which Android plays even with the ringer on silent, a long
     * vibration and the lock screen. It may also break through Do Not Disturb when the person allowed
     * that for Pinpoint. A channel's sound can't change once made, so this is a new channel, and the
     * old, quieter one is removed.
     */
    private fun createSosChannel(manager: NotificationManager) {
        manager.deleteNotificationChannel(OLD_SOS_CHANNEL)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val channel = NotificationChannel(SOS_CHANNEL, getString(R.string.sos_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            description = getString(R.string.sos_channel_description)
            setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 400, 800, 400, 800)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun distance(meters: Double): String =
        if (meters < 1000) getString(R.string.distance_m, ((meters / 10).roundToInt() * 10).coerceAtLeast(10))
        else getString(R.string.distance_km, String.format("%.1f", meters / 1000))

    private fun gapText(meters: Int): String =
        if (meters < 1000) getString(R.string.gap_m, meters)
        else getString(R.string.gap_km, if (meters % 1000 == 0) "${meters / 1000}" else String.format("%.1f", meters / 1000.0))

    private fun stopWatching() {
        unwatch?.invoke()
        unwatch = null
        groupWatch = null
        lastSession = null
        lastPoint = null
        arrivalSentFor = null
        endingFor = null
        handler.removeCallbacks(endAllIn)
    }

    private fun pickProvider(manager: LocationManager, fine: Boolean): String? {
        val enabled = manager.getProviders(true)
        val preferred = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (fine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        return preferred.firstOrNull { it in enabled }
    }

    @SuppressLint("MissingPermission") // Removing updates needs no permission.
    private fun stopUpdates() {
        val manager = getSystemService(LocationManager::class.java)
        listener?.let { l -> manager?.let { LocationManagerCompat.removeUpdates(it, l) } }
        listener = null
        handler.removeCallbacks(heartbeat)
        lastLocation = null
    }

    /** Stops sharing: removes this phone's location (the whole session if it's yours). */
    private fun finish(notify: Boolean) {
        val live = active ?: LiveStore.load(this)
        val id = uid ?: LiveCloud.currentUid()
        if (live != null && id != null && LiveCloud.available) LiveCloud.leave(live.code, id, live.isOwner)
        if (live != null && LiveStore.load(this)?.code == live.code) LiveStore.clear(this)
        stopEverything()
        if (notify) onStopped?.invoke()
    }

    private fun stopEverything() {
        stopUpdates()
        stopWatching()
        handler.removeCallbacks(expire)
        handler.removeCallbacks(warnEnding)
        active = null
        uid = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopUpdates()
        stopWatching()
        handler.removeCallbacks(expire)
        handler.removeCallbacks(warnEnding)
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PinpointLive"
        private const val CHANNEL = "live_location"
        private const val NOTIFICATION_ID = 7
        private const val HEARTBEAT_MS = 60_000L
        private const val WARN_BEFORE_MS = 5 * 60_000L
        private const val GROUP_CHANNEL = "group_alerts"
        private const val SOS_CHANNEL = "group_sos_alarm"
        private const val OLD_SOS_CHANNEL = "group_sos"
        private const val END_AFTER_ALL_IN_MS = 2 * 60_000L

        /** Group alerts share one id and differ by tag, so each person's alert replaces the last. */
        private const val GROUP_NOTIFICATION_ID = 8
        private const val ACTION_STOP = "io.github.amandhakar.pinpoint.STOP_SHARING"
        private const val UPDATE_INTERVAL_MS = 10_000L
        private const val MIN_WRITE_GAP_MS = 5_000L
        private const val MIN_MOVE_METERS = 15f

        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        private var instance: LiveShareService? = null

        /** Told when sharing stops by itself or from the notification. */
        var onStopped: (() -> Unit)? = null

        val isRunning: Boolean get() = instance != null

        /** Starts sharing what [LiveStore] holds. Call only while the app is on screen. */
        fun start(context: Context): Boolean = try {
            ContextCompat.startForegroundService(context, Intent(context, LiveShareService::class.java))
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't start the sharing service", e)
            false
        }

        /** Stops sharing [code] without telling [onStopped]. */
        fun stop(code: String, isOwner: Boolean) {
            val service = instance
            if (service != null && service.active?.code == code) {
                service.finish(notify = false)
            } else {
                LiveCloud.currentUid()?.let { LiveCloud.leave(code, it, isOwner) }
            }
        }
    }
}
