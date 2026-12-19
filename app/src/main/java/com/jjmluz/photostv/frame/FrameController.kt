package com.jjmluz.photostv.frame

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.jjmluz.photostv.AppLocale
import com.jjmluz.photostv.app
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth

private const val TAG = "PhotosTV"

/** How long a photo may take to load before it is passed over. */
private const val LOAD_LIMIT_MS = 20_000L

private const val IMAGE_WIDTH = 1920
private const val IMAGE_HEIGHT = 1080

/**
 * What the frame keeps for as long as the app's process lives, so that each start of the
 * screensaver doesn't begin from nothing: the source with its list of albums, the places already
 * looked up, and the time until which it has to keep quiet.
 */
class FrameState {
    val quiet = Quiet()
    private val places = HashMap<String, String?>()
    private var source: FrameSource? = null
    private var account: String? = null

    /** The source for [account]; another account starts afresh. */
    @Synchronized
    fun source(account: String?, create: () -> FrameSource): FrameSource {
        val current = source
        if (current != null && this.account == account) return current
        places.clear()
        this.account = account
        return create().also { source = it }
    }

    /** Where the photo [key] was taken, asking [lookUp] only the first time. */
    suspend fun place(key: String, lookUp: suspend () -> String?): String? {
        synchronized(this) { if (key in places) return places[key] }
        return lookUp().also { synchronized(this) { places[key] = it } }
    }
}

/**
 * Runs a [FrameView]: a [FrameShow] over the app's library, loading each photo at the size of
 * the screen. Whatever goes wrong, the view falls back to its clock; nothing gets out of here to
 * bring down whatever is showing the frame.
 */
class FrameController(private val context: Context, private val view: FrameView, private val scope: CoroutineScope) {

    private var show: Job? = null
    private var clock: Job? = null

    // The last line of defence: a screensaver that crashes puts an error over what the TV was showing.
    private val guard = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "Frame: stopped by an unexpected failure", e)
        runCatching { view.showClockOnly() }
    }

    fun start() {
        if (show != null) return
        view.showClockOnly()
        clock = scope.launch(guard) {
            while (true) {
                view.tick()
                // Wake just after the minute turns.
                delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            }
        }
        show = scope.launch(guard) { frameShow().run() }
    }

    fun stop() {
        show?.cancel()
        clock?.cancel()
        show = null
        clock = null
        view.release()
    }

    private fun frameShow(): FrameShow<Bitmap> {
        val app = context.app
        val account = app.account.email
        val state = app.frame
        val source = state.source(account) {
            FrameSource(app.api, PrefsFrameStore(context, account), { savedMonths(context, account) })
        }
        val display = object : FrameDisplay<Bitmap> {
            override fun showPhoto(image: Bitmap, caption: String) = view.showPhoto(image, caption, null)
            override fun setPlace(place: String?) = view.setPlace(place)
            override fun showClockOnly() = view.showClockOnly()
        }
        return FrameShow(
            nextBatch = source::nextBatch,
            load = ::load,
            lookUpPlace = { photo -> state.place(photo.item.key) { app.api.location(photo.item.key) } },
            display = display,
            caption = { photo -> frameCaption(photo.albumTitle, photo.item.localDateTime.toLocalDate(), AppLocale) },
            quiet = state.quiet,
        )
    }

    /**
     * [photo] cropped to the screen, or null if it can't be had in time. Google does the cropping,
     * so the bitmap is exactly the screen's size whatever the photo's shape. It is kept out of the
     * memory cache, since the frame holds what it shows, and off the GPU's own memory, which a
     * screensaver's window isn't promised.
     */
    private suspend fun load(photo: FramePhoto): Bitmap? = try {
        withTimeoutOrNull(LOAD_LIMIT_MS) {
            val request = ImageRequest.Builder(context)
                .data(photo.item.cropUrl(IMAGE_WIDTH, IMAGE_HEIGHT))
                .size(IMAGE_WIDTH, IMAGE_HEIGHT)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .allowHardware(false)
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
