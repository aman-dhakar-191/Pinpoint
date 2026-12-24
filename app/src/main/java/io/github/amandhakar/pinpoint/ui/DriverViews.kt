package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.DriverLine
import io.github.amandhakar.pinpoint.places.LandmarkGap
import io.github.amandhakar.pinpoint.places.LandmarkKind
import io.github.amandhakar.pinpoint.places.LandmarkSource
import io.github.amandhakar.pinpoint.places.OwnLandmark
import io.github.amandhakar.pinpoint.places.RankedLandmark

/** Tell the driver, as the sheet shows it. */
data class DriverUi(
    val dest: Point,
    val destName: String?,
    val busy: Boolean = true,
    val options: List<RankedLandmark> = emptyList(),
    val own: OwnLandmark? = null,
    /** The option the line is about, or -1 for [own]. */
    val chosen: Int = 0,
    val gaps: Set<LandmarkGap> = emptySet(),
) {
    fun line(lang: DriverLang): String? =
        if (chosen < 0) own?.let { DriverLine.own(it, destName) }
        else options.getOrNull(chosen)?.let { DriverLine.build(it, destName, lang) }

    val chosenOption: RankedLandmark? get() = options.getOrNull(chosen)
}

@StringRes
fun landmarkKindLabel(kind: LandmarkKind): Int = when (kind) {
    LandmarkKind.FLYOVER -> R.string.landmark_flyover
    LandmarkKind.BRIDGE -> R.string.landmark_bridge
    LandmarkKind.UNDERPASS -> R.string.landmark_underpass
    LandmarkKind.METRO -> R.string.landmark_metro
    LandmarkKind.RAIL -> R.string.landmark_rail
    LandmarkKind.BUS_STATION -> R.string.landmark_bus_station
    LandmarkKind.BUS_STOP -> R.string.landmark_bus_stop
    LandmarkKind.PILLAR -> R.string.landmark_pillar
    LandmarkKind.JUNCTION -> R.string.landmark_junction
    LandmarkKind.MALL -> R.string.landmark_mall
    LandmarkKind.THEATRE -> R.string.landmark_theatre
    LandmarkKind.TEMPLE -> R.string.landmark_temple
    LandmarkKind.MOSQUE -> R.string.landmark_mosque
    LandmarkKind.CHURCH -> R.string.landmark_church
    LandmarkKind.HOSPITAL -> R.string.landmark_hospital
    LandmarkKind.POLICE -> R.string.landmark_police
    LandmarkKind.PETROL -> R.string.landmark_petrol
    LandmarkKind.COLLEGE -> R.string.landmark_college
    LandmarkKind.PARK -> R.string.landmark_park
    LandmarkKind.STADIUM -> R.string.landmark_stadium
    LandmarkKind.ATTRACTION -> R.string.landmark_attraction
    LandmarkKind.OTHER -> R.string.landmark_other
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverSheet(driver: DriverUi, state: PinpointState, actions: MapActions) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = actions::closeDriver, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.driver_title), style = MaterialTheme.typography.titleLarge)
            driver.destName?.let {
                Text(
                    stringResource(R.string.driver_near, it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))

            if (driver.busy) {
                // Your own landmark and typing are ready while the search runs.
                driver.own?.let { own ->
                    OptionRow(
                        selected = true,
                        title = own.text,
                        detail = stringResource(R.string.driver_own_detail),
                        onClick = {},
                        onRemove = actions::removeOwnLandmark,
                    )
                }
                OwnLandmarkEditor(driver.own, actions)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 16.dp)) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.driver_finding))
                }
            } else {
                DriverBody(driver, state, actions)
            }
            SnackbarHost(LocalSnackbar.current)
        }
    }

    if (state.driverBig) {
        driver.line(state.driverLang)?.let { BigLine(it, onClose = { actions.showDriverBig(false) }) }
    }
}

