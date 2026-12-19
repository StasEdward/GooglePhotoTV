package com.jjmluz.photostv.frame

import android.content.Context
import android.util.Log
import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem
import com.jjmluz.photostv.data.PhotosApi
import com.jjmluz.photostv.data.RateLimitedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.random.Random

private const val TAG = "PhotosTV"

/** Requests back to back get refused: this long passes between any two of the frame's. */
const val GAP_MS = 700L

/** How many photos the frame shows from an album before moving to the next. */
const val ALBUM_PHOTOS = 20

/** How many photos it takes at a time from the library, when there are no albums. */
const val LIBRARY_PHOTOS = 30

/** How long the list of albums is trusted before it is read again. */
const val ALBUMS_TTL_MS = 6 * 60 * 60 * 1000L

/** After this many albums in a row that cannot be read, the frame stops trying for now. */
private const val MAX_FAILED_ALBUMS = 2

/** A photo for the frame, with the album it comes from, if it comes from one. */
data class FramePhoto(val item: MediaItem, val albumTitle: String?)

/** The albums still to show, by key, kept between runs so that a run picks up where the last one stopped. */
interface FrameStore {
    var queue: List<String>
}

/** [FrameStore] in the app's preferences, a queue per account. */
class PrefsFrameStore(context: Context, account: String?) : FrameStore {
    private val prefs = context.getSharedPreferences("frame", Context.MODE_PRIVATE)
    private val key = "queue:${account.orEmpty()}"

    override var queue: List<String>
        get() = prefs.getString(key, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
        set(value) = prefs.edit().putString(key, value.joinToString("\n")).apply()

    /** Forgets the queue, when the account it belongs to is signed out. */
    fun clear() = prefs.edit().remove(key).apply()
}

/**
 * Chooses what the photo frame shows: the albums in a shuffled order, each once before any comes
 * again, and from each a shuffled handful of its photos. Albums are what their owner chose to
 * keep together; the library as a whole also holds screenshots and documents, so it is used only
 * when there is no album to show.
 *
 * Every request waits [GAP_MS] after the one before. [months] are the months the library has
 * photos in, for picking from it at random.
 */
class FrameSource(
    private val api: PhotosApi,
    private val store: FrameStore,
    private val months: () -> List<YearMonth>,
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var albums: List<Album> = emptyList()
    private var albumsReadAt: Long? = null
    private var requested = false

    /**
     * The photos to show next, in order; empty when nothing can be had for now. Being told to slow
     * down is passed on ([RateLimitedException]), so the caller can stay quiet for a while; any
     * other failure just means there is nothing to show.
     */
    suspend fun nextBatch(): List<FramePhoto> = try {
        fromAlbums().ifEmpty { fromLibrary() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: RateLimitedException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Frame: nothing to show: ${e.message}")
        emptyList()
    }

    private suspend fun fromAlbums(): List<FramePhoto> {
        val all = albums()
        if (all.isEmpty()) return emptyList()
        val byKey = all.associateBy { it.key }
        var failed = 0
        // Once round every album at most: after that, none of them has a photo.
        repeat(all.size) {
            val queue = store.queue.filter { it in byKey }.ifEmpty { all.map { it.key }.shuffled(random) }
            val album = byKey.getValue(queue.first())
            store.queue = queue.drop(1)
            val photos = try {
                paced { api.albumItems(album, null) }.items.filterNot { it.isVideo }
            } catch (e: RateLimitedException) {
                throw e
            } catch (e: IOException) {
                // An album that can't be read (one that was shared and no longer is, say) must not
                // cost the frame its photos; but several in a row is the network, not the albums.
                Log.w(TAG, "Frame: an album could not be read: ${e.message}")
                if (++failed >= MAX_FAILED_ALBUMS) return emptyList()
                emptyList()
            }
            if (photos.isNotEmpty()) {
                Log.i(TAG, "Frame: ${photos.size} photos on the first page of an album, ${store.queue.size} albums to go")
                return photos.shuffled(random).take(ALBUM_PHOTOS).map { FramePhoto(it, album.title.ifBlank { null }) }
            }
        }
        return emptyList()
    }

    /** Every album, read a page at a time, and kept for [ALBUMS_TTL_MS]. */
    private suspend fun albums(): List<Album> {
        val readAt = albumsReadAt
        if (readAt != null && now() - readAt < ALBUMS_TTL_MS) return albums
        val all = ArrayList<Album>()
        var page: String? = null
        do {
            val reply = paced { api.albums(page) }
            all += reply.items
            page = reply.nextPageId
        } while (page != null)
        albums = all.distinctBy { it.key }
        albumsReadAt = now()
        return albums
    }

    /** A handful of photos from a month picked at random, or the newest ones when no month is known. */
    private suspend fun fromLibrary(): List<FramePhoto> {
        val known = months()
        val page = if (known.isEmpty()) {
            paced { api.timeline(null) }
        } else {
            val month = known.random(random)
            val start = month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val end = month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            paced { api.timelineAt(random.nextLong(start, end), LIBRARY_PHOTOS) }
        }
        return page.items.filterNot { it.isVideo }.shuffled(random).take(LIBRARY_PHOTOS).map { FramePhoto(it, null) }
    }

    /** Runs [request] no sooner than [GAP_MS] after this source's previous one. */
    private suspend fun <T> paced(request: suspend () -> T): T {
        if (requested) delay(GAP_MS)
        requested = true
        return request()
    }
}
