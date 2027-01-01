package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.FilledTonalButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.places.Pillars
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.Saved
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace

/** Full-screen place search: recent places while the box is empty, suggestions as you type. */
@Composable
fun SearchPanel(state: PinpointState, actions: MapActions) {
    BackHandler { actions.closeSearch() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = actions::closeSearch) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                TextField(
                    value = state.searchQuery,
                    onValueChange = actions::searchChanged,
                    placeholder = {
                        val pick = state.meetupPick?.takeIf { !it.onMap }
                        Text(
                            if (state.searchingFrom) {
                                stringResource(R.string.from_search)
                            } else if (pick != null) {
                                stringResource(R.string.meetup_pick_search, pick.name)
                            } else {
                                stringResource(
                                    when (state.choosingFor) {
                                        SavedKind.HOME -> R.string.search_hint_home
                                        SavedKind.WORK -> R.string.search_hint_work
                                        else -> R.string.search_hint
                                    },
                                )
                            },
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    trailingIcon = {
                        if (state.searchBusy) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { actions.searchChanged("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.search_clear))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
            HorizontalDivider()

            // Saved and recent stay until there's enough typed to search.
            val showRecent = state.searchQuery.trim().length < 2
            val places = if (showRecent) state.recentPlaces else state.searchResults
            var renaming by remember { mutableStateOf<SavedPlace?>(null) }
            renaming?.let { target ->
                RenameDialog(
                    target,
                    onRename = {
                        renaming = null
                        actions.renameSaved(target, it)
                    },
                    onDismiss = { renaming = null },
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (showRecent && state.choosingFor == null) {
                    item { SectionTitle(stringResource(R.string.saved_section)) }
                    // Home, then Work, saved or to add, then the rest.
                    val rows: List<Pair<SavedKind, SavedPlace?>> =
                        listOf(SavedKind.HOME, SavedKind.WORK).map { it to Saved.of(state.savedPlaces, it) } +
                            state.savedPlaces.filter { it.kind == SavedKind.OTHER }.map { it.kind to it }
                    items(rows, key = { (kind, saved) -> saved?.id ?: "add-${kind.key}" }) { (kind, saved) ->
                        if (saved == null) {
                            AddSavedRow(kind) {
                                keyboard?.hide()
                                actions.chooseSavedPlace(kind)
                            }
                            return@items
                        }
                        val pin = saved.asPinFor()
                        SavedRow(
                            saved,
                            // While picking where a friend comes from, the arrow must not start navigation.
                            canGo = state.meetupPick == null && !state.searchingFrom,
                            onShow = {
                                keyboard?.hide()
                                actions.pickPlace(pin)
                            },
                            onGo = {
                                keyboard?.hide()
                                actions.goToSaved(saved)
                            },
                            onChange = { actions.chooseSavedPlace(saved.kind) },
                            onRename = { renaming = saved },
                            onRemove = { actions.removeSaved(saved) },
                        )
                    }
                }
                if (showRecent && state.choosingFor != null) {
                    item {
                        Note(
                            stringResource(
                                if (state.choosingFor == SavedKind.HOME) R.string.choose_home_note else R.string.choose_work_note,
                            ),
                        )
                    }
                }
                if (showRecent && places.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.search_recent),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = actions::clearRecentPlaces) {
                                Text(stringResource(R.string.search_clear_recent))
                            }
                        }
                    }
                }
                val problem = state.searchProblem
                if (!showRecent && problem != null) {
                    item {
                        Note(stringResource(problem))
                        FilledTonalButton(
                            onClick = { actions.searchChanged(state.searchQuery) },
                            modifier = Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.try_again)) }
                    }
                } else if (!showRecent && places.isEmpty() && !state.searchBusy && state.searchQuery.length >= 2) {
                    val none = if (Pillars.parseQuery(state.searchQuery) != null) R.string.search_no_pillar else R.string.search_no_results
                    item { Note(stringResource(none)) }
                }
                items(places) { place ->
                    PlaceRow(
                        place,
                        icon = if (showRecent) painterResource(R.drawable.ic_history) else rememberVectorPainter(Icons.Rounded.Place),
                        onClick = {
                            keyboard?.hide()
                            actions.pickPlace(place)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(place: Place, icon: Painter, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            place.address?.let {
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

@Composable
private fun SavedPlace.asPinFor(): Place = asPin(savedTitle(this))

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun AddSavedRow(kind: SavedKind, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SavedIcon(kind)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (kind == SavedKind.HOME) R.string.add_home else R.string.add_work),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.add_saved_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SavedRow(
    saved: SavedPlace,
    canGo: Boolean,
    onShow: () -> Unit,
    onGo: () -> Unit,
    onChange: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val title = savedTitle(saved)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onShow)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SavedIcon(saved.kind)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = saved.place.address ?: saved.place.name.takeIf { it != title }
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
        if (canGo) {
            IconButton(onClick = onGo) {
                Icon(
                    painterResource(R.drawable.ic_directions),
                    contentDescription = stringResource(R.string.saved_go, title),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.saved_more, title))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (saved.kind == SavedKind.OTHER) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_rename)) },
                        onClick = {
                            menu = false
                            onRename()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_change)) },
                        onClick = {
                            menu = false
                            onChange()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.saved_remove)) },
                    onClick = {
                        menu = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}
