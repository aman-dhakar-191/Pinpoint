package io.github.amandhakar.pinpoint.ui

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.RouteEta
import io.github.amandhakar.pinpoint.places.MAX_STOPS
import io.github.amandhakar.pinpoint.places.Meal
import io.github.amandhakar.pinpoint.places.StopKind
import io.github.amandhakar.pinpoint.places.StopOption
import java.util.Date

/** Stops on the way, above Start: the ones added, then one suggestion or "Add a stop". */
@Composable
internal fun StopsSection(state: PinpointState, enabled: Boolean, actions: MapActions) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.addedStops.forEachIndexed { index, stop ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Place, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.stop_via, stop.name),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // From the route through the stops, so it follows their order and the travel mode.
                    state.preview?.stopsAt?.getOrNull(index)?.let {
                        Text(
                            stringResource(R.string.stop_from_start, RouteEta.distanceText(it)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { actions.removeStop(stop) }, enabled = enabled) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.stop_remove, stop.name))
                }
            }
        }
        val card = state.stopCard
        when {
            state.stopCardBusy -> Busy(stringResource(R.string.stops_looking))
            card != null && state.addedStops.isEmpty() -> SuggestionCard(card, state, enabled, actions)
            state.stopsOffered && state.addedStops.size < MAX_STOPS -> TextButton(onClick = actions::openStops, enabled = enabled) {
                Icon(Icons.Rounded.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.stop_add_one))
            }
        }
    }
}

@Composable
private fun SuggestionCard(card: StopCard, state: PinpointState, enabled: Boolean, actions: MapActions) {
    val option = card.option
    val time = clockTime(state.stopDepartMs + option.toSeconds * 1000)
    val headline = when (card.plan.kind) {
        StopKind.FOOD -> when (card.plan.meal) {
            Meal.BREAKFAST -> stringResource(R.string.stop_breakfast, time)
            Meal.LUNCH -> stringResource(R.string.stop_lunch, time)
            Meal.DINNER -> stringResource(R.string.stop_dinner, time)
            null -> stringResource(R.string.stop_food_at, time)
        }
        StopKind.CHAI -> stringResource(R.string.stop_chai, time)
        StopKind.FUEL -> stringResource(R.string.stop_break, time)
        StopKind.TOILET -> stringResource(R.string.stop_toilet_at, time)
        StopKind.STAY -> stringResource(R.string.stop_stay, time)
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)) {
            Text(headline, style = MaterialTheme.typography.titleSmall)
            Text(option.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(facts(option), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { actions.previewStop(option) }, enabled = enabled) { Text(stringResource(R.string.stop_show_on_map)) }
                TextButton(onClick = actions::openStops, enabled = enabled) { Text(stringResource(R.string.stop_others)) }
                TextButton(onClick = actions::dismissStop, enabled = enabled) { Text(stringResource(R.string.stop_no)) }
            }
        }
    }
}

