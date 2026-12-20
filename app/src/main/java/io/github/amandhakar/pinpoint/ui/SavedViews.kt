package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace

/** What a saved place's row and pin show: Home and Work by their kind, the rest by their name. */
@Composable
fun savedTitle(saved: SavedPlace): String = when (saved.kind) {
    SavedKind.HOME -> stringResource(R.string.saved_home)
    SavedKind.WORK -> stringResource(R.string.saved_work)
    SavedKind.OTHER -> saved.label
}

/** The place to drop a pin at for [saved], named as the saved place. */
fun SavedPlace.asPin(title: String): Place =
    Place(name = title, address = place.address ?: place.name.takeIf { it != title }, point = point, placeId = place.placeId)

@Composable
fun SavedIcon(
    kind: SavedKind,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = 24.dp,
) {
    val modifier = Modifier.size(size)
    when (kind) {
        SavedKind.HOME -> Icon(Icons.Filled.Home, contentDescription = null, tint = tint, modifier = modifier)
        SavedKind.WORK -> Icon(painterResource(R.drawable.ic_work), contentDescription = null, tint = tint, modifier = modifier)
        SavedKind.OTHER -> Icon(Icons.Filled.Star, contentDescription = null, tint = tint, modifier = modifier)
    }
}

/** Car, two-wheeler or walk, chosen before Start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelModeChips(selected: TravelMode, enabled: Boolean, onSelect: (TravelMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TravelMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == selected,
                enabled = enabled,
                onClick = { onSelect(mode) },
                label = { Text(stringResource(mode.label)) },
                leadingIcon = { Icon(painterResource(mode.icon), contentDescription = null, Modifier.size(18.dp)) },
            )
        }
    }
}

/** Saves the pin as Home, Work or a place of your own, or removes it if it's already saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveDialog(
    pinName: String?,
    existing: SavedPlace?,
    saved: List<SavedPlace>,
    onSave: (SavedKind, String) -> Unit,
    onRemove: (SavedPlace) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: SavedKind.OTHER) }
    var label by rememberSaveable { mutableStateOf(existing?.label?.takeIf { existing.kind == SavedKind.OTHER } ?: pinName.orEmpty()) }
    val replaces = Saved.of(saved, kind)?.takeIf { kind != SavedKind.OTHER && it.id != existing?.id }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.save_title else R.string.save_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SavedKind.HOME to R.string.saved_home,
                        SavedKind.WORK to R.string.saved_work,
                        SavedKind.OTHER to R.string.save_other,
                    ).forEach { (value, text) ->
                        FilterChip(
                            selected = kind == value,
                            onClick = { kind = value },
                            label = { Text(stringResource(text)) },
                            leadingIcon = { SavedIcon(value) },
                        )
                    }
                }
                if (kind == SavedKind.OTHER) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(Saved.MAX_LABEL) },
                        label = { Text(stringResource(R.string.save_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (replaces != null) {
                    Text(
                        stringResource(
                            if (kind == SavedKind.HOME) R.string.save_replaces_home else R.string.save_replaces_work,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = kind != SavedKind.OTHER || label.isNotBlank(),
                onClick = { onSave(kind, label.trim()) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { onRemove(existing) }) { Text(stringResource(R.string.saved_remove)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
fun RenameDialog(saved: SavedPlace, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var label by rememberSaveable { mutableStateOf(saved.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.saved_rename)) },
        text = {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(Saved.MAX_LABEL) },
                label = { Text(stringResource(R.string.save_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = label.isNotBlank(), onClick = { onRename(label.trim()) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
