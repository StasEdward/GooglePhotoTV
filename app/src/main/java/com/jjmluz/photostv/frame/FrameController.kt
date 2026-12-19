package com.jjmluz.photostv.frame

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.jjmluz.photostv.AppLocale
import com.jjmluz.photostv.app
import com.jjmluz.photostv.data.RateLimitedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth

private const val TAG = "PhotosTV"

/** How long a photo stays, and how long one may take to load before it is passed over. */
private const val HOLD_MS = 15_000L
private const val LOAD_LIMIT_MS = 20_000L

/** This many photos in a row failing to load means there is nothing to show for now. */
private const val MAX_FAILURES = 5

/** How long the frame keeps to its clock, asking for nothing, before it tries again. */
private const val QUIET_MS = 5 * 60 * 1000L

private const val IMAGE_WIDTH = 1920
private const val IMAGE_HEIGHT = 1080

/**
 * Runs a [FrameView]: takes photos from a [FrameSource], loads each at screen size while the one
 * before it is showing, and shows them in turn. Whatever goes wrong (signed out, no network,
 * nothing in the library, told to slow down), the view falls back to its clock and the controller
 * tries again after [QUIET_MS]. Nothing but cancellation gets out of it.
 */
class FrameController(private val context: Context, private val view: FrameView, private val scope: CoroutineScope) {

    private var show: Job? = null
    private var clock: Job? = null

    fun start() {
        if (show != null) return
        view.showClockOnly()
        clock = scope.launch {
            while (true) {
                view.tick()
                // Wake just after the minute turns.
                delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            }
        }
        show = scope.launch { run() }
    }

    fun stop() {
        show?.cancel()
        clock?.cancel()
        show = null
        clock = null
        view.release()
    }

    private suspend fun run() {
        val app = context.app
        val account = app.account.email
        val source = FrameSource(app.api, PrefsFrameStore(context, account), { savedMonths(context, account) })
        // Where a photo was taken costs a request each; a refusal ends them for this run.
        var places = true
        while (true) {
            val shown = try {
                val batch = source.nextBatch()
                Log.i(TAG, "Frame: a batch of ${batch.size}")
                showBatch(batch, places) { places = false }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RateLimitedException) {
                Log.w(TAG, "Frame: told to slow down: ${e.message}")
                places = false
                false
            } catch (e: Exception) {
                Log.w(TAG, "Frame: failed, back to the clock", e)
                false
            }
            if (!shown) {
                view.showClockOnly()
                delay(QUIET_MS)
            }
        }
    }

    /** Shows [batch] photo after photo; false when it had nothing that could be shown. */
    private suspend fun showBatch(batch: List<FramePhoto>, places: Boolean, onPlacesRefused: () -> Unit): Boolean {
        if (batch.isEmpty()) return false
        var lookUpPlaces = places
        var failures = 0
        var shownAny = false
        var bitmap = load(batch.first())
        for ((index, photo) in batch.withIndex()) {
            val current = bitmap
            val since = System.currentTimeMillis()
            var lookup: Job? = null
            if (current == null) {
                if (++failures >= MAX_FAILURES) {
                    Log.w(TAG, "Frame: $failures photos in a row would not load")
                    return false
                }
            } else {
                failures = 0
                shownAny = true
                view.showPhoto(current, frameCaption(photo.albumTitle, photo.item.localDateTime.toLocalDate(), AppLocale), null)
                if (lookUpPlaces) {
                    lookup = scope.launch {
                        try {
                            view.setPlace(context.app.api.location(photo.item.key))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: RateLimitedException) {
                            lookUpPlaces = false
                            onPlacesRefused()
                        } catch (e: Exception) {
                            // A caption without a place.
                        }
                    }
                }
            }
            // The next photo loads while this one has the screen.
            bitmap = batch.getOrNull(index + 1)?.let { load(it) }
            if (current != null) delay((HOLD_MS - (System.currentTimeMillis() - since)).coerceAtLeast(0))
            // A place that arrives late must not land on the next photo.
            lookup?.cancel()
        }
        return shownAny
    }

    /** [photo] at the size of the screen, or null if it can't be had in time. Kept out of the memory cache: the frame holds what it shows. */
    private suspend fun load(photo: FramePhoto): Bitmap? = try {
        withTimeoutOrNull(LOAD_LIMIT_MS) {
            val request = ImageRequest.Builder(context)
                .data(photo.item.fullUrl(IMAGE_WIDTH, IMAGE_HEIGHT))
                .size(IMAGE_WIDTH, IMAGE_HEIGHT)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Frame: a photo failed to load: ${e.message}")
        null
    }
}

/** The months the library has photos in, as the month index last saved them for [account]. */
private fun savedMonths(context: Context, account: String?): List<YearMonth> {
    val prefs = context.getSharedPreferences("timeline", Context.MODE_PRIVATE)
    val saved = prefs.getString(account?.let { "months:$it" } ?: "months", null) ?: prefs.getString("months", null)
    return saved?.split(",")?.mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }.orEmpty()
}