/** The stop shown on the map: what it adds, and the choice to add it. Big targets, for a halt. */
@Composable
internal fun StopPreviewCard(preview: StopPreviewUi, actions: MapActions) {
    val option = preview.option
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(option.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            option.toMeters?.let {
                Text(stringResource(R.string.stop_ahead, RouteEta.distanceText(it)), style = MaterialTheme.typography.bodyMedium)
            }
            val seconds = preview.extraSeconds
            val meters = preview.extraMeters
            when {
                preview.busy -> Busy(stringResource(R.string.stop_detour_checking))
                seconds != null && meters != null -> Text(
                    stringResource(R.string.stop_detour, RouteEta.minutes(seconds), RouteEta.distanceText(meters)),
                    style = MaterialTheme.typography.titleMedium,
                )
                // The route through it couldn't be worked out; Google's own figure, if the list had one.
                option.extraSeconds > 0 -> Text(
                    stringResource(R.string.stop_extra, RouteEta.minutes(option.extraSeconds)),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = actions::cancelStopPreview, modifier = Modifier.weight(1f).heightIn(min = 64.dp)) {
                    Text(stringResource(R.string.cancel), style = MaterialTheme.typography.titleMedium)
                }
                Button(onClick = actions::confirmStop, modifier = Modifier.weight(2f).heightIn(min = 64.dp)) {
                    Text(stringResource(R.string.stop_add_to_route), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Places to stop at, one kind at a time. Each kind is searched only when its chip is picked. */
@Composable
internal fun StopSheet(sheet: StopSheetUi, state: PinpointState, actions: MapActions) {
    ActionSheet(
        onDismissRequest = actions::closeStops,
        title = { Text(stringResource(R.string.stop_add_one)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StopKind.values().filter { it != StopKind.STAY || sheet.longTrip }.forEach { kind ->
                        FilterChip(
                            selected = kind == sheet.kind,
                            onClick = { actions.chooseStopKind(kind) },
                            label = { Text(stringResource(label(kind))) },
                        )
                    }
                }
                val problem = sheet.problem
                when {
                    sheet.busy -> Busy(stringResource(R.string.stops_looking))
                    problem != null -> Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
                    sheet.options.isEmpty() -> Text(stringResource(R.string.stops_none))
                    else -> {
                        if (sheet.pumpsForToilets) {
                            Text(stringResource(R.string.stops_pumps_for_toilets), style = MaterialTheme.typography.bodySmall)
                        }
                        sheet.options.forEach { option ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        stringResource(
                                            R.string.stop_facts_time,
                                            facts(option),
                                            clockTime(state.stopDepartMs + option.toSeconds * 1000),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(onClick = { actions.previewStop(option) }) { Text(stringResource(R.string.stop_show)) }
                            }
                        }
                        Text(
                            stringResource(R.string.stops_from_google),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions::closeStops) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "+ Stop" while navigating. Few choices and large targets, for a quick tap at a halt. */
@Composable
internal fun NavStopSheet(sheet: NavStopUi, state: PinpointState, actions: MapActions) {
    val choosing = sheet.kind == null && !sheet.searching
    ActionSheet(
        onDismissRequest = actions::closeNavStop,
        title = {
            val kind = sheet.kind
            Text(
                when {
                    sheet.searching -> stringResource(R.string.stop_choice_search)
                    kind != null -> stringResource(navLabel(kind))
                    else -> stringResource(R.string.stop_add_one)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.navStops >= MAX_STOPS -> Text(stringResource(R.string.stop_full, MAX_STOPS))
                    sheet.searching -> NavSearch(sheet, actions)
                    choosing -> NavChoices(actions)
                    else -> NavResults(sheet, actions)
                }
            }
        },
        confirmButton = { TextButton(onClick = actions::closeNavStop) { Text(stringResource(R.string.cancel)) } },
        dismissButton = {
            if (!choosing) TextButton(onClick = { actions.chooseNavStopKind(null) }) { Text(stringResource(R.string.stop_back)) }
        },
    )
}

@Composable
private fun NavChoices(actions: MapActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigChoice(stringResource(R.string.stop_kind_food), Modifier.weight(1f)) { actions.chooseNavStopKind(StopKind.FOOD) }
        BigChoice(stringResource(R.string.stop_kind_chai), Modifier.weight(1f)) { actions.chooseNavStopKind(StopKind.CHAI) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigChoice(stringResource(R.string.stop_kind_fuel), Modifier.weight(1f)) { actions.chooseNavStopKind(StopKind.FUEL) }
        BigChoice(stringResource(R.string.stop_kind_toilets), Modifier.weight(1f)) { actions.chooseNavStopKind(StopKind.TOILET) }
    }
    BigChoice(stringResource(R.string.stop_choice_search), Modifier.fillMaxWidth()) { actions.showNavSearch() }
}

@Composable
private fun BigChoice(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.heightIn(min = 96.dp),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun BigRow(name: String, detail: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun NavResults(sheet: NavStopUi, actions: MapActions) {
    val problem = sheet.problem
    when {
        sheet.busy -> Busy(stringResource(R.string.stops_looking))
        problem != null -> Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
        sheet.options.isEmpty() -> Text(stringResource(R.string.stops_none_ahead))
        else -> {
            if (sheet.pumpsForToilets) {
                Text(stringResource(R.string.stops_pumps_for_toilets), style = MaterialTheme.typography.bodySmall)
            }
            sheet.options.take(4).forEach { option ->
                BigRow(option.name, facts(option, R.string.stop_ahead)) { actions.previewStop(option) }
            }
            Text(
                stringResource(R.string.stops_from_google),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NavSearch(sheet: NavStopUi, actions: MapActions) {
    OutlinedTextField(
        value = sheet.query,
        onValueChange = actions::navSearchChanged,
        label = { Text(stringResource(R.string.meetup_from_search)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    val problem = sheet.problem
    when {
        sheet.busy -> Busy(stringResource(R.string.stops_looking))
        problem != null -> Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
        else -> sheet.places.take(4).forEach { place -> BigRow(place.name, place.address) { actions.pickNavPlace(place) } }
    }
}

@StringRes
private fun navLabel(kind: StopKind): Int = if (kind == StopKind.TOILET) R.string.stop_kind_toilets else label(kind)

@Composable
private fun Busy(text: String) {
    Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

/** "4.4 rating · 23 km from start · about +4 min", leaving out what Google didn't say. */
@Composable
private fun facts(option: StopOption, @StringRes distanceLabel: Int = R.string.stop_from_start): String {
    val rating = option.rating?.let { stringResource(R.string.stop_rating, it) }
    val distance = option.toMeters?.let { stringResource(distanceLabel, RouteEta.distanceText(it)) }
    val extra = stringResource(R.string.stop_extra, RouteEta.minutes(option.extraSeconds))
    return listOfNotNull(rating, distance, extra).joinToString(" · ")
}

@Composable
private fun clockTime(atMillis: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(atMillis))

@StringRes
private fun label(kind: StopKind): Int = when (kind) {
    StopKind.FOOD -> R.string.stop_kind_food
    StopKind.CHAI -> R.string.stop_kind_chai
    StopKind.FUEL -> R.string.stop_kind_fuel
    StopKind.TOILET -> R.string.stop_kind_toilet
    StopKind.STAY -> R.string.stop_kind_stay
}
