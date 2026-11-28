package io.github.amandhakar.pinpoint.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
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
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import kotlin.math.roundToInt

/** Everything a press on the map screen can ask for. MainActivity does the work. */
interface MapActions {
    fun requestLocation()
    fun openLocationSettings()
    fun hideLocationCard()
    fun recenter()
    fun startNavigation()
    fun clearPin()
    fun endNavigation()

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

    /** Drops the pin on [saved] and starts navigating there straight away. */
    fun goToSaved(saved: SavedPlace)
    fun chooseTravelMode(mode: TravelMode)

    /** How much of the map the overlay covers at the top and bottom, in pixels. */
    fun overlayInsets(top: Int, bottom: Int)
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
) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.message
    val messageText = message?.let { stringResource(it.text) }
    LaunchedEffect(message) {
        if (messageText != null) snackbar.showSnackbar(messageText)
    }

    val guiding = state.phase == NavPhase.GUIDING
    BackHandler(enabled = guiding) { actions.endNavigation() }
    BackHandler(enabled = !guiding && state.pin != null && !state.searching) { actions.clearPin() }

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
                if (hasMapsKey) SearchBar(onClick = actions::openSearch)
                if (!hasMapsKey) {
                    InfoCard(
                        title = stringResource(R.string.missing_key_title),
                        body = stringResource(R.string.missing_key_body),
                    )
                }
                if (!state.locationCardHidden) LocationCard(state, actions)
                state.live?.let { LiveCard(it, liveActions) }
            }
        }

        if (guiding) {
            ExtendedFloatingActionButton(
                onClick = actions::endNavigation,
                icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                text = { Text(stringResource(R.string.end_navigation)) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 112.dp),
            )
        } else {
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
                if (state.liveAvailable && state.live == null) {
                    SmallFloatingActionButton(onClick = liveActions::openLive) {
                        Icon(Icons.Filled.Person, contentDescription = stringResource(R.string.people))
                    }
                    Spacer(Modifier.height(12.dp))
                }
                FloatingActionButton(onClick = actions::recenter) {
                    Icon(Icons.Filled.LocationOn, contentDescription = stringResource(R.string.my_location))
                }
                Spacer(Modifier.height(12.dp))
                val pin = state.pin
                if (pin != null) {
                    PinCard(state, pin.latitude, pin.longitude, actions)
                } else if (!state.droppedAPin && hasMapsKey) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            stringResource(R.string.long_press_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        if (state.searching) SearchPanel(state, actions)

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (guiding) 112.dp else 0.dp),
        )
    }

    LaunchedEffect(guiding) {
        // During guidance the Navigation SDK lays out its own header and footer.
        if (guiding) actions.overlayInsets(0, 0) else report()
    }

    LiveDialogs(state, liveActions)
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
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
            )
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
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (savedHere != null) {
                    SavedIcon(savedHere.kind, tint = MaterialTheme.colorScheme.primary)
                } else {
                    Icon(Icons.Filled.Place, contentDescription = null)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        savedHere?.let { savedTitle(it) } ?: state.pinName ?: stringResource(R.string.dropped_pin),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        state.pinAddress ?: formatLatLng(lat, lng),
                        style = MaterialTheme.typography.bodySmall,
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
                }
            }
            Spacer(Modifier.height(12.dp))
            TravelModeChips(state.travelMode, enabled = !routing, onSelect = actions::chooseTravelMode)
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { saving = true }, enabled = !routing) {
                    Text(stringResource(if (savedHere == null) R.string.save else R.string.saved_edit))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = actions::clearPin, enabled = !routing) { Text(stringResource(R.string.clear_pin)) }
                Button(onClick = actions::startNavigation, enabled = !routing) {
                    if (routing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.finding_route))
                    } else {
                        Text(stringResource(R.string.start_navigation))
                    }
                }
            }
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
