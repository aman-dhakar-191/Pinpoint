package io.github.amandhakar.pinpoint.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.formatLatLng
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import kotlin.math.roundToInt

/** Everything a press on the map screen can ask for. MainActivity does the work. */
interface MapActions : PlaceDetailsActions {
    fun requestLocation()
    fun openLocationSettings()
    fun hideLocationCard()
    fun recenter()
    fun startNavigation()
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
    val message = state.message
    val messageText = message?.let { stringResource(it.text) }
    LaunchedEffect(message) {
        if (messageText != null) snackbar.showSnackbar(messageText)
    }

    val guiding = state.phase == NavPhase.GUIDING
    BackHandler(enabled = guiding) { actions.leaveWhileNavigating() }
    BackHandler(enabled = !guiding && state.pin != null && !state.searching) { actions.clearPin() }
    BackHandler(enabled = state.driverMarking) { actions.cancelMarkLandmark() }

    val topHeight = remember { intArrayOf(0) }
    val bottomHeight = remember { intArrayOf(0) }
    fun report() = actions.overlayInsets(topHeight[0], bottomHeight[0])

    Box(Modifier.fillMaxSize()) {
        if (!guiding) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .onSizeChanged {
                        topHeight[0] = it.height
                        report()
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.meetupPick?.takeIf { it.onMap }?.let { MeetupPickBanner(it, meetupActions) }
                if (state.driverMarking) MarkLandmarkBanner(actions)
                if (hasMapsKey) SearchBar(onClick = actions::openSearch, onSettings = actions::openAgentSettings)
                if (hasMapsKey && state.savedPlaces.isNotEmpty() && state.live == null) {
                    SavedShortcuts(state.savedPlaces, actions::showSaved)
                }
                if (!hasMapsKey) {
                    InfoCard(
                        title = stringResource(R.string.missing_key_title),
                        body = stringResource(R.string.missing_key_body),
                    )
                }
                if (!state.locationCardHidden) LocationCard(state, actions)
                state.live?.let { live ->
                    // Over a pin the card folds to one line, so the two never cover each other.
                    if (state.pin != null) {
                        GroupBar(live, state, liveActions, onOpen = { state.groupOpen = true })
                    } else if (state.liveFolded) {
                        GroupBar(live, state, liveActions, onOpen = { state.liveFolded = false })
                    } else {
                        LiveCard(live, state, liveActions, onFold = { state.liveFolded = true })
                    }
                }
            }
        }

        // While navigating, End, mute and the group bar sit in the Navigation SDK's own control
        // slot (see NavControls), so they never cover Google's buttons.
        if (!guiding) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .onSizeChanged {
                        bottomHeight[0] = it.height
                        report()
                    },
                horizontalAlignment = Alignment.End,
            ) {
                val pin = state.pin
                if (pin == null && !state.droppedAPin && hasMapsKey) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            stringResource(R.string.long_press_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                // With a pin up, its card gets the room: Meetup and Friends come back when it closes.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Planning a meetup needs no live sharing, just everyone's starting point.
                        if (hasMapsKey && state.live == null && pin == null) {
                            ExtendedFloatingActionButton(
                                onClick = meetupActions::openMeetup,
                                icon = { Icon(Icons.Filled.Place, contentDescription = null) },
                                text = { Text(stringResource(R.string.meetup_open)) },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (state.liveAvailable && state.live == null && pin == null) {
                            ExtendedFloatingActionButton(
                                onClick = liveActions::openLive,
                                icon = { Icon(painterResource(R.drawable.ic_group), contentDescription = null) },
                                text = { Text(stringResource(R.string.friends)) },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    FloatingActionButton(
                        onClick = actions::recenter,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Icon(painterResource(R.drawable.ic_my_location), contentDescription = stringResource(R.string.my_location))
                    }
                }
                if (pin != null) {
                    Spacer(Modifier.height(12.dp))
                    PinCard(state, pin.latitude, pin.longitude, actions)
                }
            }
        }

        if (state.searching) SearchPanel(state, actions)

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (!guiding) 0.dp else if (state.live == null) 176.dp else 240.dp),
        )
    }

    LaunchedEffect(guiding) {
        // During guidance the Navigation SDK lays out its own header and footer.
        if (guiding) actions.overlayInsets(0, 0) else report()
    }

    state.driver?.takeIf { !state.driverMarking }?.let { DriverSheet(it, state, actions) }
    state.landmarkDraft?.let { NameLandmarkDialog(it, actions) }
    if (state.groupOpen) state.live?.let { GroupSheet(it, state, liveActions) }
    LiveDialogs(state, liveActions)
    if (state.meetupOpen) MeetupSheet(state, meetupActions)
    if (state.meetupAdding) AddMeetupFriendDialog(state, meetupActions)
}

