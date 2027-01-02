package io.github.amandhakar.pinpoint.nav

import android.app.Activity
import android.util.Log
import androidx.annotation.StringRes
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.AlternateRoutesStrategy
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.DisplayOptions
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import io.github.amandhakar.pinpoint.R

/** A place to stop at on the way. */
data class NavStop(val position: LatLng, val title: String)

/**
 * Turn-by-turn guidance through the Google Navigation SDK.
 *
 * The navigator is created the first time someone starts navigation, not at launch. The first
 * time, the Navigation SDK shows Google's terms dialog itself; navigation only works once they're
 * accepted.
 *
 * Billing: Google bills each destination set with [Navigator.setDestination], including each
 * stop on the way and each [retarget] towards a friend who moved. Starting guidance and rerouting along the way are free.
 */
class Guide(
    private val activity: Activity,
    private val listener: Listener,
) {
    interface Listener {
        fun onRouteFound()
        fun onGuidanceStarted()
        fun onGuidanceEnded(arrived: Boolean)
        fun onProblem(@StringRes message: Int)

        /** Reached the destination. Call [stop] to finish, or [retarget] to keep going. */
        fun onArrived()

        /** The route changed: rerouted, or a new destination. */
        fun onRouteChanged()

        /** A stop called [title] was put into the running trip. */
        fun onStopAdded(title: String)

        /** A stop on the way is behind: [reached], or skipped. Guidance carries on. */
        fun onStopPassed(title: String, reached: Boolean)

        /**
         * Guidance an earlier screen started is still running, after Android rebuilt the screen.
         * [destination] and [title] are where it goes, when the Navigation SDK says.
         */
        fun onGuidanceResumed(destination: LatLng?, title: String?)
    }

    private var navigator: Navigator? = null
    private var gettingNavigator = false
    private val waitingForNavigator = mutableListOf<(Navigator) -> Unit>()
    private val arrivalListener = Navigator.ArrivalListener { event ->
        if (isGuiding) {
            if (event.isFinalDestination) listener.onArrived() else nextLeg(reached = true)
        }
    }
    private val routeListener = Navigator.RouteChangedListener {
        if (isGuiding) {
            voice.routeChanged()
            listener.onRouteChanged()
        }
    }

    var isGuiding: Boolean = false
        private set

    /** Notes the GPS readings each time Google reroutes (see [RerouteRecorder]). */
    private val reroutes = RerouteRecorder(activity.application)
    private val reroutingListener = Navigator.ReroutingListener {
        if (isGuiding) reroutes.record()
    }

    /** Stops still ahead, before the destination. */
    val stopsLeft: Int get() = stops.size
    val pendingStops: List<NavStop> get() = stops

    /**
     * Whether the Navigation SDK's own destination marker is off, so the screen marks the stops and
     * the destination itself. The SDK marks only where the current leg ends, which made a stop look
     * like the destination.
     */
    val marksOwnStops: Boolean get() = ownMarkers

    /** The route past the next stop, or nothing with no stop ahead. */
    fun onwardPoints(): List<LatLng> {
        if (!isGuiding || stops.isEmpty()) return emptyList()
        return runCatching { navigator?.routeSegments?.drop(1)?.flatMap { it.latLngs } }.getOrNull().orEmpty()
    }

    /** Used for the next route, including a retarget. */
    var travelMode: TravelMode = TravelMode.CAR
        set(value) {
            field = value
            voice.travelMode = value
        }

    private var notification: NavNotification? = null

    /** Pinpoint's own spoken turns, with distances (see [VoiceGuide]). */
    private val voice = VoiceGuide.get(activity.application).also {
        it.towardsStop = { stops.isNotEmpty() }
        it.onUnavailable = {
            ownVoice = false
            applyAudio()
        }
    }

    /** Whether [voice] speaks the turns; otherwise the Navigation SDK's own voice does. */
    private var ownVoice = false

    /** No voice at all while navigating: the mute button. */
    var muted: Boolean = false
        set(value) {
            field = value
            voice.muted = value
            notification?.muted = value
            applyAudio()
        }

    private fun applyAudio() {
        val navigator = navigator ?: return
        navigator.setAudioGuidance(
            when {
                muted -> Navigator.AudioGuidance.SILENT
                // Traffic and new-route alerts stay with Google; turns are Pinpoint's.
                ownVoice -> Navigator.AudioGuidance.VOICE_ALERTS_ONLY
                else -> Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE
            },
        )
    }

    /** Counts route requests, so an answer to one that was cancelled is ignored. */
    private var routeRequest = 0

    /**
     * Plans a route from where the phone is to [destination], through [via] in order, and starts
     * guidance.
     */
    fun navigateTo(destination: LatLng, title: String, via: List<NavStop> = emptyList()) {
        val request = ++routeRequest
        withNavigator { navigator ->
            if (request != routeRequest) return@withNavigator
            val waypoints = (via + NavStop(destination, title)).map { waypoint(it.position, it.title) ?: return@withNavigator }
            val route = if (via.isEmpty()) {
                navigator.setDestination(waypoints.first(), routingOptions())
            } else {
                navigator.setDestinations(waypoints, routingOptions(), withoutMarkers())
            }
            route.setOnResultListener { status ->
                if (request != routeRequest) return@setOnResultListener
                if (status == Navigator.RouteStatus.OK) {
                    stops = via
                    ownMarkers = via.isNotEmpty()
                    listener.onRouteFound()
                    notification?.destination = title
                    followTurns(navigator)
                    applyAudio()
                    navigator.startGuidance()
                    isGuiding = true
                    running = true
                    reroutes.start()
                    listener.onGuidanceStarted()
                } else {
                    Log.w(TAG, "No route: $status")
                    listener.onProblem(routeProblem(status))
                }
            }
        }
    }

    /**
     * Moves the destination while guiding, for a target that moves (a friend, a meeting point).
     * Each call is a new billable destination, so callers throttle it.
     */
    fun retarget(destination: LatLng, title: String) {
        val navigator = navigator ?: return
        if (!isGuiding) return
        val waypoint = waypoint(destination, title) ?: return
        navigator.setDestination(waypoint, routingOptions()).setOnResultListener { status ->
            if (!isGuiding) return@setOnResultListener
            if (status == Navigator.RouteStatus.OK) {
                stops = emptyList()
                ownMarkers = false
                notification?.destination = title
                if (!navigator.isGuidanceRunning) navigator.startGuidance()
            } else {
                Log.w(TAG, "No route to the new target: $status")
                listener.onProblem(routeProblem(status))
            }
        }
    }

    /**
     * Replaces the stops still ahead, [added] being the new one: a new route from where the phone
     * is, through [via], to the same destination. Each is a new billable destination.
     */
    fun changeStops(destination: LatLng, title: String, via: List<NavStop>, added: String) {
        val navigator = navigator ?: return
        if (!isGuiding) return
        val request = ++routeRequest
        val waypoints = (via + NavStop(destination, title)).map { waypoint(it.position, it.title) ?: return }
        navigator.setDestinations(waypoints, routingOptions(), withoutMarkers()).setOnResultListener { status ->
            if (request != routeRequest || !isGuiding) return@setOnResultListener
            if (status == Navigator.RouteStatus.OK) {
                stops = via
                ownMarkers = true
                if (!navigator.isGuidanceRunning) navigator.startGuidance()
                listener.onStopAdded(added)
            } else {
                Log.w(TAG, "No route through the new stop: $status")
                listener.onProblem(routeProblem(status))
            }
        }
    }

    /** Seconds and metres left to the destination, or null when not guiding. */
    fun remaining(): Pair<Int, Int>? =
        if (isGuiding) runCatching { navigator?.currentTimeAndDistance?.let { it.seconds to it.meters } }.getOrNull() else null

    /** The points of the route being followed now, through any stops, or null when there's none. */
    fun routePoints(): List<LatLng>? {
        if (!isGuiding) return null
        return runCatching {
            if (stops.isEmpty()) navigator?.currentRouteSegment?.latLngs
            else navigator?.routeSegments?.flatMap { it.latLngs }
        }.getOrNull()
    }

    /** Leaves out the next stop and heads for what comes after it. */
    fun skipStop() {
        if (isGuiding && stops.isNotEmpty()) nextLeg(reached = false)
    }

    private fun nextLeg(reached: Boolean) {
        val navigator = navigator ?: return
        val passed = stops.firstOrNull()?.title.orEmpty()
        stops = stops.drop(1)
        navigator.continueToNextDestination()
        navigator.startGuidance()
        listener.onStopPassed(passed, reached)
    }

    private fun waypoint(destination: LatLng, title: String): Waypoint? = try {
        Waypoint.builder()
            .setLatLng(destination.latitude, destination.longitude)
            .setTitle(title)
            .build()
    } catch (e: RuntimeException) {
        Log.w(TAG, "Couldn't make a waypoint", e)
        listener.onProblem(R.string.nav_error_route)
        null
    }

    private fun withoutMarkers() = DisplayOptions().hideDestinationMarkers(true)

    /** One route only: no "Similar ETA" alternatives on the map. */
    private fun routingOptions() =
        RoutingOptions()
            .travelMode(travelMode.sdkMode)
            .alternateRoutesStrategy(AlternateRoutesStrategy.SHOW_NONE)

    /**
     * Replaces the Navigation SDK's notification with [NavNotification]. It must happen before
     * the navigator is created, and only once while the app runs.
     */
    private fun useOwnNotification() {
        val app = activity.application
        notification = shared ?: try {
            NavNotification(app).also {
                NavigationApi.initForegroundServiceManagerProvider(app, NavNotification.NOTIFICATION_ID, it)
                shared = it
            }
        } catch (e: RuntimeException) {
            // Already set up earlier in this process, or not supported: keep the SDK's notification.
            Log.w(TAG, "Keeping the Navigation SDK's notification", e)
            null
        }
        notification?.muted = muted
        notification?.ending = false
    }

    /**
     * Sends the next turn and the time left to [NavInfoService], for the notification, the
     * spoken turns and the picture-in-picture window. When that fails, the Navigation SDK's own
     * voice speaks the turns.
     */
    private fun followTurns(navigator: Navigator) {
        voice.travelMode = travelMode
        val ok = runCatching {
            navigator.registerServiceForNavUpdates(activity.packageName, NavInfoService::class.java.name, 1)
        }.getOrDefault(false)
        if (!ok) Log.w(TAG, "Couldn't follow turns")
        ownVoice = ok
        if (ok) voice.start() else voice.stop()
    }

    /** Shows on the notification that End can still be taken back. */
    fun showEnding(ending: Boolean) {
        notification?.ending = ending
    }

    /** Drops a route that is still being planned. */
    fun cancelRoute() {
        if (isGuiding) return
        routeRequest++
        navigator?.clearDestinations()
    }

    /** Ends guidance and drops the destination. */
    fun stop(arrived: Boolean = false) = finishGuidance(arrived)

    /**
     * Picks up guidance that is still running from before Android rebuilt the screen, so the
     * screen, the notification and what the group sees match what the Navigation SDK is doing.
     * Without this, the old route stays on the map while the screen thinks nothing is running,
     * and the group never gets the route.
     */
    fun resume() {
        if (!running || isGuiding) return
        withNavigator { navigator ->
            if (isGuiding) return@withNavigator
            if (!navigator.isGuidanceRunning) {
                running = false
                return@withNavigator
            }
            val destination = runCatching {
                val last = if (stops.isEmpty()) navigator.currentRouteSegment else navigator.routeSegments?.lastOrNull()
                last?.destinationWaypoint
            }.getOrNull()
            notification?.destination = destination?.title
            followTurns(navigator)
            applyAudio()
            isGuiding = true
            reroutes.start()
            listener.onGuidanceResumed(destination?.position, destination?.title)
        }
    }

    /**
     * Call when Android destroys the activity to rebuild it: guidance keeps running for the new
     * one, so only this screen's listeners go.
     */
    fun detach() {
        navigator?.let {
            it.removeArrivalListener(arrivalListener)
            it.removeRouteChangedListener(routeListener)
            it.removeReroutingListener(reroutingListener)
        }
        reroutes.stop()
        navigator = null
        isGuiding = false
    }

    /** Call when the activity is finishing for good. */
    fun release() {
        navigator?.let {
            it.removeArrivalListener(arrivalListener)
            it.removeRouteChangedListener(routeListener)
            it.removeReroutingListener(reroutingListener)
            if (isGuiding) it.stopGuidance()
            it.cleanup()
        }
        voice.stop()
        reroutes.stop()
        navigator = null
        isGuiding = false
        running = false
        stops = emptyList()
        ownMarkers = false
    }

    private fun finishGuidance(arrived: Boolean) {
        routeRequest++
        navigator?.let {
            it.stopGuidance()
            it.clearDestinations()
            it.unregisterServiceForNavUpdates()
        }
        voice.stop()
        reroutes.stop()
        val wasGuiding = isGuiding
        isGuiding = false
        running = false
        stops = emptyList()
        ownMarkers = false
        if (wasGuiding || arrived) listener.onGuidanceEnded(arrived)
    }

    private fun withNavigator(block: (Navigator) -> Unit) {
        navigator?.let {
            block(it)
            return
        }
        waitingForNavigator += block
        if (gettingNavigator) return
        gettingNavigator = true
        useOwnNotification()
        NavigationApi.getNavigator(
            activity,
            object : NavigationApi.NavigatorListener {
                override fun onNavigatorReady(ready: Navigator) {
                    gettingNavigator = false
                    navigator = ready
                    // Swiping Pinpoint away from recent apps ends guidance and its notification.
                    ready.setTaskRemovedBehavior(Navigator.TaskRemovedBehavior.QUIT_SERVICE)
                    ready.addArrivalListener(arrivalListener)
                    ready.addRouteChangedListener(routeListener)
                    ready.addReroutingListener(reroutingListener)
                    val blocks = waitingForNavigator.toList()
                    waitingForNavigator.clear()
                    blocks.forEach { it(ready) }
                }

                override fun onError(@NavigationApi.ErrorCode errorCode: Int) {
                    gettingNavigator = false
                    waitingForNavigator.clear()
                    Log.w(TAG, "Navigator unavailable: $errorCode")
                    listener.onProblem(navigatorProblem(errorCode))
                }
            },
        )
    }

    private companion object {
        const val TAG = "PinpointGuide"

        // The SDK takes one notification provider per process, so it outlives the activity.
        @Volatile var shared: NavNotification? = null

        // Guidance runs in the process, so it outlives an activity that Android rebuilds.
        @Volatile var running = false

        /** The stops still ahead, kept with [running]. */
        @Volatile var stops: List<NavStop> = emptyList()

        @Volatile var ownMarkers = false

        @StringRes
        fun navigatorProblem(errorCode: Int): Int = when (errorCode) {
            NavigationApi.ErrorCode.NOT_AUTHORIZED -> R.string.nav_error_not_authorized
            NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> R.string.nav_error_terms
            NavigationApi.ErrorCode.NETWORK_ERROR -> R.string.nav_error_network
            NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> R.string.nav_error_location_permission
            else -> R.string.nav_error_unknown
        }

        @StringRes
        fun routeProblem(status: Navigator.RouteStatus): Int = when (status) {
            Navigator.RouteStatus.NO_ROUTE_FOUND -> R.string.nav_error_no_route
            Navigator.RouteStatus.NETWORK_ERROR -> R.string.nav_error_network
            Navigator.RouteStatus.LOCATION_DISABLED -> R.string.nav_error_location_off
            Navigator.RouteStatus.LOCATION_UNKNOWN -> R.string.nav_error_location_unknown
            Navigator.RouteStatus.QUOTA_CHECK_FAILED -> R.string.nav_error_not_authorized
            Navigator.RouteStatus.ROUTE_CANCELED -> R.string.nav_error_cancelled
            else -> R.string.nav_error_route
        }
    }
}
