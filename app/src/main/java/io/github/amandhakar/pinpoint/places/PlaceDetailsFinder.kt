package io.github.amandhakar.pinpoint.places

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import io.github.amandhakar.pinpoint.BuildConfig
import io.github.amandhakar.pinpoint.live.DailyQuota
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Photos, rating, hours, phone, website and reviews for a place, from Google's Place Details
 * (New) and Place Photo APIs.
 *
 * Costs are kept down three ways: details are asked for only when a place's card opens (never
 * for search results), with a field mask for just what the card shows; each place and photo is
 * kept in memory for as long as the app runs, so reopening a card fetches nothing; and each kind
 * of request has a daily cap (see [DailyQuota]). Google's terms don't allow keeping place details
 * on the phone, so nothing is written to storage.
 */
class PlaceDetailsFinder(context: Context, private val search: PlaceSearch = PlaceSearch(context)) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    sealed interface Result {
        data class Found(val details: PlaceDetails) : Result

        /** Today's cap is used up. */
        data object LimitReached : Result

        /** The Maps key can't use Places, or this build has none. */
        data object Unavailable : Result

        /** No internet, or Google didn't answer. Worth trying again later. */
        data object Failed : Result
    }

    sealed interface PhotoResult {
        data class Loaded(val bitmap: Bitmap) : PhotoResult
        data object LimitReached : PhotoResult
        data object Failed : PhotoResult
    }

    /** The details already fetched for [placeId] in this run, if any. */
    fun cached(placeId: String): PlaceDetails? = details.get(placeId)

    /** The photo already fetched, if any. */
    fun cachedPhoto(photo: PlacePhoto): Bitmap? = photos.get(photo.name)

    /** Details for [placeId], answered on the main thread. */
    fun details(placeId: String, onResult: (Result) -> Unit) {
        cached(placeId)?.let { return onResult(Result.Found(it)) }
        executor.execute {
            val result = detailsBlocking(placeId)
            main.post { onResult(result) }
        }
    }

    /** Details for [placeId] on the calling thread, for agents. */
    fun detailsBlocking(placeId: String): Result {
        cached(placeId)?.let { return Result.Found(it) }
        if (BuildConfig.MAPS_API_KEY.isEmpty() || placesOff) return Result.Unavailable
        // Two callers asking for the same place at once share one request.
        val lock = synchronized(inFlight) { inFlight.getOrPut(placeId) { Any() } }
        synchronized(lock) {
            try {
                cached(placeId)?.let { return Result.Found(it) }
                if (!spend(KEY_DETAILS_QUOTA, DailyQuota.PLACE_DETAILS_PER_DAY)) return Result.LimitReached
                return try {
                    val json = search.getBlocking("places/${URLEncoder.encode(placeId, "UTF-8")}", PlaceDetailsJson.FIELDS)
                    val found = PlaceDetailsJson.parse(json, placeId)
                    details.put(placeId, found)
                    Result.Found(found)
                } catch (e: PlaceSearch.PlacesUnavailable) {
                    Log.w(TAG, "Place details unavailable: ${e.message}")
                    placesOff = true
                    Result.Unavailable
                } catch (e: Exception) {
                    Log.w(TAG, "Place details failed", e)
                    Result.Failed
                }
            } finally {
                synchronized(inFlight) { inFlight.remove(placeId) }
            }
        }
    }

    /**
     * [photo] at up to [PHOTO_PX] pixels, answered on the main thread. One request serves both
     * the card's thumbnail and the full-screen view.
     */
    fun photo(photo: PlacePhoto, onResult: (PhotoResult) -> Unit) {
        cachedPhoto(photo)?.let { return onResult(PhotoResult.Loaded(it)) }
        photoExecutor.execute {
            val result = photoBlocking(photo)
            main.post { onResult(result) }
        }
    }

    private fun photoBlocking(photo: PlacePhoto): PhotoResult {
        cachedPhoto(photo)?.let { return PhotoResult.Loaded(it) }
        if (BuildConfig.MAPS_API_KEY.isEmpty() || placesOff) return PhotoResult.Failed
        if (!spend(KEY_PHOTOS_QUOTA, DailyQuota.PLACE_PHOTOS_PER_DAY)) return PhotoResult.LimitReached
        return try {
            val uri = PlaceDetailsJson.photoUri(search.getBlocking(PlaceDetailsJson.photoPath(photo, PHOTO_PX), fieldMask = null))
                ?: return PhotoResult.Failed
            val bitmap = download(uri) ?: return PhotoResult.Failed
            photos.put(photo.name, bitmap)
            PhotoResult.Loaded(bitmap)
        } catch (e: Exception) {
            Log.w(TAG, "Photo failed", e)
            PhotoResult.Failed
        }
    }

    /** The image at [uri] (Google's photo server, no key needed), decoded small enough to keep. */
    private fun download(uri: String): Bitmap? {
        val connection = URL(uri).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= PHOTO_PX && bounds.outHeight / (sample * 2) >= PHOTO_PX / 2) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            })
        } finally {
            connection.disconnect()
        }
    }

    private fun spend(key: String, cap: Int): Boolean = synchronized(quotaLock) {
        val prefs = app.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val quota = DailyQuota.parse(prefs.getString(key, null))
        if (!quota.allows(today, 1, cap)) return false
        prefs.edit().putString(key, quota.spend(today, 1).encode()).apply()
        true
    }

    companion object {
        private const val TAG = "PinpointDetails"
        private const val APP_PREFS = "pinpoint"
        private const val KEY_DETAILS_QUOTA = "quota_place_details"
        private const val KEY_PHOTOS_QUOTA = "quota_place_photos"

        /** Big enough for full screen on a phone, small enough to keep a dozen in memory. */
        const val PHOTO_PX = 1000

        /** Shared by the screen and agents, for as long as the app runs. */
        private val details = LruCache<String, PlaceDetails>(80)
        private val photos = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }
        private val inFlight = HashMap<String, Any>()
        private val quotaLock = Any()
        private val executor = Executors.newSingleThreadExecutor()
        private val photoExecutor = Executors.newFixedThreadPool(2)
        @Volatile private var placesOff = false
    }
}
