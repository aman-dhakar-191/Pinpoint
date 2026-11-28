package io.github.amandhakar.pinpoint

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.NavigationView
import io.github.amandhakar.pinpoint.live.ActiveLive
import io.github.amandhakar.pinpoint.live.LiveCloud
import io.github.amandhakar.pinpoint.live.LiveMode
import io.github.amandhakar.pinpoint.live.LiveSession
import io.github.amandhakar.pinpoint.live.LiveShareService
import io.github.amandhakar.pinpoint.live.LiveStore
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RerouteThrottle
import io.github.amandhakar.pinpoint.live.ShareCode
import io.github.amandhakar.pinpoint.live.distanceMeters
import io.github.amandhakar.pinpoint.live.midpoint
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.LocationFinder
import io.github.amandhakar.pinpoint.location.locationAccess
import io.github.amandhakar.pinpoint.location.mustUseSettings
import io.github.amandhakar.pinpoint.nav.Guide
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.PlaceSearch
import io.github.amandhakar.pinpoint.places.RecentPlaces
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.SavedPlaces
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.ui.asPin
import io.github.amandhakar.pinpoint.ui.LiveActions
import io.github.amandhakar.pinpoint.ui.LiveDialog
import io.github.amandhakar.pinpoint.ui.LiveUi
import io.github.amandhakar.pinpoint.ui.MapActions
import io.github.amandhakar.pinpoint.ui.MapOverlay
import io.github.amandhakar.pinpoint.ui.NavPhase
import io.github.amandhakar.pinpoint.ui.PinpointMap
import io.github.amandhakar.pinpoint.ui.PinpointState
import io.github.amandhakar.pinpoint.ui.PinpointTheme
import java.util.Date

