package com.jjmluz.photostv.frame

import android.util.Log
import com.jjmluz.photostv.data.RateLimitedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "PhotosTV"

/** How long a photo stays on screen. */
const val HOLD_MS = 15_000L

/** How long a photo takes to appear over the one before; the next one starts loading after that. */
const val FADE_MS = 1_000L

/** How long after a photo appears its place is asked for: clear of the fade and of the list request before it. */
const val PLACE_DELAY_MS = 1_000L

/** This many photos in a row failing to load means there is nothing to show for now. */
const val MAX_FAILURES = 5

/** How long the frame keeps to its clock, asking for nothing, after it had nothing to show or was told to slow down. */
const val QUIET_MS = 5 * 60 * 1000L

/** Where the frame's pictures go: a view on the TV, a list in the tests. [I] is a loaded image. */
interface FrameDisplay<I> {
    fun showPhoto(image: I, caption: String)
    fun setPlace(place: String?)
    fun showClockOnly()
}

/** Until when the frame makes no request. Shared by every run in the process, so that stopping and starting it does not cut a quiet time short. */
class Quiet {
    @Volatile var until = 0L
}

/**
 * The frame's loop: takes a batch of photos, shows each for [HOLD_MS] while the next one loads,
 * then takes another. Whenever there is nothing to show (an empty batch, [MAX_FAILURES] photos
 * in a row that will not load, anything unexpected) it shows the clock and asks for nothing for
 * [QUIET_MS].
 *
 * Being told to slow down ([RateLimitedException]), by the list or by a place lookup, starts the
 * same quiet time and ends place lookups for the rest of this run. The photos already in hand
 * play out, since showing them needs no request.
 *
 * A place lookup is never cut short: stopping one that Google is refusing would hide the refusal
 * and send another with the next photo. Instead only one runs at a time, and a place that
 * arrives after its photo has gone is dropped.
 */
class FrameShow<I>(
    private val nextBatch: suspend () -> List<FramePhoto>,
    private val load: suspend (FramePhoto) -> I?,
    private val lookUpPlace: suspend (FramePhoto) -> String?,
    private val display: FrameDisplay<I>,
    private val caption: (FramePhoto) -> String,
    private val quiet: Quiet,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var places = true
    private var showing: FramePhoto? = null

    /** Runs until cancelled. */
    suspend fun run(): Nothing = coroutineScope {
        var lookup: Job? = null
        while (true) {
            val wait = quiet.until - now()
            if (wait > 0) {
                showing = null
                display.showClockOnly()
                delay(wait)
            }
            val batch = try {
                nextBatch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RateLimitedException) {
                Log.w(TAG, "Frame: told to slow down: ${e.message}")
                slowDown()
                continue
            } catch (e: Exception) {
                Log.w(TAG, "Frame: failed, back to the clock", e)
                emptyList()
            }

            var failures = 0
            var shownAny = false
            var image = batch.firstOrNull()?.let { load(it) }
            for ((index, photo) in batch.withIndex()) {
                val current = image
                val since = now()
                if (current == null) {
                    if (++failures >= MAX_FAILURES) {
                        Log.w(TAG, "Frame: $failures photos in a row would not load")
                        shownAny = false
                        break
                    }
                } else {
                    failures = 0
                    shownAny = true
                    showing = photo
                    display.showPhoto(current, caption(photo))
                    if (places && lookup?.isActive != true) {
                        lookup = launch { place(photo) }
                    }
                }
                // The next photo loads while this one has the screen, once it has finished appearing.
                val next = batch.getOrNull(index + 1)
                if (current != null && next != null) delay(FADE_MS)
                image = next?.let { load(it) }
                if (current != null) delay((HOLD_MS - (now() - since)).coerceAtLeast(0))
            }
            if (!shownAny) quiet.until = maxOf(quiet.until, now() + QUIET_MS)
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException()
    }

    /** Asks where [photo] was taken and shows it, if that photo is still the one on screen by then. */
    private suspend fun place(photo: FramePhoto) {
        delay(PLACE_DELAY_MS)
        if (!places || showing !== photo) return
        try {
            val place = lookUpPlace(photo)
            if (showing === photo) display.setPlace(place)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RateLimitedException) {
            Log.w(TAG, "Frame: told to slow down by a place lookup: ${e.message}")
            slowDown()
        } catch (e: Exception) {
            // A caption without a place.
        }
    }

    private fun slowDown() {
        places = false
        quiet.until = maxOf(quiet.until, now() + QUIET_MS)
    }
}
