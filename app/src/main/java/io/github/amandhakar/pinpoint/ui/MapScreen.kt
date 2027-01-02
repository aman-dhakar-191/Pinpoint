package io.github.amandhakar.pinpoint.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.formatLatLng
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RouteEta
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.StopKind
import io.github.amandhakar.pinpoint.places.StopOption
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Everything a press on the map screen can ask for. MainActivity does the work. */
interface MapActions : PlaceDetailsActions {
    fun requestLocation()
    fun openLocationSettings()
    fun hideLocationCard()
    fun recenter()
    fun startNavigation()

    /** Puts the whole previewed route back in view. */
    fun fitPreview()

    /** The list of places to stop at on the previewed route. */
    fun openStops()
    fun chooseStopKind(kind: StopKind)
    fun closeStops()
    /** Shows a stop on the map, without changing the route yet. */
    fun previewStop(stop: StopOption)
    /** "Add to route" for the stop being shown. */
    fun confirmStop()
    fun cancelStopPreview()
    fun removeStop(stop: StopOption)

    /** "No" to the suggested stop. */
    fun dismissStop()

    /** While navigating: the "+ Stop" sheet. A null kind goes back to its four choices. */
    fun openNavStop()
    fun closeNavStop()
    fun chooseNavStopKind(kind: StopKind?)
    fun showNavSearch()
    fun navSearchChanged(query: String)
    fun pickNavPlace(place: Place)

    /** While navigating: leave out the next stop. */
    fun skipStop()

    /** Gives up on the route Pinpoint is waiting for. */
    fun cancelRoute()
    fun clearPin()

    /** End: stops navigating after a few seconds, unless [keepNavigating] is called first. */
    fun endNavigation()
    fun keepNavigating()

    /** Back while navigating: the mini window, or leave Pinpoint. Guidance goes on. */
    fun leaveWhileNavigating()

    /** Mutes or unmutes the spoken turns, for this and later trips. */
    fun toggleNavMute()

    fun openSearch()
    fun closeSearch()
    fun searchChanged(query: String)
    fun pickPlace(place: Place)
    fun clearRecentPlaces()

    /** Saves the pin as [kind], named [label] when it's not Home or Work. */
    fun savePin(kind: SavedKind, label: String)
    fun removeSaved(saved: SavedPlace)
    fun renameSaved(saved: SavedPlace, label: String)

    /** Searches for a place to save as Home or Work; the next place picked is saved. */
    fun chooseSavedPlace(kind: SavedKind)

    /** Drops the pin on [saved] and shows it, without navigating yet. */
    fun showSaved(saved: SavedPlace)

    /** Drops the pin on [saved] and starts navigating there straight away. */
    fun goToSaved(saved: SavedPlace)
    fun chooseTravelMode(mode: TravelMode)

    /** Opens the pin card's list of starts for the route preview. */
    fun openFrom()
    fun closeFrom()

    /** Previews the route from [start], or from My location when null. */
    fun chooseFrom(start: RouteStart?)

    /** Searches for a start; the next place picked is previewed from. */
    fun searchFrom()
    fun previewRoute()

    /** How much of the map the overlay covers at the top and bottom, in pixels. */
    fun overlayInsets(top: Int, bottom: Int)

    /** Opens AI agents (tools for agent apps). */
    fun openAgentSettings()

    /** Tell the driver: finds a well-known landmark near the pin and a line to say. */
    fun openDriver()
    fun closeDriver()

    /** Picks option [index], or -1 for the user's own landmark. */
    fun chooseLandmark(index: Int)
    fun chooseDriverLang(lang: DriverLang)
    fun showDriverBig(show: Boolean)
    fun copyDriverLine()
    fun speakDriverLine()
    fun saveOwnLandmark(text: String)
    fun removeOwnLandmark()

    /** Steps the sheet aside so the user can long-press their landmark on the map. */
    fun markLandmarkOnMap()
    fun cancelMarkLandmark()

    /** Saves the picked spot as a landmark called [name] and goes back to the sheet. */
    fun saveMarkedLandmark(name: String)

    /** Forgets option [index], one the user marked. */
    fun removeMarkedLandmark(index: Int)
}

/** Lets sheets, which sit in their own window, show the same messages and their Undo. */
val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

/** What the bottom of the map shows. */
private enum class BottomMode { DOCK, PIN, ARRIVED, NONE }