class MainActivity : AppCompatActivity(), MapActions, LiveActions, Guide.Listener {
    private lateinit var navigationView: NavigationView
    private lateinit var map: PinpointMap
    private lateinit var guide: Guide
    private lateinit var finder: LocationFinder
    private lateinit var search: PlaceSearch
    private lateinit var recent: RecentPlaces
    private lateinit var saved: SavedPlaces
    private val state = PinpointState()
    private val prefs by lazy { getSharedPreferences("pinpoint", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var centredOnMe = false

    private val locationRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshLocation()
        }
    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // The map is a plain Android view under the Compose overlay, as the Navigation SDK
        // expects, so its turn-by-turn header and footer lay out at full size.
        navigationView = NavigationView(this)
        navigationView.onCreate(savedInstanceState)
        val overlay = ComposeView(this).apply {
            setContent {
                PinpointTheme {
                    MapOverlay(state, BuildConfig.HAS_MAPS_KEY, this@MainActivity, this@MainActivity)
                }
            }
        }
        val root = FrameLayout(this).apply {
            addView(navigationView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)

        map = PinpointMap(navigationView)
        map.onLongPress = { dropPin(it, name = null) }
        map.onPlaceTap = { position, name -> dropPin(position, name) }
        guide = Guide(this, this)
        finder = LocationFinder(this)
        search = PlaceSearch(this)
        recent = RecentPlaces(this)
        state.recentPlaces = recent.load()
        saved = SavedPlaces(this)
        state.savedPlaces = saved.load()
        state.travelMode = TravelMode.of(prefs.getString(KEY_TRAVEL_MODE, null))
        guide.travelMode = state.travelMode
        state.liveAvailable = LiveCloud.available
        state.savedName = LiveStore.savedName(this)

        refreshLocation()
        // Ask once on first launch. After that the card's button asks.
        if (state.access == LocationAccess.NONE && !askedForLocation()) requestLocation()

        if (LiveCloud.available) {
            LiveShareService.onStopped = ::onSharingStopped
            LiveStore.load(this)?.let { beginLive(it) }
            if (savedInstanceState == null) handleJoinLink(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleJoinLink(intent)
    }

    // --- Location ---------------------------------------------------------------------------

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun askedForLocation() = prefs.getBoolean(KEY_ASKED_LOCATION, false)

    private fun refreshLocation() {
        val access = locationAccess(
            fineGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            coarseGranted = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
        )
        state.access = access
        state.locationOn = finder.isLocationOn()
        state.mustUseSettings = mustUseSettings(
            access = access,
            askedBefore = askedForLocation(),
            showRationale = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION),
        )
        map.showMyLocation(access != LocationAccess.NONE)
        if (access != LocationAccess.NONE && state.locationOn && !centredOnMe) {
            centredOnMe = true
            finder.lastKnown()?.let { map.moveTo(it.toLatLng(), MY_LOCATION_ZOOM) }
            finder.current { fresh ->
                if (fresh != null && state.phase == NavPhase.IDLE && state.pin == null) map.moveTo(fresh.toLatLng(), MY_LOCATION_ZOOM)
            }
        }
        updatePinDistance()
    }

    /** Where this phone is, as far as is known right now. */
    private fun myPoint(): Point? =
        if (state.access == LocationAccess.NONE) null else finder.lastKnown()?.let { Point(it.latitude, it.longitude) }

    override fun requestLocation() {
        if (state.mustUseSettings) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
            return
        }
        prefs.edit().putBoolean(KEY_ASKED_LOCATION, true).apply()
        locationRequest.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    override fun openLocationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
    }

    override fun hideLocationCard() {
        state.locationCardHidden = true
    }

    override fun recenter() {
        when {
            state.access == LocationAccess.NONE -> {
                state.locationCardHidden = false
                requestLocation()
            }
            !state.locationOn -> {
                state.locationCardHidden = false
                state.say(R.string.location_off_title)
            }
            else -> {
                val known = finder.lastKnown()
                if (known != null) map.moveTo(known.toLatLng(), MY_LOCATION_ZOOM)
                finder.current { fresh ->
                    when {
                        fresh != null -> map.moveTo(fresh.toLatLng(), MY_LOCATION_ZOOM)
                        known == null -> state.say(R.string.no_location_yet)
                    }
                }
            }
        }
    }

    override fun overlayInsets(top: Int, bottom: Int) {
        if (state.phase == NavPhase.GUIDING) map.setPadding(0, 0, 0, 0) else map.setPadding(0, top, 0, bottom)
    }

    // --- Pin, search and navigation ---------------------------------------------------------

    private fun dropPin(position: LatLng, name: String?, address: String? = null) {
        if (state.phase != NavPhase.IDLE) return
        state.pin = position
        state.pinName = name
        state.pinAddress = address
        state.droppedAPin = true
        map.setPin(position)
        updatePinDistance()
        if (address == null) {
            search.describe(Point(position.latitude, position.longitude)) { place ->
                if (place == null || state.pin != position) return@describe
                if (state.pinName == null) {
                    state.pinName = place.name.takeIf { it.isNotBlank() }
                    state.pinAddress = place.address
                } else {
                    state.pinAddress = place.address ?: place.name.takeIf { it != state.pinName }
                }
            }
        }
    }

    private fun updatePinDistance() {
        val pin = state.pin ?: return
        state.pinDistance = myPoint()?.let { distanceMeters(it, Point(pin.latitude, pin.longitude)) }
    }

    override fun clearPin() {
        if (state.phase == NavPhase.ROUTING) return
        state.pin = null
        state.pinName = null
        state.pinAddress = null
        state.pinDistance = null
        map.setPin(null)
    }

    override fun openSearch() {
        if (state.phase != NavPhase.IDLE) return
        state.recentPlaces = recent.load()
        state.searchQuery = ""
        state.searchResults = emptyList()
        state.searchProblem = null
        state.searching = true
    }

    override fun closeSearch() {
        handler.removeCallbacks(runSearch)
        state.searching = false
        state.searchBusy = false
        state.choosingFor = null
    }

    private val runSearch = Runnable {
        val query = state.searchQuery.trim()
        search.search(query, myPoint()) { results ->
            if (state.searchQuery.trim() != query) return@search
            state.searchBusy = false
            if (results == null) {
                state.searchProblem = R.string.search_failed
            } else {
                state.searchResults = results
            }
        }
    }

    override fun searchChanged(query: String) {
        state.searchQuery = query
        state.searchProblem = null
        handler.removeCallbacks(runSearch)
        if (query.trim().length < 2) {
            state.searchResults = emptyList()
            state.searchBusy = false
            return
        }
        state.searchBusy = true
        handler.postDelayed(runSearch, SEARCH_DELAY_MS)
    }

    override fun pickPlace(place: Place) {
        state.searchBusy = true
        search.resolve(place) { found ->
            state.searchBusy = false
            if (found?.point == null) {
                state.searchProblem = R.string.search_failed
                return@resolve
            }
            val point = found.point
            state.choosingFor?.let { kind ->
                state.savedPlaces = saved.store(Saved.save(state.savedPlaces, kind, found.name, found))
                state.say(if (kind == SavedKind.HOME) R.string.saved_home_done else R.string.saved_work_done)
            }
            closeSearch()
            val position = LatLng(point.lat, point.lng)
            dropPin(position, found.name, found.address)
            map.moveTo(position, MY_LOCATION_ZOOM)
        }
    }

    // --- Saved places and travel mode ------------------------------------------------------

    override fun savePin(kind: SavedKind, label: String) {
        val pin = state.pin ?: return
        val place = Place(state.pinName ?: getString(R.string.dropped_pin), state.pinAddress, Point(pin.latitude, pin.longitude))
        val before = Saved.at(state.savedPlaces, place.point!!)
        // Saving a saved place under another kind moves it rather than keeping both.
        val others = if (before != null && before.kind != kind) Saved.remove(state.savedPlaces, before.id) else state.savedPlaces
        state.savedPlaces = saved.store(Saved.save(others, kind, label, place))
        state.say(
            when (kind) {
                SavedKind.HOME -> R.string.saved_home_done
                SavedKind.WORK -> R.string.saved_work_done
                SavedKind.OTHER -> R.string.saved_done
            },
        )
    }

    override fun removeSaved(saved: SavedPlace) {
        state.savedPlaces = this.saved.store(Saved.remove(state.savedPlaces, saved.id))
        state.say(R.string.saved_removed)
    }

    override fun renameSaved(saved: SavedPlace, label: String) {
        state.savedPlaces = this.saved.store(Saved.rename(state.savedPlaces, saved.id, label))
    }

    override fun chooseSavedPlace(kind: SavedKind) {
        if (!state.searching) openSearch()
        state.choosingFor = kind
        state.searchQuery = ""
        state.searchResults = emptyList()
    }

    override fun goToSaved(saved: SavedPlace) {
        val title = when (saved.kind) {
            SavedKind.HOME -> getString(R.string.saved_home)
            SavedKind.WORK -> getString(R.string.saved_work)
            SavedKind.OTHER -> saved.label
        }
        val pin = saved.asPin(title)
        closeSearch()
        val position = LatLng(saved.point.lat, saved.point.lng)
        dropPin(position, pin.name, pin.address)
        map.moveTo(position, MY_LOCATION_ZOOM)
        startNavigation()
    }

    override fun chooseTravelMode(mode: TravelMode) {
        state.travelMode = mode
        guide.travelMode = mode
        prefs.edit().putString(KEY_TRAVEL_MODE, mode.key).apply()
    }

    override fun clearRecentPlaces() {
        recent.clear()
        state.recentPlaces = emptyList()
    }

    /** Checks what navigation needs. Says what's missing and returns false if anything is. */
    private fun readyToNavigate(): Boolean {
        when {
            state.access != LocationAccess.PRECISE -> {
                state.say(R.string.nav_needs_precise)
                state.locationCardHidden = false
                requestLocation()
                return false
            }
            !state.locationOn -> {
                state.say(R.string.nav_error_location_off)
                state.locationCardHidden = false
                return false
            }
        }
        askForNotificationsOnce()
        return true
    }

    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(Manifest.permission.POST_NOTIFICATIONS) &&
            !prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)
        ) {
            prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun startNavigation() {
        val pin = state.pin ?: return
        if (!readyToNavigate()) return
        // The turn-by-turn notification needs notifications allowed.
        askForNotificationsOnce()
        val name = state.pinName ?: getString(R.string.dropped_pin)
        if (state.pinName != null) {
            state.recentPlaces = recent.add(Place(name, state.pinAddress, Point(pin.latitude, pin.longitude)))
        }
        state.phase = NavPhase.ROUTING
        guide.navigateTo(pin, name)
    }

    override fun endNavigation() = guide.stop()

    override fun onRouteFound() = Unit

    override fun onGuidanceStarted() {
        state.phase = NavPhase.GUIDING
        map.setPin(null) // The Navigation SDK draws its own destination marker.
        map.setMeetPoint(null)
        map.setPadding(0, 0, 0, 0)
        map.enterGuidance()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onGuidanceEnded(arrived: Boolean) {
        val wasLive = state.liveNavigation
        state.liveNavigation = false
        throttle.reset()
        state.phase = NavPhase.IDLE
        clearPin()
        map.leaveGuidance()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        state.say(
            when {
                wasLive && arrived -> R.string.live_met
                arrived -> R.string.arrived
                else -> R.string.navigation_ended
            },
        )
        updateLiveTarget()
    }

    override fun onArrived() {
        if (!state.liveNavigation) {
            guide.stop(arrived = true)
            return
        }
        // The friend or the meeting point may have moved on since the last update.
        val me = myPoint()
        val friend = friendPoint
        val target = liveTarget
        if (me != null && friend != null && target != null && distanceMeters(me, friend) >= MET_METERS && !throttle.capReached) {
            throttle.rerouted(target, System.currentTimeMillis())
            guide.retarget(target.toLatLng(), liveTitle())
        } else {
            guide.stop(arrived = true)
        }
    }

    override fun onProblem(message: Int) {
        state.phase = if (guide.isGuiding) NavPhase.GUIDING else NavPhase.IDLE
        if (!guide.isGuiding) {
            state.liveNavigation = false
            throttle.reset()
        }
        state.say(message)
    }

    // --- Live locations: friend mode and meet in the middle ---------------------------------

    private var unwatch: (() -> Unit)? = null
    private val throttle = RerouteThrottle()
    private var friendPoint: Point? = null
    private var liveTarget: Point? = null
    private var capNoticeShown = false
    private val liveExpiry = Runnable { endLive(R.string.live_expired) }

    private fun handleJoinLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW || data.scheme != "pinpoint") return
        val code = ShareCode.normalize(data.toString()) ?: return
        if (!LiveCloud.available || state.live?.code == code) return
        state.liveProblem = null
        state.liveDialog = LiveDialog.Join(ShareCode.pretty(code))
    }

    override fun openLive() {
        state.liveProblem = null
        state.liveDialog = LiveDialog.Menu
    }

    override fun chooseLive(dialog: LiveDialog) {
        state.liveProblem = null
        state.liveDialog = dialog
    }

    override fun closeLiveDialog() {
        if (state.liveBusy) return
        state.liveDialog = null
        state.liveProblem = null
    }

    /** Checks what sharing needs. Closes the dialog and says what's missing if anything is. */
    private fun readyToShare(): Boolean {
        if (state.access == LocationAccess.NONE) {
            state.liveDialog = null
            state.say(R.string.live_needs_location)
            state.locationCardHidden = false
            requestLocation()
            return false
        }
        if (!state.locationOn) {
            state.liveDialog = null
            state.say(R.string.live_needs_location_on)
            state.locationCardHidden = false
            return false
        }
        askForNotificationsOnce()
        return true
    }

    override fun startSharing(mode: LiveMode, minutes: Int, name: String) {
        if (!readyToShare()) return
        rememberName(name)
        state.liveBusy = true
        state.liveProblem = null
        val code = ShareCode.generate()
        val expiresAt = System.currentTimeMillis() + minutes * 60_000L
        LiveCloud.create(code, mode, expiresAt) { uid, problem ->
            state.liveBusy = false
            if (uid == null) {
                state.liveProblem = when (problem) {
                    LiveCloud.CreateProblem.SIGN_IN -> R.string.live_error_sign_in
                    LiveCloud.CreateProblem.DENIED -> R.string.live_error_denied
                    else -> R.string.live_error_create
                }
                return@create
            }
            state.liveDialog = null
            val live = ActiveLive(code, mode, expiresAt, isOwner = true, sharing = true, name = name)
            LiveStore.save(this, live)
            LiveShareService.start(this)
            beginLive(live)
            shareCode()
        }
    }

    override fun join(code: String) {
        val clean = ShareCode.normalize(code)
        if (clean == null) {
            state.liveProblem = R.string.live_bad_code
            return
        }
        state.liveBusy = true
        state.liveProblem = null
        LiveCloud.fetch(clean) { session ->
            state.liveBusy = false
            val uid = LiveCloud.currentUid()
            when {
                session == null || session.expiresAt <= System.currentTimeMillis() ->
                    state.liveProblem = R.string.live_not_found
                session.owner == uid -> state.liveProblem = R.string.live_own_code
                session.mode == LiveMode.FOLLOW -> {
                    state.liveDialog = null
                    val live = ActiveLive(clean, LiveMode.FOLLOW, session.expiresAt, isOwner = false, sharing = false, name = state.savedName)
                    LiveStore.save(this, live)
                    beginLive(live)
                }
                else -> {
                    // Meeting shares your location too, so it needs your yes first.
                    val owner = session.members.firstOrNull { it.uid == session.owner }?.name?.takeIf { it.isNotBlank() }
                    state.liveDialog = LiveDialog.ConsentMeet(clean, owner ?: getString(R.string.your_friend), session.expiresAt)
                }
            }
        }
    }

    override fun acceptMeet(name: String) {
        val dialog = state.liveDialog as? LiveDialog.ConsentMeet ?: return
        if (!readyToShare()) return
        rememberName(name)
        state.liveDialog = null
        val live = ActiveLive(dialog.code, LiveMode.MEET, dialog.expiresAt, isOwner = false, sharing = true, name = name)
        LiveStore.save(this, live)
        LiveShareService.start(this)
        beginLive(live)
    }

    private fun rememberName(name: String) {
        state.savedName = name
        LiveStore.saveName(this, name)
    }

    override fun shareCode() {
        val live = state.live ?: return
        val until = DateFormat.getTimeFormat(this).format(Date(live.expiresAt))
        val text = getString(
            if (live.mode == LiveMode.FOLLOW) R.string.live_share_text_follow else R.string.live_share_text_meet,
            until,
            live.code,
            ShareCode.pretty(live.code),
        )
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.live_share_chooser))) }
    }

    private fun beginLive(live: ActiveLive) {
        unwatch?.invoke()
        state.live = LiveUi(live.code, live.mode, live.isOwner, live.sharing, live.expiresAt)
        handler.removeCallbacks(liveExpiry)
        handler.postDelayed(liveExpiry, (live.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
        unwatch = LiveCloud.watch(live.code, onChange = ::onLiveChange, onDenied = { endLive(R.string.live_ended) })
    }

    private fun onLiveChange(session: LiveSession?) {
        val current = state.live ?: return
        if (session == null) {
            endLive(if (current.isOwner) R.string.live_sharing_stopped else R.string.live_ended)
            return
        }
        val uid = LiveCloud.currentUid()
        val friend = session.members.filter { it.uid != uid }.maxByOrNull { it.updatedAt }
        friendPoint = friend?.point
        state.live = current.copy(
            friendName = friend?.let { it.name.ifBlank { getString(R.string.your_friend) } },
            friendUpdatedAt = friend?.updatedAt,
        )
        map.setFriend(friend?.point?.toLatLng(), friend?.name)
        updateLiveTarget()
    }

    /** Works out where to go (your friend, or the point halfway) and moves the route if needed. */
    private fun updateLiveTarget() {
        val live = state.live ?: return
        val friend = friendPoint
        val me = myPoint()
        val target = when {
            friend == null -> null
            live.mode == LiveMode.FOLLOW -> if (live.isOwner) null else friend
            else -> me?.let { midpoint(it, friend) }
        }
        liveTarget = target
        map.setMeetPoint(if (live.mode == LiveMode.MEET && !state.liveNavigation) target?.toLatLng() else null)
        if (!state.liveNavigation || state.phase != NavPhase.GUIDING || target == null) return

        if (me != null && friend != null && distanceMeters(me, friend) < MET_METERS) {
            guide.stop(arrived = true)
            return
        }
        val now = System.currentTimeMillis()
        if (throttle.shouldReroute(target, now)) {
            throttle.rerouted(target, now)
            guide.retarget(target.toLatLng(), liveTitle())
        } else if (throttle.capReached && !capNoticeShown) {
            capNoticeShown = true
            state.say(R.string.live_cap_reached)
        }
    }

    private fun liveTitle(): String {
        val live = state.live
        return if (live?.mode == LiveMode.MEET) getString(R.string.meeting_point)
        else live?.friendName ?: getString(R.string.your_friend)
    }

    override fun navigateLive() {
        val target = liveTarget
        if (target == null) {
            state.say(R.string.live_no_target)
            return
        }
        if (state.phase != NavPhase.IDLE || !readyToNavigate()) return
        clearPin()
        state.liveNavigation = true
        capNoticeShown = false
        throttle.started(target, System.currentTimeMillis())
        state.phase = NavPhase.ROUTING
        guide.navigateTo(target.toLatLng(), liveTitle())
    }

    override fun stopLive() {
        val live = state.live ?: return
        endLive(if (live.sharing) R.string.live_you_stopped else R.string.live_you_left)
    }

    /** Sharing stopped from the notification, ran out, or failed. */
    private fun onSharingStopped() {
        if (state.live?.sharing == true) endLive(R.string.live_sharing_stopped, stopService = false)
    }

    private fun endLive(@StringRes message: Int?, stopService: Boolean = true) {
        unwatch?.invoke()
        unwatch = null
        handler.removeCallbacks(liveExpiry)
        val live = state.live
        if (state.liveNavigation && guide.isGuiding) guide.stop()
        state.liveNavigation = false
        throttle.reset()
        friendPoint = null
        liveTarget = null
        map.setFriend(null, null)
        map.setMeetPoint(null)
        state.live = null
        if (live != null && live.sharing && stopService) LiveShareService.stop(live.code, live.isOwner)
        LiveStore.clear(this)
        if (live != null && message != null) state.say(message)
    }

    // --- NavigationView lifecycle -----------------------------------------------------------

    override fun onStart() {
        super.onStart()
        navigationView.onStart()
    }

    override fun onResume() {
        super.onResume()
        navigationView.onResume()
        refreshLocation() // They may have changed the permission or location in Settings.
        // Sharing you started is still on, but Android stopped it while Pinpoint was closed.
        val live = state.live
        if (live != null && live.sharing && !LiveShareService.isRunning) LiveShareService.start(this)
    }

    override fun onPause() {
        navigationView.onPause()
        super.onPause()
    }

    override fun onStop() {
        navigationView.onStop()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        navigationView.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        navigationView.onConfigurationChanged(newConfig)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        navigationView.onTrimMemory(level)
    }

    override fun onDestroy() {
        unwatch?.invoke()
        unwatch = null
        handler.removeCallbacksAndMessages(null)
        if (LiveShareService.onStopped == ::onSharingStopped) LiveShareService.onStopped = null
        navigationView.onDestroy()
        if (isFinishing) guide.release()
        super.onDestroy()
    }

    private companion object {
        const val KEY_ASKED_LOCATION = "asked_location"
        const val KEY_TRAVEL_MODE = "travel_mode"
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        const val MY_LOCATION_ZOOM = 16f
        const val SEARCH_DELAY_MS = 350L

        /** Closer than this to your friend counts as having met. */
        const val MET_METERS = 150.0

        fun Location.toLatLng() = LatLng(latitude, longitude)
        fun Point.toLatLng() = LatLng(lat, lng)
    }
}
