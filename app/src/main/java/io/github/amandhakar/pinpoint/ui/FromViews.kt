package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.RouteEta
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.places.Saved

/** The pin card's "From" row, and the route preview's time and distance under it. */
@Composable
internal fun FromSection(state: PinpointState, enabled: Boolean, actions: MapActions) {
    val preview = state.preview
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = actions::openFrom,
                enabled = enabled,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.from_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.routeFrom?.name ?: stringResource(R.string.from_my_location),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, Modifier.size(20.dp))
                }
            }
            if (preview == null && !state.previewBusy) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = actions::previewRoute, enabled = enabled) {
                    Text(stringResource(R.string.from_preview))
                }
            }
        }
        val problem = state.previewProblem
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            when {
                state.previewBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.from_loading), style = MaterialTheme.typography.bodySmall)
                }
                problem != null -> Text(
                    stringResource(problem),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                preview != null -> {
                    Text(
                        stringResource(
                            R.string.from_result,
                            RouteEta.durationText(preview.seconds),
                            RouteEta.distanceText(preview.meters),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    preview.stopSeconds?.let { seconds ->
                        val time = RouteEta.durationText(seconds)
                        // Under 100 m extra isn't worth a figure.
                        val far = preview.stopMeters?.takeIf { it >= 100 }
                        val added = if (far == null) time else stringResource(R.string.stops_time_and_distance, time, RouteEta.distanceText(far))
                        Text(
                            pluralStringResource(
                                R.plurals.stops_added,
                                state.addedStops.size,
                                state.addedStops.size,
                                added,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.travelMode == TravelMode.TWO_WHEELER && !state.meetupExactTwoWheeler) {
                        Text(
                            stringResource(R.string.meetup_two_wheeler_as_car),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Where the preview starts: My location, a saved place, a recent one, or a search. */
@Composable
internal fun FromSheet(state: PinpointState, actions: MapActions) {
    ActionSheet(
        onDismissRequest = actions::closeFrom,
        title = { Text(stringResource(R.string.from_title)) },
        text = {
            Column {
                StartRow(stringResource(R.string.from_my_location), null, { actions.chooseFrom(null) }) {
                    Icon(painterResource(R.drawable.ic_my_location), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                state.savedPlaces.forEach { saved ->
                    val name = savedTitle(saved)
                    StartRow(name, saved.place.address, { actions.chooseFrom(RouteStart(name, saved.point)) }) {
                        SavedIcon(saved.kind)
                    }
                }
                state.recentPlaces
                    .filter { place -> place.point?.let { Saved.at(state.savedPlaces, it) == null } == true }
                    .take(RECENT_STARTS)
                    .forEach { place ->
                        val point = place.point ?: return@forEach
                        StartRow(place.name, place.address, { actions.chooseFrom(RouteStart(place.name, point)) }) {
                            Icon(painterResource(R.drawable.ic_history), contentDescription = null)
                        }
                    }
                StartRow(stringResource(R.string.from_search), null, actions::searchFrom) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                }
            }
        },
        confirmButton = { TextButton(onClick = actions::closeFrom) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun StartRow(name: String, detail: String?, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val RECENT_STARTS = 5