@Composable
private fun SearchBar(onClick: () -> Unit, onSettings: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.agent_open))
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
    Card(Modifier.fillMaxWidth()) {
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
    // photos and details, which scroll above the buttons so Start never leaves the screen.
    var open by rememberSaveable(lat, lng) { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 32.dp.toPx() }
    val drag = Modifier.draggable(
        rememberDraggableState { dragged += it },
        Orientation.Vertical,
        onDragStarted = { dragged = 0f },
        onDragStopped = {
            if (dragged < -threshold) open = true else if (dragged > threshold) open = false
        },
    )
    val middleMax = (LocalConfiguration.current.screenHeightDp * if (open) 0.36f else 0.16f).dp
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 12.dp)) {
            val toggleLabel = stringResource(if (open) R.string.pin_collapse else R.string.pin_expand)
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(drag)
                    .clickable(onClickLabel = toggleLabel) { open = !open }
                    .semantics { contentDescription = toggleLabel }
                    .height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(32.dp).height(4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
            }
            Row(drag, verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 12.dp)) {
                    if (savedHere != null) {
                        SavedIcon(savedHere.kind, tint = MaterialTheme.colorScheme.primary)
                    } else {
                        Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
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
                    state.pinDistance?.let {
                        Text(
                            distanceText(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    state.pinDetails?.let { PlaceSummaryLine(it) }
                }
                IconButton(onClick = actions::clearPin, enabled = !routing) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close_pin))
                }
            }
            // Routes to a meetup spot show straight away; photos and details once the sheet is up.
            if (open || state.meetupRouteSpot != null) {
                Column(Modifier.padding(end = 12.dp).heightIn(max = middleMax).verticalScroll(rememberScrollState())) {
                    MeetupRouteList(state)
                    if (open) PlaceDetailsSection(state, actions)
                }
            }
            Column(Modifier.padding(end = 12.dp)) {
                Spacer(Modifier.height(8.dp))
                TravelModeChips(state.travelMode, enabled = !routing, onSelect = actions::chooseTravelMode)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { saving = true }, enabled = !routing, modifier = Modifier.heightIn(min = 48.dp)) {
                        if (savedHere != null) {
                            SavedIcon(savedHere.kind, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
                        } else {
                            Icon(Icons.Filled.Star, contentDescription = null, Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (savedHere == null) R.string.save else R.string.saved_edit))
                    }
                    Button(
                        onClick = actions::startNavigation,
                        enabled = !routing,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        if (routing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.finding_route))
                        } else {
                            Icon(painterResource(R.drawable.ic_navigation), contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.start_navigation))
                        }
                    }
                }
                Row {
                    TextButton(onClick = actions::openDriver, enabled = !routing, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Person, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.driver_open))
                    }
                    if (!open && state.pinPlaceId != null) {
                        TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.Info, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.pin_details_button))
                        }
                    }
                }
            }
        }
    }
}

/** Saved places as one-tap chips under the search bar. A tap shows the place; Start navigates. */
@Composable
private fun SavedShortcuts(saved: List<SavedPlace>, onShow: (SavedPlace) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Saved.sorted(saved), key = { it.id }) { place ->
            val title = savedTitle(place)
            AssistChip(
                onClick = { onShow(place) },
                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { SavedIcon(place.kind, tint = MaterialTheme.colorScheme.primary, size = 18.dp) },
                colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                elevation = AssistChipDefaults.assistChipElevation(elevation = 2.dp),
                border = null,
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