/**
 * Everything drawn on top of the map. The map itself (the Navigation SDK's view) sits underneath
 * in a plain Android layout; taps that land on no card or button go through to it.
 */
@Composable
fun MapOverlay(
    state: PinpointState,
    hasMapsKey: Boolean,
    actions: MapActions,
    liveActions: LiveActions,
    meetupActions: MeetupActions,
) {
    if (state.inPip) {
        // The mini window while navigating in another app: just the next turn.
        PipTurnView(state)
        return
    }
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessages(state, snackbar)

    val guiding = state.phase == NavPhase.GUIDING
    val picking = state.meetupPick?.onMap == true
    BackHandler(enabled = guiding) { actions.leaveWhileNavigating() }
    BackHandler(enabled = !guiding && state.pin != null && !state.searching) {
        if (state.phase == NavPhase.ROUTING) actions.cancelRoute() else actions.clearPin()
    }
    BackHandler(enabled = state.driverMarking) { actions.cancelMarkLandmark() }
    BackHandler(enabled = picking) { meetupActions.cancelFriendPick() }
    BackHandler(enabled = state.stopPreview != null) { actions.cancelStopPreview() }

    val topHeight = remember { intArrayOf(0) }
    val bottomHeight = remember { intArrayOf(0) }
    fun report() = actions.overlayInsets(topHeight[0], bottomHeight[0])

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Box(Modifier.fillMaxSize()) {
            if (!guiding) {
                // The home controls hang from the top; a place's card still comes up from the bottom.
                val atHome = hasMapsKey && state.pin == null && !picking && !state.driverMarking
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged {
                            topHeight[0] = it.height
                            report()
                        },
                ) {
                    AnimatedVisibility(
                        visible = atHome,
                        enter = slideInVertically(moveSpring()) { -it / 3 } + fadeIn(),
                        exit = fadeOut(tween(90)),
                    ) { HomePanel(state, actions, liveActions, meetupActions) }
                    Column(
                        (if (atHome) Modifier else Modifier.statusBarsPadding())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.meetupPick?.takeIf { it.onMap }?.let { MeetupPickBanner(it, meetupActions) }
                        if (state.driverMarking) MarkLandmarkBanner(actions)
                        if (!hasMapsKey) {
                            InfoCard(
                                title = stringResource(R.string.missing_key_title),
                                body = stringResource(R.string.missing_key_body),
                            )
                        }
                        if (!state.locationCardHidden) LocationCard(state, actions)
                    }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    if (!state.searching) SnackbarHost(snackbar)
                    Column(
                        Modifier.fillMaxWidth().onSizeChanged {
                            bottomHeight[0] = it.height
                            report()
                        },
                    ) {
                        BottomArea(state, hasMapsKey, actions, liveActions, meetupActions, picking)
                    }
                }
            }

            // While navigating, End, mute and the group bar sit in the Navigation SDK's own control
            // slot (see NavControls), so they never cover Google's buttons.
            AnimatedVisibility(
                visible = state.searching,
                enter = slideInVertically(moveSpring()) { it / 5 } + fadeIn(),
                exit = fadeOut(),
            ) { SearchPanel(state, actions) }

            if (guiding) {
                state.stopPreview?.let {
                    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)) {
                        StopPreviewCard(it, actions)
                    }
                }
            }

            if (state.searching || guiding) {
                SnackbarHost(
                    snackbar,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = if (!guiding) 0.dp else if (state.live == null) 176.dp else 240.dp),
                )
            }
        }

        LaunchedEffect(guiding) {
            // During guidance the Navigation SDK lays out its own header and footer.
            if (guiding) actions.overlayInsets(0, 0) else report()
        }

        state.driver?.takeIf { !state.driverMarking }?.let { DriverSheet(it, state, actions) }
        state.landmarkDraft?.let { NameLandmarkDialog(it, actions) }
        if (state.groupOpen) state.live?.let { GroupSheet(it, state, liveActions) }
        if (guiding) state.navStop?.let { NavStopSheet(it, state, actions) }
        LiveDialogs(state, liveActions)
        if (state.fromPicking && state.pin != null) FromSheet(state, actions)
        if (state.pin != null) state.stopSheet?.let { StopSheet(it, state, actions) }
        if (state.meetupOpen) MeetupSheet(state, meetupActions)
        if (state.meetupAdding) AddMeetupFriendDialog(state, meetupActions)
    }
}

