package io.github.amandhakar.pinpoint.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.libraries.navigation.NavigationView
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.location.formatLatLng

/** Everything a press on the map screen can ask for. MainActivity does the work. */
interface MapActions {
    fun requestLocation()
    fun openLocationSettings()
    fun hideLocationCard()
    fun recenter()
    fun startNavigation()
    fun clearPin()
    fun endNavigation()
}

@Composable
fun MapScreen(
    navigationView: NavigationView,
    state: PinpointState,
    hasMapsKey: Boolean,
    actions: MapActions,
) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.message
    val messageText = message?.let { stringResource(it.text) }
    LaunchedEffect(message) {
        if (messageText != null) snackbar.showSnackbar(messageText)
    }

    BackHandler(enabled = state.phase == NavPhase.GUIDING) { actions.endNavigation() }
    BackHandler(enabled = state.phase == NavPhase.IDLE && state.pin != null) { actions.clearPin() }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        AndroidView(factory = { navigationView }, modifier = Modifier.fillMaxSize())

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!hasMapsKey) {
                InfoCard(
                    title = stringResource(R.string.missing_key_title),
                    body = stringResource(R.string.missing_key_body),
                )
            }
            if (state.phase != NavPhase.GUIDING && !state.locationCardHidden) {
                LocationCard(state, actions)
            }
        }

        if (state.phase == NavPhase.GUIDING) {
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
                    .padding(16.dp),
                horizontalAlignment = Alignment.End,
            ) {
                FloatingActionButton(onClick = actions::recenter) {
                    Icon(Icons.Filled.LocationOn, contentDescription = stringResource(R.string.my_location))
                }
                Spacer(Modifier.height(12.dp))
                val pin = state.pin
                if (pin != null) {
                    PinCard(
                        coordinates = formatLatLng(pin.latitude, pin.longitude),
                        routing = state.phase == NavPhase.ROUTING,
                        onStart = actions::startNavigation,
                        onClear = actions::clearPin,
                    )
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

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (state.phase == NavPhase.GUIDING) 112.dp else 0.dp),
        )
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
private fun InfoCard(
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
private fun PinCard(coordinates: String, routing: Boolean, onStart: () -> Unit, onClear: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Place, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.dropped_pin), style = MaterialTheme.typography.titleMedium)
                    Text(coordinates, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onClear, enabled = !routing) { Text(stringResource(R.string.clear_pin)) }
                Button(onClick = onStart, enabled = !routing) {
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
