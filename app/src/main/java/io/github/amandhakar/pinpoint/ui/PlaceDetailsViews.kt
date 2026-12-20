package io.github.amandhakar.pinpoint.ui

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.places.PlaceDetails
import io.github.amandhakar.pinpoint.places.PlaceDetailsFinder
import io.github.amandhakar.pinpoint.places.PlacePhoto
import io.github.amandhakar.pinpoint.places.PriceLevel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** The place's photos and details, as the pin card shows them. */
interface PlaceDetailsActions {
    fun retryPinDetails()

    /** A photo already in memory, so a reopened card shows it at once. */
    fun cachedPhoto(photo: PlacePhoto): Bitmap?
    fun loadPhoto(photo: PlacePhoto, onResult: (PlaceDetailsFinder.PhotoResult) -> Unit)
}

/** "★ 4.3 (1,203) · Open · Closes 11:00 PM", for under the address. Empty parts are left out. */
@Composable
internal fun PlaceSummaryLine(d: PlaceDetails) {
    val context = LocalContext.current
    val open = MaterialTheme.colorScheme.primary
    val closed = MaterialTheme.colorScheme.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val parts = mutableListOf<androidx.compose.ui.text.AnnotatedString>()
    d.rating?.let { rating ->
        parts += buildAnnotatedString {
            withStyle(SpanStyle(color = StarColor)) { append("★ ") }
            append(String.format(Locale.getDefault(), "%.1f", rating))
            d.ratingCount?.let { withStyle(SpanStyle(color = muted)) { append(" (${NumberFormat.getIntegerInstance().format(it)})") } }
        }
    }
    val closedForGood = stringResource(R.string.details_closed_for_good)
    val closedForNow = stringResource(R.string.details_closed_for_now)
    val openNow = stringResource(R.string.details_open)
    val closedNow = stringResource(R.string.details_closed)
    val closesAt = stringResource(R.string.details_closes_at)
    val opensAt = stringResource(R.string.details_opens_at)
    when {
        d.closedForGood -> parts += buildAnnotatedString { withStyle(SpanStyle(color = closed)) { append(closedForGood) } }
        d.closedForNow -> parts += buildAnnotatedString { withStyle(SpanStyle(color = closed)) { append(closedForNow) } }
        d.openNow != null -> parts += buildAnnotatedString {
            val isOpen = d.openNow == true
            withStyle(SpanStyle(color = if (isOpen) open else closed)) { append(if (isOpen) openNow else closedNow) }
            d.nextChange?.let { at ->
                withStyle(SpanStyle(color = muted)) {
                    append(" · ")
                    append(String.format(if (isOpen) closesAt else opensAt, changeTime(context, at)))
                }
            }
        }
    }
    if (parts.isEmpty()) return
    Text(
        buildAnnotatedString {
            parts.forEachIndexed { i, part ->
                if (i > 0) withStyle(SpanStyle(color = muted)) { append(" · ") }
                append(part)
            }
        },
        style = MaterialTheme.typography.bodySmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** "11:00 PM" today, "Mon 7:00 AM" another day, in the phone's 12 or 24 hour clock. */
private fun changeTime(context: android.content.Context, at: java.time.Instant): String {
    val date = Date(at.toEpochMilli())
    val time = DateFormat.getTimeFormat(context).format(date)
    val day = at.atZone(ZoneId.systemDefault()).toLocalDate()
    return if (day == LocalDate.now()) time else SimpleDateFormat("EEE", Locale.getDefault()).format(date) + " " + time
}

/**
 * Photos, then "More about this place", which opens the description, hours, phone, website,
 * price and reviews. While the details load, or when there are none, says so in a line.
 */
@Composable
internal fun PlaceDetailsSection(state: PinpointState, actions: PlaceDetailsActions) {
    val d = state.pinDetails
    if (d == null) {
        when {
            state.pinDetailsBusy -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.details_loading), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.pinDetailsProblem != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(state.pinDetailsProblem!!),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (state.pinDetailsProblem == R.string.details_failed) {
                    TextButton(onClick = actions::retryPinDetails) { Text(stringResource(R.string.details_retry)) }
                }
            }
        }
        return
    }
    var viewing by remember(d.placeId) { mutableStateOf<Int?>(null) }
    if (d.photos.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(d.photos, key = { _, p -> p.name }) { i, photo ->
                PhotoThumb(photo, actions) { viewing = i }
            }
        }
    }
    viewing?.let { start -> PhotoViewer(d.photos, start, actions) { viewing = null } }

    var expanded by rememberSaveable(d.placeId) { mutableStateOf(false) }
    val hasMore = d.summary != null || d.hours.isNotEmpty() || d.phone != null || d.website != null ||
        d.priceLevel != null || d.priceRange != null || d.reviews.isNotEmpty() || d.type != null
    if (!hasMore) return
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Filled.Info, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (expanded) R.string.details_less else R.string.details_more))
        Spacer(Modifier.width(4.dp))
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, Modifier.size(18.dp))
    }
    if (expanded) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { MoreAboutPlace(d) }
    }
}