/** Shows the latest message, once, with Undo when it has one. */
@Composable
private fun SnackbarMessages(state: PinpointState, snackbar: SnackbarHostState) {
    val message = state.message ?: return
    val text = if (message.arg != null) stringResource(message.text, message.arg) else stringResource(message.text)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(message.id) {
        val result = snackbar.showSnackbar(
            text,
            actionLabel = undo.takeIf { message.undo != null },
            duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
        state.shown(message.id)
    }
}

/** Buttons over the map, then the dock, the pin's card or the arrival card. */
@Composable
private fun BottomArea(
    state: PinpointState,
    hasMapsKey: Boolean,
    actions: MapActions,
    liveActions: LiveActions,
    meetupActions: MeetupActions,
    picking: Boolean,
) {
    if (!hasMapsKey) return
    // A stop being shown takes the card's place, so the map has room for it.
    state.stopPreview?.let {
        Box(Modifier.navigationBarsPadding().padding(12.dp)) { StopPreviewCard(it, actions) }
        return
    }
    val pin = state.pin
    val mode = when {
        state.driverMarking || picking -> BottomMode.NONE
        pin != null && state.arrived -> BottomMode.ARRIVED
        pin != null -> BottomMode.PIN
        else -> BottomMode.DOCK
    }
    // Kept so a card that is leaving still has its place to draw.
    var lastPin by remember { mutableStateOf(pin) }
    if (pin != null) lastPin = pin

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
    ) {
        if (mode == BottomMode.PIN) {
            FloatingActionButton(
                onClick = actions::openSearch,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) { Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.search_hint)) }
        }
        FloatingActionButton(
            onClick = actions::recenter,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) { Icon(painterResource(R.drawable.ic_my_location), contentDescription = stringResource(R.string.my_location)) }
    }

    AnimatedContent(
        targetState = mode,
        transitionSpec = { (slideInVertically(moveSpring()) { it / 3 } + fadeIn()) togetherWith fadeOut(tween(90)) },
        label = "bottom",
    ) { shown ->
        val at = lastPin
        when (shown) {
            // Home has nothing down here but the re-centre button above; its controls are at the top.
            BottomMode.DOCK -> Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
            BottomMode.PIN -> if (at != null) {
                Column {
                    state.live?.let { live ->
                        GroupBar(
                            live,
                            state,
                            liveActions,
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                            onOpen = { state.groupOpen = true },
                        )
                    }
                    PinCard(state, at.latitude, at.longitude, actions)
                }
            }
            BottomMode.ARRIVED -> ArrivalCard(state, actions)
            BottomMode.NONE -> Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
        }
    }
}

/** A sheet resting on the bottom edge, where the thumb is. */
@Composable
private fun BottomSheetSurface(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** A panel hanging from the top edge, under the status bar. */
@Composable
private fun TopPanelSurface(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** Search, saved places, Meetup and Friends, in one card at the top. */
@Composable
private fun HomePanel(state: PinpointState, actions: MapActions, liveActions: LiveActions, meetupActions: MeetupActions) {
    TopPanelSurface {
        if (state.showHint) {
            Text(
                stringResource(R.string.long_press_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        SearchBar(onClick = actions::openSearch, onSettings = actions::openAgentSettings)
        state.live?.let { live ->
            GroupBar(live, state, liveActions, Modifier.fillMaxWidth(), onOpen = { state.groupOpen = true })
        }
        if (state.savedPlaces.isNotEmpty()) SavedShortcuts(state.savedPlaces, actions::showSaved)
        if (state.live == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Planning a meetup needs no live sharing, just everyone's starting point.
                DockButton(stringResource(R.string.meetup_open), rememberVectorPainter(Icons.Rounded.Place), meetupActions::openMeetup, Modifier.weight(1f))
                if (state.liveAvailable) {
                    DockButton(stringResource(R.string.friends), painterResource(R.drawable.ic_group), liveActions::openLive, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DockButton(label: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = onClick, modifier = modifier.heightIn(min = 52.dp).pressShrink()) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit, onSettings: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().height(52.dp).pressShrink(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.agent_open))
            }
        }
    }
}

@Composable
private fun LocationCard(state: PinpointState, actions: MapActions) {
    when {
        state.access == LocationAccess.NONE -> InfoCard(
            title = stringResource(R.string.location_needed_title),
            body = stringResource(
                if (state.mustUseSettings) R.string.location_blocked_body else R.string.location_needed_body,
            ),
            action = stringResource(if (state.mustUseSettings) R.string.open_settings else R.string.allow_location),
            onAction = actions::requestLocation,
            onDismiss = actions::hideLocationCard,
        )
        !state.locationOn -> InfoCard(
            title = stringResource(R.string.location_off_title),
            body = stringResource(R.string.location_off_body),
            action = stringResource(R.string.turn_on),
            onAction = actions::openLocationSettings,
            onDismiss = actions::hideLocationCard,
        )
        state.access == LocationAccess.APPROXIMATE -> InfoCard(
            title = stringResource(R.string.location_approximate_title),
            body = stringResource(R.string.location_approximate_body),
            action = stringResource(if (state.mustUseSettings) R.string.open_settings else R.string.use_precise),
            onAction = actions::requestLocation,
            onDismiss = actions::hideLocationCard,
        )
    }
}

@Composable
internal fun InfoCard(
    title: String,
    body: String,
    action: String? = null,
    onAction: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (onDismiss != null) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_now)) }
                    }
                    Button(onClick = onAction) { Text(action) }
                }
            }
        }
    }
}