@Composable
private fun DriverBody(driver: DriverUi, state: PinpointState, actions: MapActions) {
    Column {
        val line = driver.line(state.driverLang)
        if (line != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    line,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            // Your own line is as you typed it, so there's no language to pick.
            if (driver.chosen >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverLang.entries.forEach { lang ->
                    FilterChip(
                        selected = state.driverLang == lang,
                        onClick = { actions.chooseDriverLang(lang) },
                        label = { Text(stringResource(langLabel(lang))) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { actions.showDriverBig(true) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.driver_show))
                }
                OutlinedButton(onClick = actions::speakDriverLine, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.driver_speak))
                }
                OutlinedButton(onClick = actions::copyDriverLine, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.driver_copy))
                }
            }
            if (driver.chosenOption?.directions?.turn == true && driver.chosen >= 0) {
                Spacer(Modifier.height(4.dp))
                Note(stringResource(R.string.driver_turn_note))
            }
        } else {
            Text(stringResource(R.string.driver_none), style = MaterialTheme.typography.bodyMedium)
        }

        if (driver.options.isNotEmpty() || driver.own != null) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.driver_options), style = MaterialTheme.typography.titleSmall)
            driver.own?.let { own ->
                OptionRow(
                    selected = driver.chosen < 0,
                    title = own.text,
                    detail = stringResource(R.string.driver_own_detail),
                    onClick = { actions.chooseLandmark(-1) },
                    onRemove = actions::removeOwnLandmark,
                )
            }
            driver.options.forEachIndexed { i, option ->
                val source = option.landmark.source
                val detail = buildString {
                    append(
                        stringResource(
                            when (source) {
                                LandmarkSource.MARKED -> R.string.driver_marked
                                LandmarkSource.SAVED -> R.string.driver_saved
                                else -> landmarkKindLabel(option.landmark.kind)
                            },
                        ),
                    )
                    append(" · ")
                    append(distanceText(option.distanceM))
                    if (option.picked || source == LandmarkSource.YOURS) {
                        append(" · ")
                        append(stringResource(R.string.driver_told_before))
                    }
                }
                OptionRow(
                    selected = driver.chosen == i,
                    title = option.landmark.name,
                    detail = detail,
                    onClick = { actions.chooseLandmark(i) },
                    onRemove = if (source == LandmarkSource.MARKED) ({ actions.removeMarkedLandmark(i) }) else null,
                    removeLabel = R.string.driver_marked_remove,
                )
            }
        }

        OwnLandmarkEditor(driver.own, actions)

        val gapNote = when {
            LandmarkGap.OSM_FAILED in driver.gaps && driver.gaps.any { it != LandmarkGap.OSM_FAILED } -> R.string.driver_gap_both
            LandmarkGap.OSM_FAILED in driver.gaps -> R.string.driver_gap_osm
            LandmarkGap.GOOGLE_CAP in driver.gaps -> R.string.driver_gap_google_cap
            LandmarkGap.GOOGLE_OFF in driver.gaps -> R.string.driver_gap_google_off
            LandmarkGap.GOOGLE_FAILED in driver.gaps -> R.string.driver_gap_google
            else -> null
        }
        gapNote?.let {
            Spacer(Modifier.height(8.dp))
            Note(stringResource(it))
        }
        Spacer(Modifier.height(4.dp))
        Note(stringResource(R.string.driver_sources))
    }
}

@StringRes
private fun langLabel(lang: DriverLang): Int = when (lang) {
    DriverLang.EN -> R.string.driver_lang_en
    DriverLang.TE -> R.string.driver_lang_te
    DriverLang.HI -> R.string.driver_lang_hi
}

@Composable
private fun OptionRow(
    selected: Boolean,
    title: String,
    detail: String,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    @StringRes removeLabel: Int = R.string.driver_own_remove,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(removeLabel))
            }
        }
    }
}

@Composable
private fun OwnLandmarkEditor(own: OwnLandmark?, actions: MapActions) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    if (!editing) {
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = actions::markLandmarkOnMap, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Place, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.driver_mark))
        }
        TextButton(
            onClick = {
                text = own?.text ?: ""
                editing = true
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(if (own == null) R.string.driver_own_add else R.string.driver_own_edit))
        }
        return
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(120) },
        label = { Text(stringResource(R.string.driver_own_label)) },
        placeholder = { Text(stringResource(R.string.driver_own_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
        TextButton(
            onClick = {
                actions.saveOwnLandmark(text)
                editing = false
            },
            enabled = text.isNotBlank(),
        ) { Text(stringResource(R.string.save)) }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The line in big letters, for the driver to read off the phone. The screen stays bright. */
@Composable
private fun BigLine(line: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClickLabel = stringResource(R.string.driver_big_close), onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                line,
                color = Color.White,
                fontFamily = TitleFont,
                fontSize = if (line.length > 60) 34.sp else 42.sp,
                lineHeight = if (line.length > 60) 44.sp else 54.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 96.dp),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.driver_close), tint = Color.White)
            }
        }
    }
}

/** Shown at the top of the map while the user picks their landmark. */
@Composable
fun MarkLandmarkBanner(actions: MapActions) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.driver_mark_banner),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = actions::cancelMarkLandmark) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** Names the spot the user picked. The name is what the driver hears, so it's theirs to word. */
@Composable
fun NameLandmarkDialog(draft: LandmarkDraft, actions: MapActions) {
    var name by rememberSaveable(draft.point.lat, draft.point.lng) { mutableStateOf(draft.name.orEmpty()) }
    AlertDialog(
        onDismissRequest = actions::cancelMarkLandmark,
        title = { Text(stringResource(R.string.driver_mark_name_title)) },
        text = {
            Column {
                Text(stringResource(R.string.driver_mark_name_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text(stringResource(R.string.driver_mark_name_label)) },
                    placeholder = { Text(stringResource(R.string.driver_mark_name_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.saveMarkedLandmark(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = actions::cancelMarkLandmark) { Text(stringResource(R.string.cancel)) }
        },
    )
}
