package io.github.amandhakar.pinpoint

import android.Manifest
import android.app.PictureInPictureParams
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.HapticFeedbackConstants
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.Insets
import com.google.android.libraries.navigation.ForceNightMode
import com.google.android.libraries.navigation.StylingOptions
import io.github.amandhakar.pinpoint.ui.Brand
import io.github.amandhakar.pinpoint.ui.STALE_MS
import org.json.JSONArray
import org.json.JSONObject
import android.util.Rational
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import io.github.amandhakar.pinpoint.nav.NavActionReceiver
import io.github.amandhakar.pinpoint.nav.NavInfoService
import io.github.amandhakar.pinpoint.nav.TurnKind
import io.github.amandhakar.pinpoint.ui.NavTurnUi
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.text.format.DateFormat
import android.view.ViewGroup
import android.view.WindowManager
import android.speech.tts.TextToSpeech
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.CustomControlPosition
import com.google.android.libraries.navigation.NavigationView
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.amandhakar.pinpoint.live.ActiveLive
import io.github.amandhakar.pinpoint.live.GroupWatch
import io.github.amandhakar.pinpoint.live.LiveCloud
import io.github.amandhakar.pinpoint.live.LiveGoal
import io.github.amandhakar.pinpoint.live.LiveMode
import io.github.amandhakar.pinpoint.live.LiveSession
import io.github.amandhakar.pinpoint.live.DailyQuota
import io.github.amandhakar.pinpoint.live.Meetup
import io.github.amandhakar.pinpoint.live.MeetupRoutes
import io.github.amandhakar.pinpoint.live.PlanRoute
import io.github.amandhakar.pinpoint.live.Spot
import io.github.amandhakar.pinpoint.live.SpotKind
import io.github.amandhakar.pinpoint.live.LiveShareService
import io.github.amandhakar.pinpoint.live.LiveStore
import io.github.amandhakar.pinpoint.live.Plan
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RerouteThrottle
import io.github.amandhakar.pinpoint.live.RouteLine
import io.github.amandhakar.pinpoint.live.ShareCode
import io.github.amandhakar.pinpoint.live.DirectSms
import io.github.amandhakar.pinpoint.live.SosAcks
import io.github.amandhakar.pinpoint.live.SosContact
import io.github.amandhakar.pinpoint.live.SosLogic
import io.github.amandhakar.pinpoint.live.distanceMeters
import io.github.amandhakar.pinpoint.live.centroid
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.LocationFinder
import io.github.amandhakar.pinpoint.location.locationAccess
import io.github.amandhakar.pinpoint.location.mustUseSettings
import io.github.amandhakar.pinpoint.nav.Guide
import io.github.amandhakar.pinpoint.nav.NavStop
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.LandmarkFinder
import io.github.amandhakar.pinpoint.places.MapLink
import io.github.amandhakar.pinpoint.places.OwnLandmark
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.PlaceSearch
import io.github.amandhakar.pinpoint.places.PlaceDetailsFinder
import io.github.amandhakar.pinpoint.places.PlacePhoto
import io.github.amandhakar.pinpoint.places.RecentPlaces
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.SavedPlaces
import io.github.amandhakar.pinpoint.places.RouteTimes
import io.github.amandhakar.pinpoint.places.StopKind
import io.github.amandhakar.pinpoint.places.StopOption
import io.github.amandhakar.pinpoint.places.StopPlan
import io.github.amandhakar.pinpoint.places.StopPlans
import io.github.amandhakar.pinpoint.places.MAX_STOPS
import io.github.amandhakar.pinpoint.ui.StopCard
import io.github.amandhakar.pinpoint.ui.StopSheetUi
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.ui.asPin
import io.github.amandhakar.pinpoint.ui.DriverUi
import io.github.amandhakar.pinpoint.ui.LandmarkDraft
import io.github.amandhakar.pinpoint.ui.Friend
import io.github.amandhakar.pinpoint.ui.LiveActions
import io.github.amandhakar.pinpoint.ui.LiveDialog
import io.github.amandhakar.pinpoint.ui.LiveUi
import io.github.amandhakar.pinpoint.ui.MapActions
import io.github.amandhakar.pinpoint.ui.MapFriend
import io.github.amandhakar.pinpoint.ui.MapMark
import io.github.amandhakar.pinpoint.ui.MapRoute
import io.github.amandhakar.pinpoint.ui.FriendColors
import io.github.amandhakar.pinpoint.ui.MeetupRoute
import io.github.amandhakar.pinpoint.ui.MapStop
import io.github.amandhakar.pinpoint.ui.MeetupActions
import io.github.amandhakar.pinpoint.ui.MeetupPerson
import io.github.amandhakar.pinpoint.ui.MeetupPick
import io.github.amandhakar.pinpoint.ui.Regroup
import io.github.amandhakar.pinpoint.ui.SpotUi
import io.github.amandhakar.pinpoint.ui.StopUi
import io.github.amandhakar.pinpoint.ui.MapOverlay
import io.github.amandhakar.pinpoint.ui.NavAddStop
import io.github.amandhakar.pinpoint.ui.NavControls
import io.github.amandhakar.pinpoint.ui.NavStopUi
import io.github.amandhakar.pinpoint.ui.StopPreviewUi
import io.github.amandhakar.pinpoint.ui.END_UNDO_MS
import io.github.amandhakar.pinpoint.ui.NavPhase
import io.github.amandhakar.pinpoint.ui.PinpointMap
import io.github.amandhakar.pinpoint.ui.PinpointState
import io.github.amandhakar.pinpoint.ui.RoutePreview
import io.github.amandhakar.pinpoint.ui.RouteStart
import io.github.amandhakar.pinpoint.ui.PinpointTheme
import java.time.Instant
import java.time.LocalTime
import java.util.Date
import java.util.Locale
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), MapActions, LiveActions, MeetupActions, Guide.Listener {
    private lateinit var navigationView: NavigationView
    private lateinit var map: PinpointMap
    private lateinit var guide: Guide
    private lateinit var finder: LocationFinder
    private lateinit var search: PlaceSearch
    private lateinit var placeDetails: PlaceDetailsFinder
    private lateinit var recent: RecentPlaces
    private lateinit var saved: SavedPlaces
    private val state = PinpointState()
    private val prefs by lazy { getSharedPreferences("pinpoint", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    /** A fresh fix has been shown since this screen opened. */
    private var centredOnMe = false
    private var centringTries = 0
    private val retryCentring = Runnable { centreOnMe() }
    /** Holds the map, so it can sit inside the system bars while guiding and under them otherwise. */
    private lateinit var mapHolder: FrameLayout
    private var barInsets = Insets.NONE

    private val locationRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshLocation()
        }
    private val notificationRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshNotifications() }
    private val smsRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> state.sosSmsAllowed = allowed }
    private val contactPick =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) onSosContactPicked(result.data?.data)
        }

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
                    MapOverlay(state, BuildConfig.HAS_MAPS_KEY, this@MainActivity, this@MainActivity, this@MainActivity)
                }
            }
        }
        val full = { FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
        mapHolder = FrameLayout(this).apply { addView(navigationView, full()) }
        val root = FrameLayout(this).apply {
            addView(mapHolder, full())
            addView(overlay, full())
        }
        // The map and the Compose screen both draw edge to edge. Compose gets the insets and keeps
        // its own controls clear; the map only moves inside the bars while the SDK's UI is up.
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            barInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            padMap()
            ViewCompat.dispatchApplyWindowInsets(overlay, insets)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)

        map = PinpointMap(navigationView)
        map.onLongPress = { position ->
            navigationView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            val pick = state.meetupPick
            when {
                state.driverMarking -> pickLandmarkSpot(Point(position.latitude, position.longitude), null)
                pick != null && pick.onMap -> addMeetupPerson(pick.name, null, Point(position.latitude, position.longitude))
                else -> dropPin(position, name = null)
            }
        }
        map.onPlaceTap = { position, name, placeId ->
            val pick = state.meetupPick
            when {
                state.driverMarking -> pickLandmarkSpot(Point(position.latitude, position.longitude), name)
                pick != null && pick.onMap -> addMeetupPerson(pick.name, name, Point(position.latitude, position.longitude))
                else -> dropPin(position, name, placeId = placeId)
            }
        }
        applyNightMode(resources.configuration)
        guide = Guide(this, this)
        state.navMuted = prefs.getBoolean(KEY_NAV_MUTED, false)
        guide.muted = state.navMuted
        NavInfoService.listen(turnListener)
        NavActionReceiver.onAction = navAction
        showTurn(NavInfoService.latest)
        // Guidance started before Android rebuilt this screen is still running: pick it up.
        guide.resume()
        finder = LocationFinder(this)
        search = PlaceSearch(this)
        placeDetails = PlaceDetailsFinder(this, search)
        recent = RecentPlaces(this)
        state.recentPlaces = recent.load()
        saved = SavedPlaces(this)
        state.savedPlaces = saved.load()
        state.travelMode = TravelMode.of(prefs.getString(KEY_TRAVEL_MODE, null))
        state.driverLang = DriverLang.of(prefs.getString(KEY_DRIVER_LANG, null))
        guide.travelMode = state.travelMode
        state.meetupSpotsOn = prefs.getBoolean(KEY_MEETUP_SPOTS, true)
        state.meetupRoutesOn = prefs.getBoolean(KEY_MEETUP_ROUTES, true)
        state.meetupExactTwoWheeler = prefs.getBoolean(KEY_EXACT_TWO_WHEELER, false)
        updateMeetupUsage()
        state.liveAvailable = LiveCloud.available
        state.sosOn = prefs.getBoolean(KEY_SOS_ON, false)
        state.sosContacts = SosLogic.decode(prefs.getString(KEY_SOS_CONTACTS, null))
        state.sosDirectSms = DirectSms.AVAILABLE
        refreshSosChecks()
        state.savedName = LiveStore.savedName(this)

        state.showHint = prefs.getBoolean(KEY_SHOW_HINT, true)
        loadMeetupPeople()

        // Open where you were last time, not on all of India, until a fix arrives.
        lastSeen()?.let { map.moveTo(it, MY_LOCATION_ZOOM) }

        // The location card explains why before anything is asked.
        refreshLocation()

        if (LiveCloud.available) {
            LiveShareService.onStopped = ::onSharingStopped
            LiveStore.load(this)?.let { beginLive(it) }
            if (savedInstanceState == null) {
                handleJoinLink(intent)
                handleEndGroup(intent)
            }
        }
        // Navigation an agent got ready, from its notification. Give the map and location a moment first.
        // The same for a map link another app opened Pinpoint with.
        if (savedInstanceState == null) {
            handler.postDelayed({
                handleAgentNavigate(intent)
                handleMapLink(intent)
            }, AGENT_NAV_DELAY_MS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleJoinLink(intent)
        handleEndGroup(intent)
        handleAgentNavigate(intent)
        handleMapLink(intent)
    }

    /**
     * A geo: or Google Maps link another app opened Pinpoint with, such as a calendar event's
     * location. The place opens on the map with its pin card, ready to navigate; nothing starts by
     * itself. An address with no spot is searched, and the best match opens.
     */
    private fun handleMapLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        if (scheme != "geo" && scheme != "https" && scheme != "http") return
        val link = data.toString()
        intent.action = null // Don't open it again after a rotation or a return to the app.
        if (MapLink.isShort(link)) {
            state.say(R.string.map_link_opening)
            expandShortLink(link) { full -> showMapLink(full) }
            return
        }
        showMapLink(link)
    }

    private fun showMapLink(link: String?) {
        val target = link?.let(MapLink::parse)
        if (target == null || target.isEmpty) {
            state.say(R.string.map_link_unknown)
            return
        }
        if (state.phase != NavPhase.IDLE) {
            pendingMapLink = link
            state.say(R.string.map_link_after_trip)
            return
        }
        closeSearch()
        val point = target.point
        if (point != null) {
            val position = LatLng(point.lat, point.lng)
            dropPin(position, target.label ?: target.query)
            map.moveTo(position, MY_LOCATION_ZOOM)
            return
        }
        val query = target.query ?: return
        // As if it were typed into search: the best match opens; if there's none, the search stays open.
        openSearch()
        state.searchQuery = query
        state.searchBusy = true
        search.search(query, myPoint()) { results ->
            if (state.searchQuery != query) return@search
            state.searchBusy = false
            val first = results?.firstOrNull()
            when {
                results == null -> state.searchProblem = R.string.search_failed
                first == null -> state.searchResults = emptyList()
                else -> {
                    state.searchResults = results
                    pickPlace(first)
                }
            }
        }
    }

    /** A link that arrived while navigating, opened when the trip is over. */
    private var pendingMapLink: String? = null

    private fun openPendingLink() {
        val link = pendingMapLink ?: return
        pendingMapLink = null
        showMapLink(link)
    }

    /** Follows a maps.app.goo.gl short link's redirects (without opening anything) to the full map link. */
    private fun expandShortLink(link: String, onDone: (String?) -> Unit) {
        Thread {
            val full = runCatching {
                var url = link
                repeat(5) {
                    if (!MapLink.isShort(url) && MapLink.parse(url) != null) return@runCatching url
                    val connection = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 8_000
                        readTimeout = 8_000
                    }
                    try {
                        val next = connection.getHeaderField("Location") ?: return@runCatching null
                        url = java.net.URL(java.net.URL(url), next).toString()
                    } finally {
                        connection.disconnect()
                    }
                }
                url.takeIf { MapLink.parse(it) != null }
            }.getOrNull()
            handler.post { onDone(full) }
        }.start()
    }

    /** Starts navigation that an agent got ready (see agent/PinpointAgentTools.kt), once the user tapped its notification. */
    private fun handleAgentNavigate(intent: Intent?) {
        if (intent?.action != ACTION_AGENT_NAVIGATE) return
        val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
        val lng = intent.getDoubleExtra(EXTRA_LNG, Double.NaN)
        intent.action = null // Don't start it again after a rotation or a return to the app.
        if (lat.isNaN() || lng.isNaN()) return
        if (state.phase == NavPhase.ROUTING) cancelRoute() else if (state.phase != NavPhase.IDLE) guide.stop()
        closeSearch()
        chooseTravelMode(TravelMode.of(intent.getStringExtra(EXTRA_MODE)))
        val position = LatLng(lat, lng)
        dropPin(position, intent.getStringExtra(EXTRA_NAME))
        // Stops the agent asked for, shown on the card too in case guidance can't start yet.
        state.addedStops = agentStops(intent)
        map.moveTo(position, MY_LOCATION_ZOOM)
        startNavigation()
    }

    private fun agentStops(intent: Intent): List<StopOption> {
        val lats = intent.getDoubleArrayExtra(EXTRA_STOP_LATS) ?: return emptyList()
        val lngs = intent.getDoubleArrayExtra(EXTRA_STOP_LNGS) ?: return emptyList()
        val names = intent.getStringArrayExtra(EXTRA_STOP_NAMES) ?: return emptyList()
        return (0 until minOf(lats.size, lngs.size, names.size, MAX_STOPS)).map {
            StopOption(names[it], null, Point(lats[it], lngs[it]), null, null, 0, toSeconds = 0, extraSeconds = 0)
        }
    }

    override fun openAgentSettings() {
        startActivity(Intent(this, io.github.amandhakar.pinpoint.agent.AgentSettingsActivity::class.java))
    }

    // --- Tell the driver ----------------------------------------------------------------------

    private val landmarks by lazy { LandmarkFinder(this, search) }
    private var driverJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun openDriver() {
        val pin = state.pin ?: return
        val dest = Point(pin.latitude, pin.longitude)
        val saved = Saved.at(state.savedPlaces, dest)
        // A saved place's own name ("Gym") means nothing to a driver; the place's name does.
        val name = (saved?.place?.name?.takeIf { it.isNotBlank() } ?: state.pinName)?.takeIf { it.isNotBlank() }
        state.driverBig = false
        // Your own landmark shows at once, while the nearby ones are still being found.
        state.driver = DriverUi(dest = dest, destName = name, own = landmarks.own(dest))
        driverJob?.cancel()
        driverJob = lifecycleScope.launch {
            val answer = landmarks.find(dest, name, myPoint())
            val current = state.driver ?: return@launch
            if (current.dest != dest) return@launch
            val own = landmarks.own(dest) // It may have been typed or removed during the search.
            state.driver = current.copy(
                busy = false,
                options = answer.options,
                own = own,
                chosen = if (own != null || answer.options.isEmpty()) -1 else 0,
                gaps = answer.gaps,
            )
        }
    }

    override fun closeDriver() {
        driverJob?.cancel()
        state.driverMarking = false
        state.landmarkDraft = null
        state.driver = null
        state.driverBig = false
        tts?.stop()
    }

    override fun chooseLandmark(index: Int) {
        val driver = state.driver ?: return
        if (index < 0 && driver.own == null) return
        state.driver = driver.copy(chosen = index)
    }

    override fun chooseDriverLang(lang: DriverLang) {
        state.driverLang = lang
        prefs.edit().putString(KEY_DRIVER_LANG, lang.key).apply()
    }

    override fun showDriverBig(show: Boolean) {
        state.driverBig = show
        if (show) rememberTold()
    }

    override fun copyDriverLine() {
        val line = state.driver?.line(state.driverLang) ?: return
        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.driver_title), line))
        // Android 13 and later confirm a copy themselves.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.driver_copied, Toast.LENGTH_SHORT).show()
        rememberTold()
    }

    override fun speakDriverLine() {
        val line = state.driver?.line(state.driverLang) ?: return
        rememberTold()
        val lang = state.driverLang
        val speak: () -> Unit = speak@{
            val engine = tts ?: return@speak
            val locale = when (lang) {
                DriverLang.EN -> Locale.forLanguageTag("en-IN")
                DriverLang.TE -> Locale.forLanguageTag("te-IN")
                DriverLang.HI -> Locale.forLanguageTag("hi-IN")
            }
            if (engine.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
                Toast.makeText(this, R.string.driver_no_voice, Toast.LENGTH_LONG).show()
                return@speak
            }
            engine.setSpeechRate(0.9f)
            engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "driver-line")
        }
        if (tts != null && ttsReady) {
            speak()
            return
        }
        tts?.shutdown()
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) speak() else Toast.makeText(this, R.string.driver_no_voice, Toast.LENGTH_LONG).show()
        }
    }

    override fun saveOwnLandmark(text: String) {
        val driver = state.driver ?: return
        val clean = text.trim().takeIf { it.isNotEmpty() } ?: return
        landmarks.saveOwn(driver.dest, clean)
        state.driver = driver.copy(own = OwnLandmark(clean, driver.dest), chosen = -1)
    }

    override fun removeOwnLandmark() {
        val driver = state.driver ?: return
        val old = driver.own ?: return
        landmarks.removeOwn(driver.dest)
        state.driver = driver.copy(own = null, chosen = if (driver.options.isEmpty()) -1 else 0)
        state.say(R.string.landmark_removed, undo = {
            landmarks.saveOwn(driver.dest, old.text)
            state.driver?.takeIf { it.dest == driver.dest }?.let { state.driver = it.copy(own = old, chosen = -1) }
        })
    }

    override fun markLandmarkOnMap() {
        val driver = state.driver ?: return
        state.landmarkDraft = null
        state.driverMarking = true
        // The landmark is near the destination, not near you: show the area around it.
        map.moveTo(LatLng(driver.dest.lat, driver.dest.lng), LANDMARK_PICK_ZOOM)
    }

    override fun cancelMarkLandmark() {
        state.landmarkDraft = null
        state.driverMarking = false
    }

    /** A spot picked for a new landmark: ask for its name, suggesting the place's own when there is one. */
    private fun pickLandmarkSpot(point: Point, name: String?) {
        state.landmarkDraft = LandmarkDraft(point, name)
        if (name == null) {
            search.describe(point) { place ->
                val draft = state.landmarkDraft ?: return@describe
                if (draft.point == point && draft.name == null) state.landmarkDraft = draft.copy(name = place?.name?.takeIf { it.isNotBlank() })
            }
        }
    }

    override fun saveMarkedLandmark(name: String) {
        val draft = state.landmarkDraft ?: return
        val clean = name.trim().takeIf { it.isNotEmpty() } ?: return
        landmarks.addMarked(clean, draft.point)
        state.landmarkDraft = null
        state.driverMarking = false
        // Look again, so the new landmark shows with its way to the destination.
        if (state.driver != null) openDriver()
    }

    override fun removeMarkedLandmark(index: Int) {
        val driver = state.driver ?: return
        val option = driver.options.getOrNull(index) ?: return
        landmarks.removeMarked(option.landmark)
        val options = driver.options.filterIndexed { i, _ -> i != index }
        val chosen = when {
            driver.chosen == index -> if (driver.own != null || options.isEmpty()) -1 else 0
            driver.chosen > index -> driver.chosen - 1
            else -> driver.chosen
        }
        state.driver = driver.copy(options = options, chosen = chosen)
        state.say(R.string.landmark_removed, undo = {
            landmarks.addMarked(option.landmark.name, option.landmark.point)
            if (state.driver?.dest == driver.dest) openDriver()
        })
    }

    /** The landmark the user shows or says to a driver ranks first near here next time. */
    private fun rememberTold() {
        val driver = state.driver ?: return
        if (driver.chosen >= 0) driver.chosenOption?.let { landmarks.rememberPick(it) }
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
        if (!centredOnMe) centreOnMe()
        updatePinDistance()
    }

    /**
     * Moves the map to you when the screen opens. A fix can take a while, so it asks again a few
     * times, and stops as soon as you move the map yourself or pick a place.
     */
    private fun centreOnMe() {
        handler.removeCallbacks(retryCentring)
        if (state.access == LocationAccess.NONE || !finder.isLocationOn() || !free()) return
        finder.lastKnown()?.let { showMe(it.toLatLng()) }
        finder.current { fresh ->
            if (centredOnMe || !free()) return@current
            if (fresh != null) {
                centredOnMe = true
                showMe(fresh.toLatLng())
            } else if (++centringTries < CENTRING_TRIES) {
                handler.removeCallbacks(retryCentring)
                handler.postDelayed(retryCentring, CENTRING_RETRY_MS)
            }
        }
    }

    private fun free() = !map.movedByHand && state.pin == null && state.phase == NavPhase.IDLE

    private fun showMe(position: LatLng) {
        map.moveTo(position, MY_LOCATION_ZOOM)
        rememberSeen(position)
    }

    private fun rememberSeen(position: LatLng) {
        prefs.edit().putString(KEY_LAST_SEEN, "${position.latitude},${position.longitude}").apply()
    }

    private fun lastSeen(): LatLng? {
        val parts = prefs.getString(KEY_LAST_SEEN, null)?.split(",") ?: return null
        val lat = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
        val lng = parts.getOrNull(1)?.toDoubleOrNull() ?: return null
        return LatLng(lat, lng)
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

    /** While guiding, the SDK's header and footer sit inside the system bars. */
    private fun padMap() {
        if (state.phase == NavPhase.GUIDING && !state.inPip) {
            mapHolder.setPadding(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom)
        } else {
            mapHolder.setPadding(0, 0, 0, 0)
        }
    }

    /** The map and the SDK's header follow the phone's light or dark setting, in Pinpoint's orange. */
    private fun applyNightMode(config: Configuration) {
        val dark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        navigationView.setForceNightMode(if (dark) ForceNightMode.FORCE_NIGHT else ForceNightMode.FORCE_DAY)
        navigationView.setStylingOptions(
            StylingOptions()
                .primaryDayModeThemeColor(Brand.ACCENT_LIGHT)
                .secondaryDayModeThemeColor(Brand.HEADER_SECONDARY_LIGHT)
                .primaryNightModeThemeColor(Brand.HEADER_DARK)
                .secondaryNightModeThemeColor(Brand.HEADER_SECONDARY_DARK),
        )
        map.setDark(dark)
    }

    override fun overlayInsets(top: Int, bottom: Int) {
        if (state.phase == NavPhase.GUIDING) map.setPadding(0, 0, 0, 0) else map.setPadding(0, top, 0, bottom)
    }

    // --- Pin, search and navigation ---------------------------------------------------------

    private fun dropPin(position: LatLng, name: String?, address: String? = null, placeId: String? = null) {
        if (state.phase != NavPhase.IDLE) return
        state.arrived = false
        spotFromMeetup = null
        if (state.showHint) {
            state.showHint = false
            prefs.edit().putBoolean(KEY_SHOW_HINT, false).apply()
        }
        // A new destination starts from My location again.
        if (state.pin != position) clearPreview()
        // A new pin somewhere else isn't the meetup spot any more.
        if (state.meetupRouteSpot?.toLatLng() != position) clearMeetupRoutes()
        state.pin = position
        state.pinName = name
        state.pinAddress = address
        state.pinPlaceId = placeId
        state.pinDetails = null
        state.pinDetailsProblem = null
        state.pinDetailsBusy = false
        state.droppedAPin = true
        map.setPin(position)
        updatePinDistance()
        placeId?.let(::loadPinDetails)
        if (address == null) {
            search.describe(Point(position.latitude, position.longitude)) { place ->
                if (place == null || state.pin != position) return@describe
                // Google's own name and address for the place came first: keep them.
                if (state.pinDetails?.address != null) return@describe
                if (state.pinName == null) {
                    state.pinName = place.name.takeIf { it.isNotBlank() }
                    state.pinAddress = place.address
                } else {
                    state.pinAddress = place.address ?: place.name.takeIf { it != state.pinName }
                }
            }
        }
    }

    /**
     * Photos, rating, hours and more for the pinned place. Only asked when a place's card opens,
     * and once per place while the app runs (see PlaceDetailsFinder).
     */
    private fun loadPinDetails(placeId: String) {
        state.pinDetailsBusy = true
        state.pinDetailsProblem = null
        placeDetails.details(placeId) { result ->
            if (state.pinPlaceId != placeId) return@details
            state.pinDetailsBusy = false
            when (result) {
                is PlaceDetailsFinder.Result.Found -> {
                    val d = result.details
                    state.pinDetails = d.takeIf { it.hasAnything }
                    // Google's name beats a map label (which can carry a second script) or a geocoder
                    // guess. A saved place keeps the name it was saved under.
                    val pin = state.pin
                    val isSaved = pin != null && Saved.at(state.savedPlaces, Point(pin.latitude, pin.longitude)) != null
                    if (!isSaved) d.name?.let { state.pinName = it }
                    d.address?.let { state.pinAddress = it }
                }
                PlaceDetailsFinder.Result.LimitReached -> state.pinDetailsProblem = R.string.details_limit
                PlaceDetailsFinder.Result.Failed -> state.pinDetailsProblem = R.string.details_failed
                PlaceDetailsFinder.Result.Unavailable -> Unit
            }
        }
    }

    override fun retryPinDetails() {
        state.pinPlaceId?.let(::loadPinDetails)
    }

    override fun cachedPhoto(photo: PlacePhoto) = placeDetails.cachedPhoto(photo)

    override fun loadPhoto(photo: PlacePhoto, onResult: (PlaceDetailsFinder.PhotoResult) -> Unit) =
        placeDetails.photo(photo, onResult)

    private fun updatePinDistance() {
        val pin = state.pin ?: return
        state.pinDistance = myPoint()?.let { distanceMeters(it, Point(pin.latitude, pin.longitude)) }
    }

    override fun clearPin() {
        if (state.phase == NavPhase.ROUTING) return
        // Backing out of a meetup spot goes back to the planner.
        if (spotFromMeetup != null && spotFromMeetup == state.pin && state.phase == NavPhase.IDLE) openMeetup()
        spotFromMeetup = null
        state.arrived = false
        clearMeetupRoutes()
        clearPreview()
        state.pin = null
        state.pinName = null
        state.pinAddress = null
        state.pinDistance = null
        state.pinPlaceId = null
        state.pinDetails = null
        state.pinDetailsProblem = null
        state.pinDetailsBusy = false
        map.setPin(null)
    }

    override fun openSearch() {
        if (state.phase != NavPhase.IDLE) return
        state.recentPlaces = recent.load()
        state.searchQuery = ""
        state.searchResults = emptyList()
        state.searchProblem = null
        state.searchingFrom = false
        state.searching = true
    }

    override fun closeSearch() {
        handler.removeCallbacks(runSearch)
        state.searching = false
        state.searchingFrom = false
        state.searchBusy = false
        state.choosingFor = null
        // Backing out of a friend's search goes back to the planner.
        if (state.meetupPick?.onMap == false) {
            state.meetupPick = null
            state.meetupOpen = true
        }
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
        val forFrom = state.searchingFrom
        state.searchBusy = true
        search.resolve(place) { found ->
            state.searchBusy = false
            // Backed out of picking a start: don't move the destination there instead.
            if (forFrom && !state.searchingFrom) return@resolve
            if (found?.point == null) {
                state.searchProblem = R.string.search_failed
                return@resolve
            }
            val point = found.point
            state.meetupPick?.takeIf { !it.onMap }?.let { pick ->
                state.meetupPick = null
                closeSearch()
                addMeetupPerson(pick.name, found.name, point)
                return@resolve
            }
            state.choosingFor?.let { kind ->
                val before = Saved.at(state.savedPlaces, point)
                val others = if (before != null && before.kind != kind) Saved.remove(state.savedPlaces, before.id) else state.savedPlaces
                state.savedPlaces = saved.store(Saved.save(others, kind, found.name, found))
                state.say(if (kind == SavedKind.HOME) R.string.saved_home_done else R.string.saved_work_done)
            }
            if (forFrom) {
                closeSearch()
                chooseFrom(RouteStart(found.name, point))
                return@resolve
            }
            closeSearch()
            val position = LatLng(point.lat, point.lng)
            dropPin(position, found.name, found.address, found.placeId)
            map.moveTo(position, MY_LOCATION_ZOOM)
        }
    }

    // --- Route preview from a chosen start --------------------------------------------------

    override fun openFrom() {
        if (state.phase == NavPhase.IDLE) state.fromPicking = true
    }

    override fun closeFrom() {
        state.fromPicking = false
    }

    override fun chooseFrom(start: RouteStart?) {
        state.fromPicking = false
        // Another start is another road, so stops picked along the old one go.
        state.addedStops = emptyList()
        state.stopDismissed = false
        state.routeFrom = start
        previewRoute()
    }

    override fun searchFrom() {
        state.fromPicking = false
        openSearch()
        state.searchingFrom = state.searching
    }

    override fun previewRoute() {
        previewWanted = true
        handler.removeCallbacks(loadPreviewLater)
        loadPreview()
    }

    /** Asks for the route only when a preview was asked for, since each one is a paid request. */
    private fun loadPreview() {
        if (state.pin == null || state.phase != NavPhase.IDLE) return
        val request = ++previewRequest
        state.previewProblem = null
        val start = state.routeFrom?.point ?: myPoint()
        when {
            start != null -> fetchPreview(request, start)
            state.access == LocationAccess.NONE || !finder.isLocationOn() -> previewFailed(R.string.from_no_location)
            else -> {
                showNoPreview()
                state.previewBusy = true
                finder.current { fresh ->
                    if (request != previewRequest) return@current
                    if (fresh == null) previewFailed(R.string.from_no_location)
                    else fetchPreview(request, Point(fresh.latitude, fresh.longitude))
                }
            }
        }
    }

    private fun fetchPreview(request: Int, from: Point) {
        val pin = state.pin ?: return
        val to = Point(pin.latitude, pin.longitude)
        val apiMode = MeetupRoutes.apiMode(state.travelMode, state.meetupExactTwoWheeler)
        // Rounded to about 11 m, so a fix that wobbles doesn't pay for the same route twice.
        val key = "timed|${to.lat},${to.lng}|$apiMode|" + String.format(Locale.ROOT, "%.4f,%.4f", from.lat, from.lng)
        routeFor(request, key, from, to, apiMode, via = emptyList()) { direct ->
            val trip = DirectTrip(key, from, apiMode, direct)
            directTrip = trip
            val stops = state.addedStops
            if (stops.isEmpty()) {
                showPreview(from, to, direct, trip)
            } else {
                val via = stops.map { it.point }
                routeFor(request, "$key|via ${via.joinToString(";") { "${it.lat},${it.lng}" }}", from, to, apiMode, via) {
                    showPreview(from, to, it, trip)
                }
            }
        }
    }

    /** The route through [via], from the cache or one paid request. */
    private fun routeFor(request: Int, key: String, from: Point, to: Point, apiMode: String, via: List<Point>, onRoute: (PlanRoute) -> Unit) {
        routeCache[key]?.firstOrNull()?.let { return onRoute(it) }
        showNoPreview()
        if (!spendQuota(KEY_ROUTES_QUOTA, 1, DailyQuota.ROUTES_PER_DAY)) return previewFailed(R.string.meetup_routes_limit)
        state.previewBusy = true
        // Step times are only needed on the direct route, to search along it.
        search.routes(listOf(from), to, apiMode, via, timed = via.isEmpty()) { routes, off ->
            val route = routes?.firstOrNull()
            if (route != null) routeCache[key] = listOf(route)
            // The card moved on (another place, start, mode or stop) while this was out.
            if (request != previewRequest) return@routes
            if (route == null) {
                previewFailed(if (off) R.string.from_routes_off else R.string.from_route_failed)
            } else {
                onRoute(route)
            }
        }
    }

    private fun showPreview(from: Point, to: Point, route: PlanRoute, trip: DirectTrip) {
        state.previewBusy = false
        state.previewProblem = null
        val stops = state.addedStops
        state.preview = if (stops.isEmpty()) {
            RoutePreview(route.seconds, route.meters)
        } else {
            RoutePreview(
                route.seconds,
                route.meters,
                stopSeconds = (route.seconds - trip.route.seconds).coerceAtLeast(0),
                stopMeters = (route.meters - trip.route.meters).coerceAtLeast(0),
                // A leg ends at each stop, then one more to the destination.
                stopsAt = route.legMeters.takeIf { it.size == stops.size + 1 }
                    ?.runningReduce { total, leg -> total + leg }?.dropLast(1).orEmpty(),
            )
        }
        val start = state.routeFrom?.let { MapMark("from", it.point.toLatLng(), it.name) }
        val marks = stops.mapIndexed { i, stop -> MapMark("via$i", stop.point.toLatLng(), stop.name) }
        map.setPreview(MapRoute("preview", route.points.map { it.toLatLng() }, YOUR_ROUTE_COLOR), start, marks)
        previewShown = (route.points + from + to).map { it.toLatLng() }
        map.showAll(previewShown)
        state.stopDepartMs = System.currentTimeMillis()
        state.stopsOffered = state.travelMode != TravelMode.WALK && trip.route.steps.isNotEmpty()
        suggestStop()
    }

    /** What the camera fits for the route preview on show. */
    private var previewShown = emptyList<LatLng>()

    override fun fitPreview() {
        if (state.phase == NavPhase.IDLE && state.preview != null) map.showAll(previewShown)
    }

    // --- Stops along the previewed route -----------------------------------------------------

    /** The route without stops, which searches run along. */
    private class DirectTrip(val key: String, val from: Point, val apiMode: String, val route: PlanRoute)

    private var directTrip: DirectTrip? = null
    private var stopCardRequest = 0
    private var stopSheetRequest = 0
    private val stopCache = mutableMapOf<String, List<StopOption>>()

    private fun departMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    /** One suggestion for what suits this drive, if anything does. */
    private fun suggestStop() {
        val request = ++stopCardRequest
        state.stopCard = null
        state.stopCardBusy = false
        val trip = directTrip ?: return
        if (!state.stopsOffered || state.stopDismissed || state.addedStops.isNotEmpty()) return
        val plan = StopPlans.suggest(trip.route.seconds, departMinute(), state.travelMode == TravelMode.TWO_WHEELER) ?: return
        state.stopCardBusy = true
        findStops(trip, plan) { found, _ ->
            if (request != stopCardRequest) return@findStops
            state.stopCardBusy = false
            state.stopCard = found?.firstOrNull()?.let { StopCard(plan, it) }
        }
    }

    /** Places for [plan], from the cache or one paid search. */
    private fun findStops(trip: DirectTrip, plan: StopPlan, onResult: (List<StopOption>?, Int?) -> Unit) {
        val now = System.currentTimeMillis()
        // Opening hours are judged from now, so an answer is reused for half an hour at most.
        val key = "${trip.key}|${plan.kind}|${plan.atSeconds / 600}|${now / STOPS_FRESH_MS}"
        stopCache[key]?.let { return onResult(it, null) }
        val slice = RouteTimes.of(trip.route)?.around(plan.atSeconds) ?: return onResult(null, R.string.stops_failed)
        if (!spendQuota(KEY_STOPS_QUOTA, 1, DailyQuota.STOP_SEARCHES_PER_DAY)) return onResult(null, R.string.stops_limit)
        search.alongRoute(plan.kind, slice, trip.from, trip.apiMode, Instant.ofEpochMilli(now)) { found ->
            if (found != null) stopCache[key] = found
            onResult(found, if (found == null) R.string.stops_failed else null)
        }
    }

    override fun openStops() = chooseStopKind(state.stopCard?.plan?.kind ?: StopKind.FOOD)

    override fun chooseStopKind(kind: StopKind) {
        val trip = directTrip ?: return
        val plan = state.stopCard?.plan?.takeIf { it.kind == kind }
            ?: StopPlans.forKind(kind, trip.route.seconds, departMinute())
        val request = ++stopSheetRequest
        val sheet = StopSheetUi(kind, longTrip = StopPlans.isLong(trip.route.seconds))
        state.stopSheet = sheet
        findStops(trip, plan) { found, problem ->
            if (request != stopSheetRequest) return@findStops
            if (kind == StopKind.TOILET && found?.isEmpty() == true) {
                // Public toilets are thinly listed; petrol pumps are the next best place to look.
                findStops(trip, plan.copy(kind = StopKind.FUEL)) { pumps, pumpProblem ->
                    if (request == stopSheetRequest) {
                        state.stopSheet = sheet.copy(busy = false, options = pumps.orEmpty(), problem = pumpProblem, pumpsForToilets = true)
                    }
                }
            } else {
                state.stopSheet = sheet.copy(busy = false, options = found.orEmpty(), problem = problem)
            }
        }
    }

    override fun closeStops() {
        stopSheetRequest++
        state.stopSheet = null
    }

    private fun addStop(stop: StopOption) {
        closeStops()
        if (state.addedStops.size >= MAX_STOPS || state.addedStops.any { it.point == stop.point }) return
        state.addedStops = (state.addedStops + stop).sortedBy { it.toSeconds }
        previewRoute()
    }

    override fun removeStop(stop: StopOption) {
        state.addedStops = state.addedStops - stop
        previewRoute()
    }

    override fun dismissStop() {
        state.stopDismissed = true
        state.stopCard = null
    }

    override fun skipStop() = guide.skipStop()

    // --- Adding a stop while navigating --------------------------------------------------------

    private var navStopRequest = 0
    /** Seconds from where the search started to each stop that was then ahead. */
    private var aheadSeconds = emptyMap<LatLng, Long>()

    override fun openNavStop() {
        if (state.phase != NavPhase.GUIDING || !state.canAddStop) return
        dropStopPreview()
        state.navStop = NavStopUi()
    }

    override fun closeNavStop() {
        dropStopPreview()
        navStopRequest++
        handler.removeCallbacks(runNavSearch)
        aheadSeconds = emptyMap()
        state.navStop = null
    }

    override fun showNavSearch() {
        navStopRequest++
        state.navStop = NavStopUi(searching = true)
    }

    override fun chooseNavStopKind(kind: StopKind?) {
        val request = ++navStopRequest
        handler.removeCallbacks(runNavSearch)
        if (kind == null) {
            state.navStop = NavStopUi()
            return
        }
        val destination = heading ?: return
        val me = myPoint()
        if (me == null) {
            state.navStop = NavStopUi(kind, problem = R.string.nav_error_location_unknown)
            return
        }
        state.navStop = NavStopUi(kind, busy = true)
        val apiMode = MeetupRoutes.apiMode(state.travelMode, state.meetupExactTwoWheeler)
        val ahead = guide.pendingStops
        val via = ahead.map { Point(it.position.latitude, it.position.longitude) }
        val to = destination.second
        // About 110 m, so asking again at a halt doesn't pay for the same route twice.
        val key = String.format(Locale.ROOT, "ride|%.3f,%.3f|%.5f,%.5f|%s", me.lat, me.lng, to.lat, to.lng, apiMode) +
            via.joinToString("") { "|${it.lat},${it.lng}" }
        rideRoute(key, me, to, apiMode, via) { route, problem ->
            if (request != navStopRequest) return@rideRoute
            if (route == null) {
                state.navStop = NavStopUi(kind, problem = problem)
                return@rideRoute
            }
            aheadSeconds = if (route.legSeconds.size == ahead.size + 1) {
                ahead.map { it.position }.zip(route.legSeconds.runningReduce { total, leg -> total + leg }).toMap()
            } else {
                emptyMap()
            }
            findAhead(kind, key, me, apiMode, route) { found, searchProblem ->
                if (request != navStopRequest) return@findAhead
                if (kind == StopKind.TOILET && found?.isEmpty() == true) {
                    findAhead(StopKind.FUEL, key, me, apiMode, route) { pumps, pumpProblem ->
                        if (request == navStopRequest) {
                            state.navStop = NavStopUi(kind, options = pumps.orEmpty(), problem = pumpProblem, pumpsForToilets = true)
                        }
                    }
                } else {
                    state.navStop = NavStopUi(kind, options = found.orEmpty(), problem = searchProblem)
                }
            }
        }
    }

    /** The road still to ride, with its times, from the cache or one paid request. */
    private fun rideRoute(key: String, from: Point, to: Point, apiMode: String, via: List<Point>, onResult: (PlanRoute?, Int?) -> Unit) {
        routeCache[key]?.firstOrNull()?.let { return onResult(it, null) }
        if (!spendQuota(KEY_ROUTES_QUOTA, 1, DailyQuota.ROUTES_PER_DAY)) return onResult(null, R.string.meetup_routes_limit)
        search.routes(listOf(from), to, apiMode, via, timed = true) { routes, off ->
            val route = routes?.firstOrNull()
            if (route != null) routeCache[key] = listOf(route)
            onResult(route, if (route != null) null else if (off) R.string.from_routes_off else R.string.from_route_failed)
        }
    }

    /** Places in the next half hour of road (an hour for food), fuel and toilets nearest first. */
    private fun findAhead(
        kind: StopKind,
        routeKey: String,
        from: Point,
        apiMode: String,
        route: PlanRoute,
        onResult: (List<StopOption>?, Int?) -> Unit,
    ) {
        val now = System.currentTimeMillis()
        val key = "$routeKey|$kind|${now / STOPS_FRESH_MS}"
        stopCache[key]?.let { return onResult(it, null) }
        val reach = if (kind == StopKind.FOOD) 60 * 60L else 30 * 60L
        val slice = RouteTimes.of(route)?.slice(0, reach) ?: return onResult(null, R.string.stops_failed)
        if (!spendQuota(KEY_STOPS_QUOTA, 1, DailyQuota.STOP_SEARCHES_PER_DAY)) return onResult(null, R.string.stops_limit)
        search.alongRoute(kind, slice, from, apiMode, Instant.ofEpochMilli(now)) { found ->
            val ordered = if (kind == StopKind.FOOD) found else found?.sortedBy { it.toSeconds + 2 * it.extraSeconds }
            if (ordered != null) stopCache[key] = ordered
            onResult(ordered, if (ordered == null) R.string.stops_failed else null)
        }
    }

    private val runNavSearch = Runnable {
        val query = state.navStop?.query?.trim() ?: return@Runnable
        val request = navStopRequest
        search.search(query, myPoint()) { results ->
            val sheet = state.navStop
            if (request != navStopRequest || sheet == null || sheet.query.trim() != query) return@search
            state.navStop = sheet.copy(
                busy = false,
                places = results.orEmpty(),
                problem = if (results == null) R.string.search_failed else null,
            )
        }
    }

    override fun navSearchChanged(query: String) {
        val sheet = state.navStop ?: return
        handler.removeCallbacks(runNavSearch)
        val enough = query.trim().length >= 2
        state.navStop = sheet.copy(query = query, busy = enough, problem = null, places = if (enough) sheet.places else emptyList())
        if (enough) handler.postDelayed(runNavSearch, SEARCH_DELAY_MS)
    }

    override fun pickNavPlace(place: Place) {
        val sheet = state.navStop ?: return
        val request = navStopRequest
        state.navStop = sheet.copy(busy = true)
        search.resolve(place) { found ->
            if (request != navStopRequest) return@resolve
            val point = found?.point
            if (point == null) {
                state.navStop = sheet.copy(busy = false, problem = R.string.search_failed)
            } else {
                // Searched for by name, so it's where they want to go next.
                previewStop(StopOption(found.name, found.address, point, found.placeId, null, 0, toSeconds = 0, extraSeconds = 0))
            }
        }
    }

    private fun addNavStop(stop: StopOption) {
        val destination = heading ?: return closeNavStop()
        val ahead = guide.pendingStops
        if (state.phase != NavPhase.GUIDING || ahead.size >= MAX_STOPS) return closeNavStop()
        val stops = withStop(ahead, stop)
        closeNavStop()
        guide.changeStops(destination.second.toLatLng(), destination.first, stops, added = stop.name)
    }

    /** [ahead] with [stop] before the first one that lies further down the road. */
    private fun withStop(ahead: List<NavStop>, stop: StopOption): List<NavStop> {
        val later = ahead.indexOfFirst { (aheadSeconds[it.position] ?: Long.MAX_VALUE) > stop.toSeconds }
        return ahead.toMutableList().apply { add(if (later < 0) size else later, NavStop(stop.point.toLatLng(), stop.name)) }
    }

    // --- Showing a stop before adding it --------------------------------------------------------

    private var stopPreviewRequest = 0
    /** The list the shown stop was picked from, to go back to on Cancel. */
    private var returnNavStop: NavStopUi? = null
    private var returnStopSheet: StopSheetUi? = null

    override fun previewStop(stop: StopOption) {
        val navigating = state.phase == NavPhase.GUIDING
        val request = ++stopPreviewRequest
        // The lists are only put away, not closed: Cancel brings them back, and what was learned
        // about the road ahead still places the new stop among the others.
        returnNavStop = state.navStop?.copy(busy = false)
        returnStopSheet = state.stopSheet
        state.navStop = null
        state.stopSheet = null
        state.stopPreview = StopPreviewUi(stop)
        val at = stop.point.toLatLng()
        map.setCandidate(MapMark("candidate ${at.latitude},${at.longitude}", at, stop.name))
        val me = myPoint()
        if (navigating) {
            map.showAbove(listOfNotNull(me?.toLatLng(), at))
        } else {
            // Once the smaller card has made its room.
            handler.postDelayed({
                if (request == stopPreviewRequest) map.showAll(previewShown + at)
            }, CARD_SETTLE_MS)
        }
        workOutDetour(request, stop, me)
    }

    /** What going through [stop] adds, from one route request (two after a search by name). */
    private fun workOutDetour(request: Int, stop: StopOption, me: Point?) {
        fun show(seconds: Long?, meters: Int?) {
            if (request != stopPreviewRequest) return
            state.stopPreview = state.stopPreview?.copy(busy = false, extraSeconds = seconds?.coerceAtLeast(0), extraMeters = meters?.coerceAtLeast(0))
        }
        if (state.phase == NavPhase.GUIDING) {
            val to = heading?.second
            if (to == null || me == null) return show(null, null)
            val apiMode = MeetupRoutes.apiMode(state.travelMode, state.meetupExactTwoWheeler)
            val ahead = guide.pendingStops
            fun ask(stops: List<NavStop>, onRoute: (PlanRoute?) -> Unit) {
                val via = stops.map { Point(it.position.latitude, it.position.longitude) }
                val key = String.format(Locale.ROOT, "ride|%.3f,%.3f|%.5f,%.5f|%s", me.lat, me.lng, to.lat, to.lng, apiMode) +
                    via.joinToString("") { "|${it.lat},${it.lng}" }
                rideRoute(key, me, to, apiMode, via) { route, _ -> onRoute(route) }
            }
            ask(ahead) { without ->
                if (without == null || request != stopPreviewRequest) return@ask show(null, null)
                ask(withStop(ahead, stop)) { with ->
                    show(with?.let { it.seconds - without.seconds }, with?.let { it.meters - without.meters })
                }
            }
        } else {
            val trip = directTrip
            val now = state.preview
            val pin = state.pin
            if (trip == null || now == null || pin == null) return show(null, null)
            val via = (state.addedStops + stop).sortedBy { it.toSeconds }.map { it.point }
            val key = "${trip.key}|show|" + via.joinToString(";") { "${it.lat},${it.lng}" }
            rideRoute(key, trip.from, Point(pin.latitude, pin.longitude), trip.apiMode, via) { route, _ ->
                show(route?.let { it.seconds - now.seconds }, route?.let { it.meters - now.meters })
            }
        }
    }

    override fun confirmStop() {
        val stop = state.stopPreview?.option ?: return
        val navigating = state.phase == NavPhase.GUIDING
        dropStopPreview()
        if (navigating) addNavStop(stop) else addStop(stop)
    }

    override fun cancelStopPreview() {
        val nav = returnNavStop
        val sheet = returnStopSheet
        dropStopPreview()
        if (state.phase == NavPhase.GUIDING) {
            state.navStop = nav
        } else {
            state.stopSheet = sheet
            handler.postDelayed(::fitPreview, CARD_SETTLE_MS)
        }
    }

    /** Takes the shown stop off the map and, while navigating, goes back to following you. */
    private fun dropStopPreview() {
        if (state.stopPreview == null) return
        stopPreviewRequest++
        state.stopPreview = null
        returnNavStop = null
        returnStopSheet = null
        map.setCandidate(null)
        if (state.phase == NavPhase.GUIDING) map.follow()
    }

    private fun previewFailed(@StringRes problem: Int) {
        showNoPreview()
        state.previewBusy = false
        state.previewProblem = problem
    }

    private fun showNoPreview() {
        state.preview = null
        map.setPreview(null, null)
        stopCardRequest++
        state.stopsOffered = false
        state.stopCard = null
        state.stopCardBusy = false
    }

    /** Takes the preview down and goes back to My location. */
    private fun clearPreview() {
        dropStopPreview()
        handler.removeCallbacks(loadPreviewLater)
        previewRequest++
        previewWanted = false
        state.routeFrom = null
        state.fromPicking = false
        state.previewBusy = false
        state.previewProblem = null
        state.addedStops = emptyList()
        state.stopDismissed = false
        directTrip = null
        closeStops()
        showNoPreview()
    }

    // --- Saved places and travel mode ------------------------------------------------------

    override fun savePin(kind: SavedKind, label: String) {
        val pin = state.pin ?: return
        val place = Place(state.pinName ?: getString(R.string.dropped_pin), state.pinAddress, Point(pin.latitude, pin.longitude), state.pinPlaceId)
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
        val before = state.savedPlaces
        state.savedPlaces = this.saved.store(Saved.remove(state.savedPlaces, saved.id))
        state.say(R.string.saved_removed, undo = { state.savedPlaces = this.saved.store(before) })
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

    override fun showSaved(saved: SavedPlace) {
        if (state.phase != NavPhase.IDLE) return
        val title = when (saved.kind) {
            SavedKind.HOME -> getString(R.string.saved_home)
            SavedKind.WORK -> getString(R.string.saved_work)
            SavedKind.OTHER -> saved.label
        }
        val pin = saved.asPin(title)
        val position = LatLng(saved.point.lat, saved.point.lng)
        dropPin(position, pin.name, pin.address, saved.place.placeId)
        map.moveTo(position, MY_LOCATION_ZOOM)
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
        dropPin(position, pin.name, pin.address, saved.place.placeId)
        map.moveTo(position, MY_LOCATION_ZOOM)
        startNavigation()
    }

    override fun chooseTravelMode(mode: TravelMode) {
        state.travelMode = mode
        guide.travelMode = mode
        prefs.edit().putString(KEY_TRAVEL_MODE, mode.key).apply()
        if (previewWanted) {
            previewRequest++
            showNoPreview()
            state.previewProblem = null
            state.previewBusy = true
            handler.removeCallbacks(loadPreviewLater)
            handler.postDelayed(loadPreviewLater, MODE_SETTLE_MS)
        }
        if (state.meetupRouteSpot != null) {
            // Wait for the last of a few quick taps, so only the mode they settle on is fetched.
            state.meetupRoutesBusy = true
            handler.removeCallbacks(loadRoutesLater)
            handler.postDelayed(loadRoutesLater, MODE_SETTLE_MS)
        }
    }

    private val loadRoutesLater = Runnable { loadMeetupRoutes() }

    /** A preview was asked for on this card, so a new travel mode asks again. */
    private var previewWanted = false
    /** Only the answer to the latest preview request is shown. */
    private var previewRequest = 0
    private val loadPreviewLater = Runnable { loadPreview() }

    override fun clearRecentPlaces() {
        val before = state.recentPlaces
        recent.clear()
        state.recentPlaces = emptyList()
        state.say(R.string.recent_cleared, undo = { state.recentPlaces = recent.restore(before) })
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

    private fun refreshNotifications() {
        state.notificationsOff = !NotificationManagerCompat.from(this).areNotificationsEnabled()
    }

    override fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS) &&
            (!prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        ) {
            prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        runCatching {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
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
            state.recentPlaces = recent.add(Place(name, state.pinAddress, Point(pin.latitude, pin.longitude), state.pinPlaceId))
        }
        heading = name to Point(pin.latitude, pin.longitude)
        spotFromMeetup = null
        state.arrived = false
        state.phase = NavPhase.ROUTING
        guide.navigateTo(pin, name, state.addedStops.map { NavStop(it.point.toLatLng(), it.name) })
    }

    /** The navigation notification's buttons. */
    private val navAction: (String) -> Unit = { action ->
        when (action) {
            NavActionReceiver.END -> endNavigation()
            NavActionReceiver.KEEP_GOING -> keepNavigating()
            NavActionReceiver.MUTE -> toggleNavMute()
        }
    }

    /** End waits a few seconds with Undo, so one stray tap doesn't lose the trip. */
    override fun endNavigation() {
        if (state.phase == NavPhase.ROUTING) {
            cancelRoute()
            return
        }
        if (state.phase != NavPhase.GUIDING) {
            guide.stop()
            return
        }
        if (state.endingNav) return
        state.endingNav = true
        guide.showEnding(true)
        handler.postDelayed(finishEnd, END_UNDO_MS)
    }

    override fun keepNavigating() {
        handler.removeCallbacks(finishEnd)
        state.endingNav = false
        guide.showEnding(false)
    }

    private val finishEnd = Runnable {
        state.endingNav = false
        guide.stop()
    }

    override fun cancelRoute() {
        if (state.phase != NavPhase.ROUTING) return
        guide.cancelRoute()
        state.phase = NavPhase.IDLE
        state.liveGoal = null
        following = null
        heading = null
        throttle.reset()
        state.say(R.string.route_cancelled)
        openPendingLink()
    }

    /** Back while navigating: shrink to the mini window, or just leave. Guidance goes on either way. */
    override fun leaveWhileNavigating() {
        val shrunk = pipSupported && runCatching { enterPictureInPictureMode(pipParams()) }.getOrDefault(false)
        if (!shrunk) moveTaskToBack(true)
    }

    /** Puts End, mute and the group bar in the Navigation SDK's bottom-start slot (see NavControls). */
    private fun showNavControls() {
        val controls = ComposeView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setContent { PinpointTheme { NavControls(state, this@MainActivity, this@MainActivity) } }
        }
        navigationView.setCustomControl(controls, CustomControlPosition.BOTTOM_START_BELOW)
        val addStop = ComposeView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setContent { PinpointTheme { NavAddStop(state, this@MainActivity) } }
        }
        navigationView.setCustomControl(addStop, CustomControlPosition.BOTTOM_END_BELOW)
    }

    override fun toggleNavMute() {
        val muted = !state.navMuted
        state.navMuted = muted
        guide.muted = muted
        navigationView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        prefs.edit().putBoolean(KEY_NAV_MUTED, muted).apply()
        state.say(if (muted) R.string.nav_voice_off else R.string.nav_voice_on)
    }

    // --- Picture in picture while navigating ----------------------------------------------------

    private val turnListener: (NavInfo?) -> Unit = { info -> handler.post { showTurn(info) } }

    /** The next turn for the picture-in-picture window. */
    private fun showTurn(info: NavInfo?) {
        if (info == null) {
            state.navTurn = null
            return
        }
        val step = info.currentStep
        val distance = info.distanceToCurrentStepMeters
        state.navTurn = NavTurnUi(
            kind = TurnKind.ofManeuver(step?.maneuver),
            meters = distance ?: 0,
            instruction = step?.fullInstructionText.orEmpty(),
            secondsLeft = info.timeToFinalDestinationSeconds,
            metersLeft = info.distanceToFinalDestinationMeters,
            rerouting = info.navState == NavState.REROUTING || step == null || distance == null,
            nextStopMeters = info.distanceToNextDestinationMeters,
        )
    }

    private val pipSupported by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private fun pipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(1, 1))
        // Android 12 and later shrink into the mini window by themselves on leaving the app.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setAutoEnterEnabled(state.phase == NavPhase.GUIDING)
        return builder.build()
    }

    private fun updatePip() {
        if (!pipSupported) return
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Before Android 12, going home or to another app while navigating opens the mini window here.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && pipSupported && state.phase == NavPhase.GUIDING) {
            runCatching { enterPictureInPictureMode(pipParams()) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        state.inPip = isInPictureInPictureMode
        padMap()
    }

    override fun onRouteFound() = Unit

    override fun onRouteChanged() {
        drawOnward()
        publishPlan()
    }

    /**
     * Marks each stop still ahead in orange, as on the preview, and the destination in red. With
     * no stops the Navigation SDK's own destination marker does.
     */
    private fun markStops() {
        drawOnward()
        if (!guide.marksOwnStops) {
            map.setNavMarks(emptyList())
            return
        }
        val stops = guide.pendingStops.mapIndexed { index, stop ->
            MapMark(
                "stop ${stop.position.latitude},${stop.position.longitude} $index",
                stop.position,
                getString(R.string.stop_mark, stop.title),
                hue = BitmapDescriptorFactory.HUE_ORANGE,
            )
        }
        val end = heading?.let { MapMark("destination", it.second.toLatLng(), it.first) }
        map.setNavMarks(stops + listOfNotNull(end), label = stops.firstOrNull()?.id)
    }

    private fun drawOnward() = map.setOnward(guide.onwardPoints())

    override fun onStopAdded(title: String) {
        markStops()
        state.navStops = guide.stopsLeft
        state.say(R.string.stop_added_rerouting, title)
        publishPlan(force = true)
    }

    override fun onStopPassed(title: String, reached: Boolean) {
        markStops()
        state.navStops = guide.stopsLeft
        state.say(if (reached) R.string.stop_reached else R.string.stop_skipped, title)
        publishPlan(force = true)
    }

    override fun onGuidanceStarted() {
        state.phase = NavPhase.GUIDING
        state.arrived = false
        state.navStops = guide.stopsLeft
        state.canAddStop = state.liveGoal == null && heading != null
        state.navDestination = heading?.first
        closeNavStop()
        spotFromMeetup = null
        padMap()
        clearMeetupRoutes()
        clearPreview()
        markStops()
        publishPlan(force = true)
        // Remembered, so a rebuilt screen goes on following the same person.
        prefs.edit().putString(KEY_LIVE_GOAL, state.liveGoal?.name).putString(KEY_FOLLOWING, following).apply()
        map.setPin(null) // The Navigation SDK draws its own destination marker.
        map.setMeetPoint(null)
        map.setPadding(0, 0, 0, 0)
        map.enterGuidance()
        keepNavigating()
        state.groupOpen = false
        showNavControls()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        state.navArrived = false
        updatePip()
    }

    override fun onGuidanceResumed(destination: LatLng?, title: String?) {
        val goal = prefs.getString(KEY_LIVE_GOAL, null)?.let { name -> LiveGoal.values().firstOrNull { it.name == name } }
        state.liveGoal = goal
        following = if (goal == null) null else prefs.getString(KEY_FOLLOWING, null)
        heading = destination?.takeIf { goal == null }?.let { (title ?: getString(R.string.dropped_pin)) to Point(it.latitude, it.longitude) }
        onGuidanceStarted()
    }

    override fun onGuidanceEnded(arrived: Boolean) {
        val wasLive = state.liveGoal != null
        val destination = heading
        prefs.edit().remove(KEY_LIVE_GOAL).remove(KEY_FOLLOWING).apply()
        state.liveGoal = null
        following = null
        heading = null
        throttle.reset()
        state.phase = NavPhase.IDLE
        state.navStops = 0
        state.canAddStop = false
        map.setNavMarks(emptyList())
        map.setOnward(emptyList())
        state.navDestination = null
        closeNavStop()
        padMap()
        publishPlan(force = true)
        clearPin()
        keepNavigating()
        state.groupOpen = false
        navigationView.setCustomControl(null, CustomControlPosition.BOTTOM_START_BELOW)
        navigationView.setCustomControl(null, CustomControlPosition.BOTTOM_END_BELOW)
        map.leaveGuidance()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        state.navArrived = arrived
        state.navTurn = null
        updatePip()
        if (arrived) {
            navigationView.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS,
            )
        }
        if (arrived && !wasLive && destination != null) {
            // The arrival card: the place stays pinned, with Tell the driver at hand.
            dropPin(destination.second.toLatLng(), destination.first)
            state.arrived = true
        } else {
            state.say(
                when {
                    wasLive && arrived -> R.string.live_met
                    arrived -> R.string.arrived
                    else -> R.string.navigation_ended
                },
            )
        }
        updateLiveTarget()
        openPendingLink()
    }

    override fun onArrived() {
        if (state.liveGoal == null) {
            guide.stop(arrived = true)
            return
        }
        // The friend or the middle of the group may have moved on since the last update.
        updateLiveTarget()
        val me = myPoint()
        val target = liveTarget
        if (me != null && target != null && distanceMeters(me, target) >= MET_METERS && !throttle.capReached) {
            throttle.rerouted(target, System.currentTimeMillis())
            guide.retarget(target.toLatLng(), liveTitle())
        } else {
            guide.stop(arrived = true)
        }
    }

    override fun onProblem(message: Int) {
        state.phase = if (guide.isGuiding) NavPhase.GUIDING else NavPhase.IDLE
        if (!guide.isGuiding) {
            state.liveGoal = null
            following = null
            heading = null
            throttle.reset()
        }
        state.say(message)
        openPendingLink()
    }

    // --- Live locations: sharing with a group ------------------------------------------------
    //
    // Everyone shares. Each person can follow anyone else, head to the middle of the group, or
    // navigate to a place; the others see which, where they're heading and when they'll arrive.
    // Ending navigation stops following, so anyone can lead next.

    private var unwatch: (() -> Unit)? = null
    private val throttle = RerouteThrottle()
    private var friendPoints: Map<String, Point> = emptyMap()
    private var following: String? = null
    /** The latest look at the session, for the meetup search and votes. */
    private var lastSession: LiveSession? = null
    private var liveTarget: Point? = null
    private val sendPlanAgain = Runnable { publishPlan(force = true) }
    private var capNoticeShown = false
    private val liveExpiry = Runnable { endLive(R.string.live_expired) }

    /** Where this phone is navigating to a place (not a friend), for the friend to see. */
    private var heading: Pair<String, Point>? = null
    private var lastRouteSent = 0L

    private fun handleJoinLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW || data.scheme != "pinpoint") return
        val code = ShareCode.normalize(data.toString()) ?: return
        if (!LiveCloud.available || state.live?.code == code) return
        state.liveProblem = null
        state.liveDialog = LiveDialog.Join(ShareCode.pretty(code))
    }

    /** The leader's "End for everyone" in the sharing notification: ask here before ending. */
    private fun handleEndGroup(intent: Intent?) {
        if (intent?.action != ACTION_END_GROUP) return
        intent.action = null // Don't ask again after a rotation or a return to the app.
        if (state.live != null) chooseLive(LiveDialog.EndGroup)
    }

    override fun openLive() {
        state.liveProblem = null
        state.liveDialog = LiveDialog.Start
    }

    override fun chooseLive(dialog: LiveDialog) {
        state.liveProblem = null
        state.liveDialog = dialog
    }

    /** Which start or join is being waited for; an older answer is ignored. */
    private var liveAttempt = 0
    private val liveTimeout = Runnable {
        if (!state.liveBusy) return@Runnable
        liveAttempt++
        state.liveBusy = false
        state.liveProblem = R.string.no_connection
    }

    private fun online(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java)
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Null when there's no internet; otherwise the number of this try, with a time limit on it. */
    private fun beginAttempt(): Int? {
        if (!online()) {
            state.liveProblem = R.string.no_connection
            return null
        }
        state.liveBusy = true
        state.liveProblem = null
        handler.removeCallbacks(liveTimeout)
        handler.postDelayed(liveTimeout, LIVE_TIMEOUT_MS)
        return ++liveAttempt
    }

    private fun endAttempt() {
        handler.removeCallbacks(liveTimeout)
        state.liveBusy = false
    }

    override fun closeLiveDialog() {
        if (state.liveBusy) {
            liveAttempt++
            endAttempt()
        }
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

    override fun startSharing(minutes: Int, name: String, showQr: Boolean) {
        if (!readyToShare()) return
        rememberName(name)
        val attempt = beginAttempt() ?: return
        val code = ShareCode.generate()
        val expiresAt = System.currentTimeMillis() + minutes * 60_000L
        LiveCloud.create(code, LiveMode.FOLLOW, expiresAt) { uid, problem ->
            if (uid == null) {
                if (attempt != liveAttempt) return@create
                endAttempt()
                state.liveProblem = when (problem) {
                    LiveCloud.CreateProblem.SIGN_IN -> R.string.live_error_sign_in
                    LiveCloud.CreateProblem.DENIED -> R.string.live_error_denied
                    else -> R.string.live_error_create
                }
                return@create
            }
            // Cancelled while it was being made: take it down again.
            if (attempt != liveAttempt) {
                LiveCloud.leave(code, uid, isOwner = true)
                return@create
            }
            // Checks the database has this version's rules, which let your friend share back.
            LiveCloud.checkRules(code, uid) { ok ->
                if (attempt != liveAttempt || !ok) {
                    LiveCloud.leave(code, uid, isOwner = true)
                    if (attempt == liveAttempt) {
                        endAttempt()
                        state.liveProblem = R.string.live_error_rules
                    }
                    return@checkRules
                }
                endAttempt()
                state.liveDialog = null
                val live = ActiveLive(code, LiveMode.FOLLOW, expiresAt, isOwner = true, sharing = true, name = name)
                LiveStore.save(this, live)
                LiveShareService.start(this)
                beginLive(live)
                if (showQr) {
                    showQr()
                } else {
                    state.groupOpen = state.phase == NavPhase.IDLE
                    shareCode()
                }
            }
        }
    }

    override fun join(code: String, name: String) {
        val clean = ShareCode.normalize(code)
        if (clean == null) {
            state.liveProblem = R.string.live_bad_code
            return
        }
        if (!readyToShare()) return
        rememberName(name)
        val attempt = beginAttempt() ?: return
        LiveCloud.fetch(clean) { session ->
            if (attempt != liveAttempt) return@fetch
            val uid = LiveCloud.currentUid()
            val problem = when {
                session == null || session.expiresAt <= System.currentTimeMillis() -> R.string.live_not_found
                uid == null || session.owner == uid -> R.string.live_own_code
                session.members.size >= LiveCloud.MAX_MEMBERS && session.members.none { it.uid == uid } -> R.string.live_full
                else -> null
            }
            if (problem != null || session == null || uid == null) {
                endAttempt()
                state.liveProblem = problem
                return@fetch
            }
            LiveCloud.checkRules(clean, uid) { ok ->
                if (attempt != liveAttempt) {
                    if (ok && state.live?.code != clean) LiveCloud.leave(clean, uid, isOwner = false)
                    return@checkRules
                }
                endAttempt()
                if (!ok) {
                    state.liveProblem = R.string.live_error_rules
                    return@checkRules
                }
                state.liveDialog = null
                val live = ActiveLive(clean, session.mode, session.expiresAt, isOwner = false, sharing = true, name = name)
                LiveStore.save(this, live)
                LiveShareService.start(this)
                beginLive(live)
                state.groupOpen = state.phase == NavPhase.IDLE
            }
        }
    }

    private fun rememberName(name: String) {
        state.savedName = name
        LiveStore.saveName(this, name)
    }

    override fun shareCode() {
        val live = state.live ?: return
        val until = DateFormat.getTimeFormat(this).format(Date(live.expiresAt))
        val text = getString(R.string.live_share_text, until, ShareCode.link(live.code), ShareCode.pretty(live.code))
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.live_share_chooser))) }
    }

    override fun showQr() {
        if (state.live == null) return
        state.liveDialog = LiveDialog.Qr
    }

    /** Google's code scanner: its own camera screen, so Pinpoint needs no camera permission. */
    override fun scanQr() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        val scanner = runCatching { GmsBarcodeScanning.getClient(this, options) }.getOrNull()
        if (scanner == null) {
            showJoinProblem(R.string.live_error_scanner)
            return
        }
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val code = barcode.rawValue?.let(ShareCode::normalize)
                if (code == null) {
                    showJoinProblem(R.string.live_error_qr)
                } else {
                    state.liveProblem = null
                    state.liveDialog = LiveDialog.Join(ShareCode.pretty(code))
                }
            }
            .addOnFailureListener { error ->
                val cancelled = (error as? MlKitException)?.errorCode == MlKitException.CODE_SCANNER_CANCELLED
                if (!cancelled) showJoinProblem(R.string.live_error_scanner)
            }
    }

    private fun showJoinProblem(@StringRes problem: Int) {
        val current = state.liveDialog as? LiveDialog.Join
        state.liveDialog = current ?: LiveDialog.Join("")
        state.liveProblem = problem
    }

    private fun beginLive(live: ActiveLive) {
        unwatch?.invoke()
        state.live = LiveUi(live.code, live.isOwner, live.sharing, live.expiresAt)
        handler.removeCallbacks(liveExpiry)
        handler.postDelayed(liveExpiry, (live.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
        unwatch = LiveCloud.watch(live.code, onChange = ::onLiveChange, onDenied = { endLive(R.string.live_ended) })
        watchSosFlagAndConnection()
        publishPlan(force = true)
    }

    private fun onLiveChange(session: LiveSession?) {
        val current = state.live ?: return
        if (session == null) {
            endLive(if (current.isOwner) R.string.live_sharing_stopped else R.string.live_ended)
            return
        }
        val uid = LiveCloud.currentUid()
        confirmSos(session, uid)
        val names = session.members.associate { it.uid to it.name.ifBlank { getString(R.string.your_friend) } }
        val others = session.members.filter { it.uid != uid }.sortedBy { names[it.uid].orEmpty().lowercase() }
        val me = myPoint()
        val now = System.currentTimeMillis()
        friendPoints = others.associate { it.uid to it.point }
        lastSession = session
        val arrivedOrder = session.arrivedInOrder
        val reached = arrivedOrder.toSet()
        val leader = session.owner
        val leaderPoint = session.members.firstOrNull { it.uid == leader }?.point
        val gap = session.maxGapM
        fun pastGap(point: Point?) = gap != null && point != null && leaderPoint != null && distanceMeters(point, leaderPoint) > gap
        val leaderStop = session.stops[leader]
        val friends = others.map { member ->
            val plan = session.plans[member.uid]
            val toPlace = plan?.goal == LiveGoal.PLACE
            // Pinpoint 0.5 sent no target: then a session had two people, so it meant you.
            val target = plan?.target ?: if (session.members.size == 2) uid else null
            Friend(
                uid = member.uid,
                name = names.getValue(member.uid),
                updatedAt = member.updatedAt,
                goal = plan?.goal,
                followsYou = plan?.goal == LiveGoal.FOLLOW && target != null && target == uid,
                followingName = target?.takeIf { plan?.goal == LiveGoal.FOLLOW && it != uid }?.let { names[it] },
                placeName = plan?.placeName?.takeIf { toPlace },
                place = plan?.place?.takeIf { toPlace },
                distanceM = me?.let { distanceMeters(it, member.point) },
                etaAt = plan?.etaAt,
                isLeader = member.uid == leader,
                atStop = leaderStop != null && member.uid in reached,
                pastGap = pastGap(if (member.uid == leader) me else member.point),
                status = session.statuses[member.uid]?.takeIf { now - it.at <= GroupWatch.STATUS_FRESH_MS }?.text,
                battery = member.battery,
                charging = member.charging,
                sosAt = session.sos[member.uid]?.at,
                sosPoint = session.sos[member.uid]?.point,
                color = others.indexOf(member),
            )
        }
        val you = getString(R.string.you)
        val stops = session.stops.values.filter { it.uid in names }.map { stop ->
            val byLeader = stop.uid == leader
            StopUi(
                uid = stop.uid,
                name = if (stop.uid == uid) you else names.getValue(stop.uid),
                byLeader = byLeader,
                mine = stop.uid == uid,
                placeName = stop.placeName,
                reason = stop.reason,
                point = stop.point,
                reached = if (byLeader) session.members.count { it.uid in reached } else 0,
                total = if (byLeader) session.members.size else 0,
                coming = if (byLeader) {
                    session.members.filter { it.uid !in reached }.map { if (it.uid == uid) you else names.getValue(it.uid) }
                } else {
                    emptyList()
                },
                arrived = if (byLeader) {
                    arrivedOrder.map { (if (it == uid) you else names.getValue(it)) to session.arrivals.getValue(it).at }
                } else {
                    emptyList()
                },
                final = byLeader && stop.final,
            )
        }.sortedWith(compareBy({ !it.byLeader }, { !it.mine }, { it.name.lowercase() }))
        state.live = current.copy(
            loaded = true,
            friends = friends,
            following = following,
            myEtaAt = myEtaAt(),
            leaderName = names[leader]?.takeIf { leader != uid },
            maxGapM = gap,
            stops = stops,
            myStatus = uid?.let { session.statuses[it] }?.takeIf { now - it.at <= GroupWatch.STATUS_FRESH_MS }?.text,
            mySos = uid != null && uid in session.sos,
            mySosReach = uid?.let { SosLogic.reach(session, it) },
            regroup = regroupFor(session, uid, friends.isNotEmpty()),
        )
        map.setSos(
            friends.mapNotNull { f ->
                f.sosPoint?.let { MapMark("sos${f.uid}", it.toLatLng(), getString(R.string.sos_marker, f.name), f.sosAt?.let(::clock)) }
            },
        )
        map.setStops(
            stops.map { stop ->
                MapStop(
                    uid = stop.uid,
                    position = stop.point.toLatLng(),
                    title = stopTitle(stop),
                    snippet = listOfNotNull(
                        stop.reason,
                        stop.placeName,
                        stop.takeIf { it.byLeader }?.let { resources.getQuantityString(R.plurals.stop_reached, it.reached, it.reached, it.total) },
                    ).joinToString(" · ").ifEmpty { null },
                    byLeader = stop.byLeader,
                )
            },
        )
        friendTimes = others.associate { it.uid to it.updatedAt }
        mapFriends = (
            friends.map { friend ->
                MapFriend(
                    uid = friend.uid,
                    name = friend.name,
                    position = friendPoints.getValue(friend.uid).toLatLng(),
                    place = friend.place?.toLatLng(),
                    placeName = friend.placeName,
                    route = session.plans[friend.uid]?.route?.let { RouteLine.decode(it) }?.map { it.toLatLng() }.orEmpty(),
                    color = friend.color,
                )
            }
        )
        drawFriends()
        // The person you follow left.
        val followed = following
        if (followed != null && state.liveGoal == LiveGoal.FOLLOW && followed !in friendPoints && guide.isGuiding) {
            guide.stop()
            state.say(R.string.live_followed_left)
            return
        }
        updateLiveTarget()
    }

    private fun myEtaAt(): Long? =
        if (state.liveGoal != null) tripLeft()?.let { (seconds, _) -> System.currentTimeMillis() + seconds * 1000L } else null

    /** The middle of everyone whose location is in, you included. */
    private fun groupMiddle(): Point? {
        val everyone = listOfNotNull(myPoint()) + friendPoints.values
        return if (everyone.size >= 2) centroid(everyone) else null
    }

    /** Works out where to go (a friend, or the middle of the group) and moves the route if needed. */
    private fun updateLiveTarget() {
        val live = state.live ?: return
        val me = myPoint()
        val goal = state.liveGoal
        val middle = groupMiddle()
        val target = when (goal) {
            LiveGoal.MEET -> middle
            LiveGoal.FOLLOW -> following?.let { friendPoints[it] }
            else -> null
        }
        liveTarget = target
        // Show the middle when someone is heading there and you aren't navigating.
        val someoneMeeting = live.friends.any { it.goal == LiveGoal.MEET }
        map.setMeetPoint(if (state.phase == NavPhase.IDLE && someoneMeeting) middle?.toLatLng() else null)
        if (goal == null || state.phase != NavPhase.GUIDING || target == null) return

        if (me != null && distanceMeters(me, target) < MET_METERS) {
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

    /**
     * Seconds and metres to the destination. With stops ahead the navigator's own figure only
     * goes as far as the next one, so the turn-by-turn feed's total is used.
     */
    private fun tripLeft(): Pair<Int, Int>? {
        if (guide.stopsLeft == 0) return guide.remaining()
        val turn = state.navTurn ?: return null
        val seconds = turn.secondsLeft ?: return null
        val meters = turn.metersLeft ?: return null
        return seconds to meters
    }

    private fun liveTitle(): String =
        if (state.liveGoal == LiveGoal.MEET) getString(R.string.meeting_point)
        else state.live?.friends?.firstOrNull { it.uid == following }?.name ?: getString(R.string.your_friend)

    override fun showOnMap(uid: String) {
        val point = friendPoints[uid] ?: return
        state.groupOpen = false
        map.moveTo(point.toLatLng(), MY_LOCATION_ZOOM)
    }

    override fun showEveryone() {
        state.groupOpen = false
        map.showAll((listOfNotNull(myPoint()) + friendPoints.values).map { it.toLatLng() })
    }

    /** What the map last drew for the group, so markers can fade as locations grow old. */
    private var mapFriends: List<MapFriend> = emptyList()
    private var friendTimes: Map<String, Long> = emptyMap()
    private val fadeFriends = Runnable { drawFriends() }

    private fun drawFriends() {
        handler.removeCallbacks(fadeFriends)
        val now = System.currentTimeMillis()
        map.setFriends(mapFriends.map { it.copy(stale = now - (friendTimes[it.uid] ?: now) > STALE_MS) })
        if (mapFriends.isNotEmpty()) handler.postDelayed(fadeFriends, FADE_CHECK_MS)
    }

    override fun followFriend(uid: String) {
        if (uid !in friendPoints) {
            state.say(R.string.live_no_target)
            return
        }
        if (state.phase != NavPhase.IDLE) return
        following = uid
        navigateLive(LiveGoal.FOLLOW)
    }

    override fun meetHalfway() {
        if (state.phase != NavPhase.IDLE) return
        following = null
        navigateLive(LiveGoal.MEET)
    }

    private fun navigateLive(goal: LiveGoal) {
        if (friendPoints.isEmpty()) {
            following = null
            state.say(R.string.live_no_target)
            return
        }
        if (!readyToNavigate()) {
            following = null
            return
        }
        clearPin()
        state.liveGoal = goal
        updateLiveTarget()
        val target = liveTarget ?: run {
            state.liveGoal = null
            following = null
            state.say(R.string.no_location_yet)
            return
        }
        capNoticeShown = false
        throttle.started(target, System.currentTimeMillis())
        state.phase = NavPhase.ROUTING
        state.live = state.live?.copy(following = following)
        guide.navigateTo(target.toLatLng(), liveTitle())
    }

    private fun clock(ms: Long): String = DateFormat.getTimeFormat(this).format(Date(ms))

    private fun ratingText(rating: Double, ratings: Int?): String =
        getString(R.string.meetup_rating, String.format("%.1f", rating), ratings?.let { compactCount(it) } ?: "0")

    private fun compactCount(n: Int): String = if (n >= 1000) String.format("%.1fk", n / 1000.0) else n.toString()

    /**
     * What Regroup does here, or null to offer Meet halfway: on a ride where someone is heading
     * to a place, or the leader has a stop up, meeting in the middle makes no sense.
     */
    private fun regroupFor(session: LiveSession, uid: String?, anyoneElse: Boolean): Regroup? {
        if (!anyoneElse) return null
        val leading = session.owner == uid
        val leaderStop = session.stops[session.owner]
        val headingSomewhere = session.plans.values.any { it.goal == LiveGoal.PLACE } ||
            (state.phase == NavPhase.GUIDING && state.liveGoal == null)
        return when {
            leaderStop != null && leading -> Regroup.AT_YOUR_STOP
            leaderStop != null -> Regroup.TO_STOP
            !headingSomewhere -> null
            leading -> Regroup.PUT_UP_STOP
            else -> Regroup.ASK_LEADER
        }
    }

    override fun regroup() {
        val live = state.live ?: return
        when (live.regroup) {
            Regroup.TO_STOP -> {
                if (state.phase != NavPhase.IDLE) return
                val leader = lastSession?.owner ?: return
                goToStop(leader)
                if (state.pin != null) startNavigation()
            }
            Regroup.PUT_UP_STOP -> chooseLive(LiveDialog.AddStop)
            Regroup.ASK_LEADER -> {
                val uid = LiveCloud.currentUid() ?: return
                LiveCloud.writeStatus(live.code, uid, getString(R.string.live_regroup_status)) { ok ->
                    state.say(if (ok) R.string.live_regroup_asked else R.string.live_error_rules)
                }
            }
            Regroup.AT_YOUR_STOP, null -> Unit
        }
    }

    override fun sendStatus(text: String?) {
        val live = state.live ?: return
        val uid = LiveCloud.currentUid() ?: return
        state.liveDialog = null
        LiveCloud.writeStatus(live.code, uid, text) { ok ->
            state.say(if (!ok) R.string.live_error_rules else if (text == null) R.string.status_cleared else R.string.status_sent)
        }
    }

    // --- Experimental SOS ----------------------------------------------------------------------
    //
    // Behind your own switch (off by default) and flags/sos in the database, which turns it off
    // for everyone. The SOS goes to the group through the database, as before; each phone that
    // gets it confirms, so you see "reached N of M". Offline, the database keeps it and sends it
    // once you're back; meanwhile your SOS contacts are texted (by itself in the private store
    // build, through the messaging app in the play build).

    private var sosAcks: SosAcks? = null
    private var unwatchSosFlag: (() -> Unit)? = null
    private var unwatchConnected: (() -> Unit)? = null
    /** Where and when your current SOS was sent from, for the text. */
    private var sosFrom: Pair<Point?, Long>? = null
    private val sosNotThrough = Runnable { onSosNotThrough() }

    private fun watchSosFlagAndConnection() {
        unwatchSos()
        unwatchSosFlag = LiveCloud.watchFlag(SOS_FLAG) { state.sosRemote = it }
        unwatchConnected = LiveCloud.watchConnected { online ->
            state.online = online
            if (!online && state.sosSending) {
                handler.removeCallbacks(sosNotThrough)
                handler.post(sosNotThrough)
            }
        }
    }

    private fun unwatchSos() {
        unwatchSosFlag?.invoke()
        unwatchSosFlag = null
        unwatchConnected?.invoke()
        unwatchConnected = null
    }

    /** Tells each sender this phone got their SOS, while it's on screen (the sharing service does too). */
    private fun confirmSos(session: LiveSession, uid: String?) {
        if (uid == null) return
        val acks = sosAcks ?: SosAcks(uid).also { sosAcks = it }
        acks.due(session, System.currentTimeMillis()).forEach { (sender, at) -> LiveCloud.ackSos(session.code, uid, sender, at) }
    }

    private fun resetSos() {
        unwatchSos()
        handler.removeCallbacks(sosNotThrough)
        sosAcks = null
        sosFrom = null
        state.sosSending = false
        state.sosTexted = null
        state.sosRulesOld = false
        state.online = null
    }

    /** Checks the permissions and battery setting the SOS dialog talks about. */
    private fun refreshSosChecks() {
        state.sosSmsAllowed = DirectSms.AVAILABLE && granted(Manifest.permission.SEND_SMS)
        state.sosBatteryFree = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true
    }

    override fun sendSos() {
        val live = state.live ?: return
        val uid = LiveCloud.currentUid() ?: return
        if (!state.sosEnabled) return
        val point = myPoint()
        if (point == null) {
            state.say(R.string.no_location_yet)
            return
        }
        sosFrom = point to System.currentTimeMillis()
        state.sosTexted = null
        state.sosRulesOld = false
        state.sosSending = true
        // Offline, the database keeps the SOS and sends it once the connection is back; these
        // answer then.
        LiveCloud.writeSos(live.code, uid, point) { ok ->
            state.sosSending = false
            handler.removeCallbacks(sosNotThrough)
            state.say(if (ok) R.string.sos_sent else R.string.live_error_rules)
        }
        LiveCloud.checkSosRules(live.code, uid) { ok -> state.sosRulesOld = !ok }
        handler.removeCallbacks(sosNotThrough)
        handler.postDelayed(sosNotThrough, if (state.online == false) 0 else SOS_TEXT_AFTER_MS)
    }

    /**
     * Your SOS hasn't reached the database yet. Where this build can text by itself and you have
     * SOS contacts, it texts them now. Otherwise the card offers to text.
     */
    private fun onSosNotThrough() {
        if (!state.sosSending || state.sosTexted != null) return
        val numbers = state.sosContacts.map { it.number }
        if (DirectSms.AVAILABLE && numbers.isNotEmpty() && granted(Manifest.permission.SEND_SMS)) {
            val sent = DirectSms.send(this, numbers, sosText())
            state.sosTexted = sent
            state.say(if (sent > 0) R.string.sos_texted_offline else R.string.sos_text_failed)
        } else {
            state.say(R.string.sos_offline_text_hint)
        }
    }

    override fun cancelSos() {
        val live = state.live ?: return
        val uid = LiveCloud.currentUid() ?: return
        handler.removeCallbacks(sosNotThrough)
        state.sosSending = false
        state.sosTexted = null
        sosFrom = null
        LiveCloud.writeSos(live.code, uid, null) { ok -> if (ok) state.say(R.string.sos_cleared) }
        LiveCloud.clearSosSeen(live.code, uid)
    }

    override fun sosHint() = state.say(R.string.sos_hint)

    override fun setSosOn(on: Boolean) {
        state.sosOn = on
        prefs.edit().putBoolean(KEY_SOS_ON, on).apply()
        // Your own SOS needs nothing, but you can only hear a friend's with notifications allowed.
        if (on) askForNotificationsOnce()
    }

    override fun addSosContact() {
        if (state.sosContacts.size >= SosLogic.MAX_CONTACTS) return
        // The picker hands back just the one number chosen, so Pinpoint needs no contacts permission.
        try {
            contactPick.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        } catch (e: ActivityNotFoundException) {
            state.say(R.string.sos_no_contacts_app)
        }
    }

    private fun onSosContactPicked(uri: Uri?) {
        uri ?: return
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        val contact = try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val number = SosLogic.cleanNumber(cursor.getString(1).orEmpty()) ?: return@use null
                SosContact(cursor.getString(0)?.takeIf { it.isNotBlank() } ?: number, number)
            }
        } catch (e: SecurityException) {
            null
        }
        if (contact == null) {
            state.say(R.string.sos_contact_unreadable)
            return
        }
        saveSosContacts(SosLogic.add(state.sosContacts, contact))
        if (DirectSms.AVAILABLE && !granted(Manifest.permission.SEND_SMS)) smsRequest.launch(Manifest.permission.SEND_SMS)
    }

    override fun removeSosContact(contact: SosContact) = saveSosContacts(state.sosContacts - contact)

    private fun saveSosContacts(contacts: List<SosContact>) {
        state.sosContacts = contacts
        prefs.edit().putString(KEY_SOS_CONTACTS, SosLogic.encode(contacts)).apply()
    }

    override fun allowSms() {
        if (DirectSms.AVAILABLE) smsRequest.launch(Manifest.permission.SEND_SMS)
    }

    override fun textSos() {
        val numbers = state.sosContacts.map { it.number }
        val text = sosText()
        if (DirectSms.AVAILABLE && numbers.isNotEmpty()) {
            if (!granted(Manifest.permission.SEND_SMS)) {
                smsRequest.launch(Manifest.permission.SEND_SMS)
                return
            }
            val sent = DirectSms.send(this, numbers, text)
            state.sosTexted = sent
            state.say(if (sent > 0) R.string.sos_texted else R.string.sos_text_failed)
            return
        }
        // The play build, or nobody set up: the messaging app opens with the text filled in.
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";")))
            .putExtra("sms_body", text)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            state.say(R.string.sos_no_sms_app)
        }
    }

    /** "SOS from Aman (sent with Pinpoint). I need help. I'm here: <link> at 12:05." */
    private fun sosText(): String {
        val name = LiveStore.load(this)?.name?.takeIf { it.isNotBlank() }
            ?: state.savedName.takeIf { it.isNotBlank() }
            ?: getString(R.string.sos_text_someone)
        val (point, at) = sosFrom ?: (myPoint() to System.currentTimeMillis())
        return if (point != null) getString(R.string.sos_text_message, name, SosLogic.mapsLink(point), clock(at))
        else getString(R.string.sos_text_message_no_location, name)
    }

    override fun openBatterySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    // --- Meetup planner: friends' places, no live sharing ---------------------------------------

    private var nextMeetupId = 1L
    /** The meetup spot whose card is open, so Back returns to the planner. */
    private var spotFromMeetup: LatLng? = null
    /** Routes already fetched, by spot, travel mode and everyone's start. */
    private val routeCache = mutableMapOf<String, List<PlanRoute?>>()

    override fun openMeetup() {
        if (state.phase != NavPhase.IDLE) return
        state.meetupProblem = null
        updateMeetupUsage() // A new day may have started since.
        showMeetupPeople()
        state.meetupOpen = true
    }

    override fun closeMeetup() {
        state.meetupOpen = false
    }

    override fun meetupIncludeMe(include: Boolean) {
        state.meetupIncludeMe = include
        state.meetupSpots = emptyList()
        clearMeetupRoutes()
        showMeetupPeople()
    }

    override fun startAddingFriend() {
        state.meetupAdding = true
    }

    override fun cancelAddingFriend() {
        state.meetupAdding = false
    }

    override fun pickFriendPlace(name: String, onMap: Boolean) {
        state.meetupAdding = false
        state.meetupOpen = false
        state.meetupPick = MeetupPick(name, onMap)
        if (!onMap) {
            // openSearch clears the query; the pick stays set, so the result comes back here.
            state.recentPlaces = recent.load()
            state.searchQuery = ""
            state.searchResults = emptyList()
            state.searchProblem = null
            state.searching = true
        }
    }

    override fun addFriendAtPin(name: String) {
        val pin = state.pin ?: return
        state.meetupAdding = false
        addMeetupPerson(name, state.pinName, Point(pin.latitude, pin.longitude))
    }

    override fun addFriendAtSaved(name: String, saved: SavedPlace) {
        state.meetupAdding = false
        val label = when (saved.kind) {
            SavedKind.HOME -> getString(R.string.saved_home)
            SavedKind.WORK -> getString(R.string.saved_work)
            SavedKind.OTHER -> saved.label
        }
        addMeetupPerson(name, label, saved.point)
    }

    override fun cancelFriendPick() {
        state.meetupPick = null
        state.meetupOpen = true
    }

    private fun addMeetupPerson(name: String, placeName: String?, point: Point) {
        state.meetupPick = null
        clearMeetupRoutes()
        state.meetupPeople = state.meetupPeople + MeetupPerson(nextMeetupId++, name, placeName, point)
        state.meetupSpots = emptyList()
        state.meetupProblem = null
        showMeetupPeople()
        saveMeetupPeople()
        state.meetupOpen = true
        if (placeName == null) {
            // A long-press has no name yet: look one up, as for a pin.
            val id = nextMeetupId - 1
            search.describe(point) { place ->
                val label = place?.name?.takeIf { it.isNotBlank() } ?: return@describe
                state.meetupPeople = state.meetupPeople.map { if (it.id == id) it.copy(placeName = label) else it }
                saveMeetupPeople()
            }
        }
    }

    override fun removeMeetupPerson(id: Long) {
        val person = state.meetupPeople.firstOrNull { it.id == id } ?: return
        val undo = meetupUndo()
        state.meetupPeople = state.meetupPeople.filter { it.id != id }
        state.meetupSpots = emptyList()
        clearMeetupRoutes()
        showMeetupPeople()
        saveMeetupPeople()
        state.say(R.string.meetup_person_removed, arg = person.name, undo = undo)
    }

    override fun clearMeetup() {
        val undo = meetupUndo()
        clearMeetupRoutes()
        state.meetupPeople = emptyList()
        state.meetupSpots = emptyList()
        state.meetupProblem = null
        showMeetupPeople()
        saveMeetupPeople()
        state.say(R.string.meetup_cleared, undo = undo)
    }

    /** Puts the plan back as it is now. */
    private fun meetupUndo(): () -> Unit {
        val people = state.meetupPeople
        val spots = state.meetupSpots
        return {
            state.meetupPeople = people
            state.meetupSpots = spots
            showMeetupPeople()
            saveMeetupPeople()
        }
    }

    private fun saveMeetupPeople() {
        val array = JSONArray()
        state.meetupPeople.forEach {
            array.put(JSONObject().put("name", it.name).put("place", it.placeName ?: "").put("lat", it.point.lat).put("lng", it.point.lng))
        }
        prefs.edit().putString(KEY_MEETUP_PEOPLE, array.toString()).apply()
    }

    private fun loadMeetupPeople() {
        val array = runCatching { JSONArray(prefs.getString(KEY_MEETUP_PEOPLE, "[]")) }.getOrNull() ?: return
        state.meetupPeople = (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val point = Point(o.optDouble("lat"), o.optDouble("lng"))
            MeetupPerson(nextMeetupId++, name, o.optString("place").takeIf { it.isNotBlank() }, point)
        }
    }

    /** Everyone counted in the plan, you first when you're in. */
    private fun meetupStarts(): List<Pair<String, Point>> =
        listOfNotNull(myPoint()?.takeIf { state.meetupIncludeMe }?.let { getString(R.string.you) to it }) +
            state.meetupPeople.map { it.name to it.point }

    private fun showMeetupPeople() {
        map.setPlanPeople(
            state.meetupPeople.mapIndexed { i, person ->
                MapMark("plan${person.id}", person.point.toLatLng(), person.name, person.placeName, hue = FriendColors.hue(i))
            },
        )
        map.setSpots(
            state.meetupSpots.map { spot ->
                MapMark("spot${spot.index}", spot.point.toLatLng(), "${spot.index + 1}. ${spot.name}", spot.rating?.let { ratingText(it, spot.ratings) })
            },
        )
    }

    override fun findMeetupSpots(kind: SpotKind) {
        val starts = meetupStarts()
        if (starts.size < 2) {
            val noLocation = state.meetupIncludeMe && myPoint() == null && starts.size == 1
            state.meetupProblem = if (noLocation) R.string.meetup_need_one_more else R.string.meetup_need_people
            return
        }
        if (!state.meetupSpotsOn) return
        if (!spendQuota(KEY_SPOTS_QUOTA, 1, DailyQuota.SPOT_SEARCHES_PER_DAY)) {
            state.meetupProblem = R.string.meetup_spots_limit
            return
        }
        val people = starts.map { it.second }
        val center = centroid(people) ?: return
        state.meetupBusy = true
        state.meetupProblem = null
        val radius = Meetup.searchRadius(center, people)
        search.nearby(center, radius, kind) { spots, placesOff ->
            if (spots != null && spots.size < Meetup.MAX_SPOTS && radius < 5_000.0 &&
                spendQuota(KEY_SPOTS_QUOTA, 1, DailyQuota.SPOT_SEARCHES_PER_DAY)
            ) {
                // Too few close by: one wider look, then take what there is.
                search.nearby(center, radius * 2, kind) { wider, off -> showMeetupSpots(wider ?: spots, starts, off) }
            } else {
                showMeetupSpots(spots, starts, placesOff)
            }
        }
    }

    private fun showMeetupSpots(spots: List<Spot>?, starts: List<Pair<String, Point>>, placesOff: Boolean) {
        state.meetupBusy = false
        val ranked = spots?.let { Meetup.rank(it, starts.map { start -> start.second }) }
        when {
            ranked == null -> state.meetupProblem = if (placesOff) R.string.meetup_places_off else R.string.meetup_failed
            ranked.isEmpty() -> state.meetupProblem = R.string.meetup_none
            else -> {
                state.meetupSpots = ranked.mapIndexed { i, spot ->
                    SpotUi(
                        index = i,
                        name = spot.name,
                        address = spot.address,
                        point = spot.point,
                        rating = spot.rating,
                        ratings = spot.ratings,
                        placeId = spot.placeId,
                        distances = starts.map { (name, point) -> name to distanceMeters(point, spot.point) },
                    )
                }
                showMeetupPeople()
                map.showAll((starts.map { it.second } + ranked.map { it.point }).map { it.toLatLng() })
            }
        }
    }

    override fun showMeetupSpot(index: Int) = showSpot(index, withRoutes = true)

    override fun goToMeetupSpot(index: Int) {
        showSpot(index, withRoutes = false)
        if (state.pin != null) startNavigation()
    }

    private fun showSpot(index: Int, withRoutes: Boolean) {
        val spot = state.meetupSpots.getOrNull(index) ?: return
        if (state.phase != NavPhase.IDLE) return
        state.meetupOpen = false
        val position = spot.point.toLatLng()
        dropPin(position, spot.name, spot.address, spot.placeId)
        spotFromMeetup = position
        if (!withRoutes || !state.meetupRoutesOn) {
            map.moveTo(position, MY_LOCATION_ZOOM)
            return
        }
        state.meetupRouteSpot = spot.point
        map.showAll((meetupStarts().map { it.second } + spot.point).map { it.toLatLng() })
        loadMeetupRoutes()
    }

    /** Everyone in the plan with their colour (null for you), you first when you're in. */
    private fun meetupRouteStarts(): List<Triple<String, Int?, Point>> =
        listOfNotNull(myPoint()?.takeIf { state.meetupIncludeMe }?.let { Triple(getString(R.string.you), null, it) }) +
            state.meetupPeople.mapIndexed { i, person -> Triple(person.name, i, person.point) }

    /**
     * Each person's road route to the spot on the card, in the travel mode the card shows. Only
     * that spot is asked about, and answers are kept, so looking again costs nothing.
     */
    private fun loadMeetupRoutes() {
        val spot = state.meetupRouteSpot ?: return
        val starts = meetupRouteStarts()
        val mode = state.travelMode
        val apiMode = MeetupRoutes.apiMode(mode, state.meetupExactTwoWheeler)
        // Keyed by what's asked of Google, so two-wheeler on car routes reuses car answers.
        val key = "${spot.lat},${spot.lng}|$apiMode|" + starts.joinToString(";") { "${it.third.lat},${it.third.lng}" }
        val show = { routes: List<PlanRoute?> ->
            state.meetupRoutesBusy = false
            state.meetupRoutesProblem = null
            state.meetupRoutes = starts.mapIndexed { i, (name, color, _) ->
                val route = routes.getOrNull(i)
                MeetupRoute(name, color, route?.seconds, route?.meters)
            }
            map.setPlanRoutes(
                starts.mapIndexedNotNull { i, (_, color, _) ->
                    val route = routes.getOrNull(i) ?: return@mapIndexedNotNull null
                    MapRoute("plan$i", route.points.map { it.toLatLng() }, color?.let(FriendColors::argb) ?: YOUR_ROUTE_COLOR)
                },
            )
            val points = routes.filterNotNull().flatMap { it.points } + spot
            map.showAll(points.map { it.toLatLng() })
        }
        routeCache[key]?.let { return show(it) }
        state.meetupRoutes = emptyList()
        map.setPlanRoutes(emptyList())
        if (!spendQuota(KEY_ROUTES_QUOTA, starts.size, DailyQuota.ROUTES_PER_DAY)) {
            state.meetupRoutesBusy = false
            state.meetupRoutesProblem = R.string.meetup_routes_limit
            return
        }
        state.meetupRoutesProblem = null
        state.meetupRoutesBusy = true
        search.routes(starts.map { it.third }, spot, apiMode) { routes, off ->
            // The card moved on (another spot, another mode, or closed) while this was out.
            if (state.meetupRouteSpot != spot || state.travelMode != mode) return@routes
            if (routes == null) {
                state.meetupRoutesBusy = false
                state.meetupRoutesProblem = if (off) R.string.meetup_routes_off else R.string.meetup_routes_failed
                return@routes
            }
            routeCache[key] = routes
            show(routes)
        }
    }

    override fun setMeetupSpotsOn(on: Boolean) {
        state.meetupSpotsOn = on
        prefs.edit().putBoolean(KEY_MEETUP_SPOTS, on).apply()
        if (on && state.meetupProblem == R.string.meetup_places_off) state.meetupProblem = null
    }

    override fun setMeetupRoutesOn(on: Boolean) {
        state.meetupRoutesOn = on
        prefs.edit().putBoolean(KEY_MEETUP_ROUTES, on).apply()
        if (!on) clearMeetupRoutes()
    }

    override fun setExactTwoWheeler(on: Boolean) {
        state.meetupExactTwoWheeler = on
        prefs.edit().putBoolean(KEY_EXACT_TWO_WHEELER, on).apply()
        if (state.meetupRouteSpot != null && state.travelMode == TravelMode.TWO_WHEELER) loadMeetupRoutes()
        if (previewWanted && state.travelMode == TravelMode.TWO_WHEELER) previewRoute()
    }

    private fun today(): String = java.time.LocalDate.now().toString()

    /**
     * Counts [n] paid requests against today's cap on this phone. False, and nothing counted,
     * when they don't fit.
     */
    private fun spendQuota(key: String, n: Int, cap: Int): Boolean {
        val today = today()
        val quota = DailyQuota.parse(prefs.getString(key, null))
        if (!quota.allows(today, n, cap)) return false
        prefs.edit().putString(key, quota.spend(today, n).encode()).apply()
        updateMeetupUsage()
        return true
    }

    private fun updateMeetupUsage() {
        val today = today()
        state.meetupSpotsUsedToday = DailyQuota.parse(prefs.getString(KEY_SPOTS_QUOTA, null)).usedOn(today)
        state.meetupRoutesUsedToday = DailyQuota.parse(prefs.getString(KEY_ROUTES_QUOTA, null)).usedOn(today)
    }

    private fun clearMeetupRoutes() {
        handler.removeCallbacks(loadRoutesLater)
        state.meetupRouteSpot = null
        state.meetupRoutes = emptyList()
        state.meetupRoutesBusy = false
        state.meetupRoutesProblem = null
        map.setPlanRoutes(emptyList())
    }

    override fun shareMeetupSpot(index: Int) {
        val spot = state.meetupSpots.getOrNull(index) ?: return
        val link = "https://www.google.com/maps/search/?api=1&query=${spot.point.lat},${spot.point.lng}"
        val text = getString(R.string.meetup_share_text, spot.name, link)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, getString(R.string.meetup_share_with)))
    }

    private fun stopTitle(stop: StopUi): String = when {
        stop.mine -> getString(R.string.stop_yours)
        stop.byLeader -> getString(R.string.stop_leader, stop.name)
        else -> getString(R.string.stop_by, stop.name)
    }

    override fun addStop(reason: String?, atPin: Boolean, final: Boolean) {
        val live = state.live ?: return
        val uid = LiveCloud.currentUid() ?: return
        val pin = state.pin
        val point = if (atPin && pin != null) Point(pin.latitude, pin.longitude) else myPoint()
        if (point == null) {
            state.say(R.string.no_location_yet)
            return
        }
        state.liveDialog = null
        LiveCloud.writeStop(live.code, uid, point, state.pinName.takeIf { atPin && pin != null }, reason, final = final && live.isOwner) { ok ->
            state.say(if (ok) R.string.stop_added else R.string.live_error_rules)
        }
    }

    override fun clearStop() {
        val live = state.live ?: return
        val uid = LiveCloud.currentUid() ?: return
        LiveCloud.clearStop(live.code, uid)
        state.say(R.string.stop_removed)
    }

    override fun setMaxGap(meters: Int?) {
        val live = state.live ?: return
        state.liveDialog = null
        if (!live.isOwner) return
        LiveCloud.writeMaxGap(live.code, meters) { ok -> if (!ok) state.say(R.string.live_error_rules) }
    }

    override fun goToStop(uid: String) {
        val stop = state.live?.stops?.firstOrNull { it.uid == uid } ?: return
        if (state.phase != NavPhase.IDLE) return
        val position = stop.point.toLatLng()
        dropPin(position, stop.placeName ?: stopTitle(stop))
        map.moveTo(position, MY_LOCATION_ZOOM)
    }

    override fun goToFriendPlace(uid: String) {
        val friend = state.live?.friends?.firstOrNull { it.uid == uid } ?: return
        val place = friend.place ?: return
        if (state.phase != NavPhase.IDLE) return
        val position = place.toLatLng()
        dropPin(position, friend.placeName)
        map.moveTo(position, MY_LOCATION_ZOOM)
    }

    /**
     * Tells the group what you're navigating to, the route there and when you'll arrive, or that
     * you aren't navigating. While you navigate it is sent again every minute, so your arrival
     * time stays fresh, or sooner when the route changes, unless that was less than a minute ago.
     */
    private fun publishPlan(force: Boolean = false) {
        val live = state.live ?: return
        if (!live.sharing) return
        val uid = LiveCloud.currentUid() ?: return
        val guiding = state.phase == NavPhase.GUIDING
        val now = System.currentTimeMillis()
        handler.removeCallbacks(sendPlanAgain)
        if (guiding) handler.postDelayed(sendPlanAgain, ROUTE_EVERY_MS)
        if (!force && guiding && now - lastRouteSent < ROUTE_EVERY_MS) return
        lastRouteSent = now
        val plan = when {
            !guiding -> Plan()
            else -> {
                val route = guide.routePoints()
                    ?.map { Point(it.latitude, it.longitude) }
                    ?.let { RouteLine.encode(RouteLine.thin(it)) }
                val place = heading.takeIf { state.liveGoal == null }
                val left = tripLeft()
                Plan(
                    goal = state.liveGoal ?: LiveGoal.PLACE,
                    target = following.takeIf { state.liveGoal == LiveGoal.FOLLOW },
                    placeName = place?.first,
                    place = place?.second,
                    route = route,
                    etaAt = left?.let { now + it.first * 1000L },
                    remainingM = left?.second,
                )
            }
        }
        LiveCloud.writePlan(live.code, uid, plan)
        state.live = live.copy(myEtaAt = myEtaAt())
    }

    override fun stopLive() {
        val live = state.live ?: return
        endLive(if (live.isOwner) R.string.live_you_stopped else R.string.live_you_left)
    }

    /** Sharing stopped from the notification, ran out, or failed. */
    private fun onSharingStopped() {
        if (state.live?.sharing == true) endLive(R.string.live_sharing_stopped, stopService = false)
    }

    private fun endLive(@StringRes message: Int?, stopService: Boolean = true) {
        unwatch?.invoke()
        unwatch = null
        resetSos()
        handler.removeCallbacks(liveExpiry)
        val live = state.live
        if (state.liveGoal != null && guide.isGuiding) guide.stop()
        if (state.liveGoal != null && state.phase == NavPhase.ROUTING) cancelRoute()
        state.liveGoal = null
        following = null
        throttle.reset()
        friendPoints = emptyMap()
        liveTarget = null
        handler.removeCallbacks(sendPlanAgain)
        handler.removeCallbacks(fadeFriends)
        mapFriends = emptyList()
        friendTimes = emptyMap()
        map.setFriends(emptyList())
        map.setStops(emptyList())
        map.setSos(emptyList())
        lastSession = null
        map.setMeetPoint(null)
        state.live = null
        state.groupOpen = false
        if (state.liveDialog == LiveDialog.EndGroup) state.liveDialog = null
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
        state.savedPlaces = saved.load() // An agent may have saved a place while Pinpoint was in the background.
        refreshSosChecks()
        refreshNotifications()
        // Sharing you started is still on, but Android stopped it while Pinpoint was closed.
        val live = state.live
        if (live != null && live.sharing && !LiveShareService.isRunning) LiveShareService.start(this)
    }

    override fun onPause() {
        navigationView.onPause()
        super.onPause()
    }

    override fun onStop() {
        if (state.access != LocationAccess.NONE) finder.lastKnown()?.let { rememberSeen(it.toLatLng()) }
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
        applyNightMode(newConfig)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        navigationView.onTrimMemory(level)
    }

    override fun onDestroy() {
        unwatch?.invoke()
        unwatch = null
        unwatchSos()
        NavInfoService.stopListening(turnListener)
        if (NavActionReceiver.onAction === navAction) NavActionReceiver.onAction = null
        handler.removeCallbacksAndMessages(null)
        if (LiveShareService.onStopped == ::onSharingStopped) LiveShareService.onStopped = null
        tts?.shutdown()
        tts = null
        navigationView.onDestroy()
        if (isFinishing) guide.release() else guide.detach()
        super.onDestroy()
    }

    companion object {
        /** Navigation an agent got ready: [EXTRA_LAT], [EXTRA_LNG], [EXTRA_NAME] and [EXTRA_MODE]. */
        const val ACTION_AGENT_NAVIGATE = "io.github.amandhakar.pinpoint.AGENT_NAVIGATE"
        /** Opens the question before ending the group for everyone. */
        const val ACTION_END_GROUP = "io.github.amandhakar.pinpoint.END_GROUP"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        const val EXTRA_NAME = "name"
        const val EXTRA_MODE = "mode"
        const val EXTRA_STOP_LATS = "stop_lats"
        const val EXTRA_STOP_LNGS = "stop_lngs"
        const val EXTRA_STOP_NAMES = "stop_names"
        private const val AGENT_NAV_DELAY_MS = 1_200L

        /** About a kilometre across on a phone: the destination with the 450 m around it where landmarks count. */
        private const val LANDMARK_PICK_ZOOM = 16.5f

        private const val KEY_ASKED_LOCATION = "asked_location"
        const val KEY_TRAVEL_MODE = "travel_mode"
        const val KEY_DRIVER_LANG = "driver_lang"
        const val KEY_MEETUP_SPOTS = "meetup_spots"
        const val KEY_MEETUP_ROUTES = "meetup_routes"
        const val KEY_EXACT_TWO_WHEELER = "meetup_exact_two_wheeler"
        const val KEY_SPOTS_QUOTA = "quota_spots"
        const val KEY_ROUTES_QUOTA = "quota_routes"
        const val KEY_STOPS_QUOTA = "quota_stops"
        const val STOPS_FRESH_MS = 30 * 60_000L

        /** How long the travel mode must stay put before meetup routes are fetched for it. */
        const val MODE_SETTLE_MS = 700L
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        const val KEY_SOS_ON = "sos_on"
        private const val KEY_SHOW_HINT = "show_hint"
        private const val KEY_LAST_SEEN = "last_seen"
        private const val CENTRING_TRIES = 6
        private const val CENTRING_RETRY_MS = 2_000L
        private const val KEY_MEETUP_PEOPLE = "meetup_people"
        private const val KEY_LIVE_GOAL = "live_goal"
        private const val KEY_FOLLOWING = "following"
        private const val LIVE_TIMEOUT_MS = 15_000L
        private const val FADE_CHECK_MS = 30_000L
        const val KEY_NAV_MUTED = "nav_muted"
        const val KEY_SOS_CONTACTS = "sos_contacts"

        /** flags/sos in the database: false turns the experimental SOS off for everyone. */
        const val SOS_FLAG = "sos"

        /** An SOS the database hasn't confirmed within this long is texted too. */
        const val SOS_TEXT_AFTER_MS = 10_000L
        const val MY_LOCATION_ZOOM = 16f
        /** Your own route to a meetup spot: Google's blue, like your dot. */
        val YOUR_ROUTE_COLOR = 0xFF1A73E8.toInt()
        /** Long enough for a card that just changed size to set the map's room. */
        const val CARD_SETTLE_MS = 350L
        const val SEARCH_DELAY_MS = 350L

        /** Closer than this to the friend you follow, or the middle, counts as having met. */
        const val MET_METERS = 150.0

        /** How often your route and arrival time are sent to the group while you navigate. */
        const val ROUTE_EVERY_MS = 60_000L

        fun Location.toLatLng() = LatLng(latitude, longitude)
        fun Point.toLatLng() = LatLng(lat, lng)
    }
}