private const val SHEET_SETTLE_MS = 300L

/** The small card's one line: the previewed time and distance, or how far the place is. */
@Composable
private fun SmallPinLine(state: PinpointState) {
    val preview = state.preview
    val line = when {
        preview != null -> {
            val trip = stringResource(
                R.string.from_result,
                RouteEta.durationText(preview.seconds),
                RouteEta.distanceText(preview.meters),
            )
            val stops = state.addedStops.size
            if (stops == 0) trip else trip + " · " + pluralStringResource(R.plurals.stops_count, stops, stops)
        }
        state.previewBusy -> stringResource(R.string.from_loading)
        else -> state.pinDistance?.let { distanceText(it) }
    } ?: return
    Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun StartButton(state: PinpointState, routing: Boolean, actions: MapActions) {
    Button(
        onClick = { if (routing) actions.cancelRoute() else actions.startNavigation() },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).pressShrink(),
    ) {
        if (routing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.finding_route) + " · " + stringResource(R.string.cancel))
        } else {
            Icon(painterResource(R.drawable.ic_navigation), contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (state.routeFrom == null) R.string.start_navigation else R.string.from_start_here))
        }
    }
}

@Composable
private fun PinCard(state: PinpointState, lat: Double, lng: Double, actions: MapActions) {
    val routing = state.phase == NavPhase.ROUTING
    val savedHere = Saved.at(state.savedPlaces, Point(lat, lng))
    var saving by rememberSaveable { mutableStateOf(false) }
    if (saving) {
        SaveDialog(
            pinName = state.pinName,
            existing = savedHere,
            saved = state.savedPlaces,
            onSave = { kind, label ->
                saving = false
                actions.savePin(kind, label)
            },
            onRemove = {
                saving = false
                actions.removeSaved(it)
            },
            onDismiss = { saving = false },
        )
    }
    val title = savedHere?.let { savedTitle(it) } ?: state.pinName ?: stringResource(R.string.dropped_pin)
    // A sheet that opens short: the place and its buttons. Drag it up, or tap the handle, for
    // photos and details, which scroll above the buttons so Start never leaves the screen. Drag it
    // down to leave only the name, the time and Start, with the map in view.
    var open by rememberSaveable(lat, lng) { mutableStateOf(false) }
    var small by rememberSaveable(lat, lng) { mutableStateOf(false) }
    // The map has more or less room now, so the previewed route is fitted into it again.
    LaunchedEffect(small) {
        delay(SHEET_SETTLE_MS)
        actions.fitPreview()
    }
    var dragged by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 32.dp.toPx() }
    val drag = Modifier.draggable(
        rememberDraggableState { dragged += it },
        Orientation.Vertical,
        onDragStarted = { dragged = 0f },
        onDragStopped = {
            if (dragged < -threshold) {
                if (small) small = false else open = true
            } else if (dragged > threshold) {
                if (open) open = false else small = true
            }
        },
    )
    // Stops take room above Start, so the details give some up.
    val stopsShown = state.stopCard != null || state.addedStops.isNotEmpty()
    val openShare = if (stopsShown) 0.2f else 0.36f
    val middleMax = (LocalConfiguration.current.screenHeightDp * if (open) openShare else 0.16f).dp
    BottomSheetSurface {
        val toggleLabel = stringResource(if (open) R.string.pin_collapse else R.string.pin_expand)
        val toggle: () -> Unit = {
            if (small) {
                small = false
            } else {
                open = !open
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .then(drag)
                .clickable(onClickLabel = toggleLabel, onClick = toggle)
                .semantics { contentDescription = toggleLabel }
                .height(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(32.dp).height(4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        }
        if (small) {
            Row(drag.clickable(onClickLabel = toggleLabel, onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    SmallPinLine(state)
                }
                IconButton(onClick = { if (routing) actions.cancelRoute() else actions.clearPin() }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(if (routing) R.string.cancel else R.string.close_pin))
                }
            }
            StartButton(state, routing, actions)
            return@BottomSheetSurface
        }
        Row(drag, verticalAlignment = Alignment.Top) {
            val photo = state.pinDetails?.photos?.firstOrNull()?.let { actions.cachedPhoto(it) }
            Box(
                Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) {
                    Image(photo.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else if (savedHere != null) {
                    SavedIcon(savedHere.kind, tint = MaterialTheme.colorScheme.primary)
                } else {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    state.pinAddress ?: formatLatLng(lat, lng),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // The straight-line distance is from you, so it steps aside for another start.
                state.pinDistance?.takeIf { state.routeFrom == null }?.let {
                    Text(
                        distanceText(it),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                state.pinDetails?.let { PlaceSummaryLine(it) }
            }
            IconButton(onClick = { if (routing) actions.cancelRoute() else actions.clearPin() }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(if (routing) R.string.cancel else R.string.close_pin))
            }
        }
        FromSection(state, enabled = !routing, actions)
        // Routes to a meetup spot show straight away; photos and details once the sheet is up.
        if (open || state.meetupRouteSpot != null) {
            Column(Modifier.animateContentSize(moveSpring()).heightIn(max = middleMax).verticalScroll(rememberScrollState())) {
                MeetupRouteList(state)
                if (open) PlaceDetailsSection(state, actions)
            }
        }
        TravelModeChips(state.travelMode, enabled = !routing, onSelect = actions::chooseTravelMode)
        StopsSection(state, enabled = !routing, actions)
        StartButton(state, routing, actions)
        // Turn-by-turn follows the phone, whatever start the preview used.
        state.routeFrom?.takeIf { !routing }?.let {
            Text(
                stringResource(R.string.from_start_note, it.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { saving = true }, enabled = !routing, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                if (savedHere != null) {
                    SavedIcon(savedHere.kind, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
                } else {
                    Icon(Icons.Rounded.Star, contentDescription = null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (savedHere == null) R.string.save else R.string.saved_edit), maxLines = 1)
            }
            FilledTonalButton(onClick = actions::openDriver, enabled = !routing, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Rounded.Person, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.driver_open), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Dragging the card up does the same; the button is there to be seen.
        if (!open && state.pinPlaceId != null) {
            TextButton(
                onClick = { open = true },
                modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pin_details_button))
            }
        }
    }
}

/** You got there: the place, Done, and Tell the driver while you're still in the cab. */
@Composable
private fun ArrivalCard(state: PinpointState, actions: MapActions) {
    BottomSheetSurface {
        Text(
            stringResource(R.string.arrival_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        state.pinName?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = actions::clearPin, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).pressShrink()) {
            Text(stringResource(R.string.done))
        }
        FilledTonalButton(onClick = actions::openDriver, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Person, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.driver_open))
        }
    }
}

/** Saved places as one-tap chips. A tap shows the place; Start navigates. */
@Composable
private fun SavedShortcuts(saved: List<SavedPlace>, onShow: (SavedPlace) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Saved.sorted(saved), key = { it.id }) { place ->
            val title = savedTitle(place)
            AssistChip(
                onClick = { onShow(place) },
                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { SavedIcon(place.kind, tint = MaterialTheme.colorScheme.primary, size = 18.dp) },
                shape = CircleShape,
                colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = null,
                modifier = Modifier.heightIn(min = 40.dp),
            )
        }
    }
}

@Composable
internal fun distanceText(meters: Double): String =
    if (meters < 1000) {
        stringResource(R.string.distance_m, ((meters / 10).roundToInt() * 10).coerceAtLeast(10))
    } else {
        stringResource(R.string.distance_km, String.format("%.1f", meters / 1000))
    }