@Composable
private fun MoreAboutPlace(d: PlaceDetails) {
    val uri = LocalUriHandler.current
    fun open(link: String) = runCatching { uri.openUri(link) }

    val price = listOfNotNull(d.priceLevel?.let { stringResource(priceText(it)) }, d.priceRange).joinToString(" · ")
    val kind = listOfNotNull(d.type, price.ifEmpty { null }).joinToString(" · ")
    if (kind.isNotEmpty()) Text(kind, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    d.summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    d.phone?.let { phone ->
        DetailRow(Icons.Filled.Phone, phone, link = true) { open("tel:${d.phoneDial ?: phone}") }
    }
    d.website?.let { site ->
        val host = runCatching { android.net.Uri.parse(site).host?.removePrefix("www.") }.getOrNull() ?: site
        DetailRow(Icons.Filled.Info, host, link = true) { open(site) }
    }
    if (d.hours.isNotEmpty()) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column {
                d.hours.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    if (d.reviews.isNotEmpty()) {
        HorizontalDivider()
        Text(stringResource(R.string.details_reviews), style = MaterialTheme.typography.titleSmall)
        d.reviews.forEach { r -> ReviewItem(r) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.details_from_google),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        d.mapsLink?.let { link -> TextButton(onClick = { open(link) }) { Text(stringResource(R.string.details_open_in_maps)) } }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, text: String, link: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (link) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReviewItem(r: io.github.amandhakar.pinpoint.places.PlaceReview) {
    var full by remember { mutableStateOf(false) }
    val emptyStar = MaterialTheme.colorScheme.outline
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.clickable { full = !full }) {
        Text(
            buildAnnotatedString {
                r.rating?.let { stars ->
                    withStyle(SpanStyle(color = StarColor)) { append("★".repeat(stars)) }
                    withStyle(SpanStyle(color = emptyStar)) { append("★".repeat(5 - stars)) }
                    append("  ")
                }
                append(r.author)
                r.ago?.let { withStyle(SpanStyle(color = muted)) { append(" · $it") } }
            },
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            r.text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = if (full) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun priceText(level: PriceLevel): Int = when (level) {
    PriceLevel.FREE -> R.string.price_free
    PriceLevel.INEXPENSIVE -> R.string.price_inexpensive
    PriceLevel.MODERATE -> R.string.price_moderate
    PriceLevel.EXPENSIVE -> R.string.price_expensive
    PriceLevel.VERY_EXPENSIVE -> R.string.price_very_expensive
}

private val StarColor = Color(0xFFFBBC04)

/** What a photo looks like while it loads, after it loads, or when it can't. */
private sealed interface PhotoUi {
    data object Loading : PhotoUi
    data class Shown(val bitmap: Bitmap) : PhotoUi
    data object Limit : PhotoUi
    data object Failed : PhotoUi
}

/** Loads [photo] once it's on screen. Off-screen photos in the row cost nothing. */
@Composable
private fun rememberPhoto(photo: PlacePhoto, actions: PlaceDetailsActions): PhotoUi {
    var ui by remember(photo.name) { mutableStateOf<PhotoUi>(actions.cachedPhoto(photo)?.let { PhotoUi.Shown(it) } ?: PhotoUi.Loading) }
    LaunchedEffect(photo.name) {
        if (ui == PhotoUi.Loading) {
            actions.loadPhoto(photo) { result ->
                ui = when (result) {
                    is PlaceDetailsFinder.PhotoResult.Loaded -> PhotoUi.Shown(result.bitmap)
                    PlaceDetailsFinder.PhotoResult.LimitReached -> PhotoUi.Limit
                    PlaceDetailsFinder.PhotoResult.Failed -> PhotoUi.Failed
                }
            }
        }
    }
    return ui
}

@Composable
private fun PhotoThumb(photo: PlacePhoto, actions: PlaceDetailsActions, onClick: () -> Unit) {
    val ui = rememberPhoto(photo, actions)
    Box(
        Modifier
            .size(width = 128.dp, height = 96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = ui is PhotoUi.Shown, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when (ui) {
            is PhotoUi.Shown -> Image(
                ui.bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.details_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            PhotoUi.Loading -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            PhotoUi.Limit -> SmallNote(stringResource(R.string.details_photo_limit))
            PhotoUi.Failed -> SmallNote(stringResource(R.string.details_photo_failed))
        }
    }
}

@Composable
private fun SmallNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(8.dp),
    )
}

/** The photos full screen, one at a time; swipe for the next. Shows who took each, as Google asks. */
@Composable
private fun PhotoViewer(photos: List<PlacePhoto>, start: Int, actions: PlaceDetailsActions, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start) { photos.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val photo = photos[page]
                val ui = rememberPhoto(photo, actions)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (ui) {
                        is PhotoUi.Shown -> Image(
                            ui.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.details_photo),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        PhotoUi.Loading -> CircularProgressIndicator(color = Color.White)
                        PhotoUi.Limit -> Text(stringResource(R.string.details_photo_limit), color = Color.White)
                        PhotoUi.Failed -> Text(stringResource(R.string.details_photo_failed), color = Color.White)
                    }
                }
            }
            val photo = photos.getOrNull(pager.currentPage)
            Text(
                listOfNotNull(
                    photo?.author?.let { stringResource(R.string.details_photo_by, it) },
                    "${pager.currentPage + 1} / ${photos.size}",
                ).joinToString(" · "),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 40.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.details_close_photo), tint = Color.White)
            }
        }
    }
}
