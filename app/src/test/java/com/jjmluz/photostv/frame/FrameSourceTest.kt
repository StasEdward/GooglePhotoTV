package com.jjmluz.photostv.frame

import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem
import com.jjmluz.photostv.data.NotSignedInException
import com.jjmluz.photostv.data.Page
import com.jjmluz.photostv.data.PhotosApi
import com.jjmluz.photostv.data.RateLimitedException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.YearMonth
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class FrameSourceTest {

    private fun photo(key: String) = MediaItem(key, "u", 1, 1, 0, 0, null)
    private fun video(key: String) = MediaItem(key, "u", 1, 1, 0, 0, 1000L)
    private fun photos(prefix: String, count: Int) = (1..count).map { photo("$prefix$it") }
    private fun album(key: String) = Album(key, "Album $key", "cover", 1, null)

    private class MemoryStore(override var queue: List<String> = emptyList()) : FrameStore

    /** Answers from lists, a page of albums per entry of [albumPages], and notes when each request came. */
    private class FakeApi(private val clock: () -> Long) : PhotosApi(OkHttpClient()) {
        var albumPages: List<List<Album>> = emptyList()
        var items: Map<String, List<MediaItem>> = emptyMap()
        var library: List<MediaItem> = emptyList()
        var albumsFailure: Exception? = null
        var failingAlbums: Set<String> = emptySet()
        val calls = mutableListOf<Pair<String, Long>>()

        override suspend fun albums(pageId: String?): Page<Album> {
            calls += "albums:${pageId ?: "first"}" to clock()
            albumsFailure?.let { throw it }
            val page = pageId?.toInt() ?: 0
            return Page(albumPages.getOrElse(page) { emptyList() }, if (page + 1 < albumPages.size) (page + 1).toString() else null)
        }

        override suspend fun albumItems(album: Album, pageId: String?): Page<MediaItem> {
            calls += "items:${album.key}" to clock()
            if (album.key in failingAlbums) throw java.io.IOException("no such album")
            return Page(items[album.key].orEmpty(), null)
        }

        override suspend fun timelineAt(timestamp: Long, pageSize: Int): Page<MediaItem> {
            calls += "timelineAt" to clock()
            return Page(library.take(pageSize), null)
        }

        override suspend fun timeline(pageId: String?): Page<MediaItem> {
            calls += "timeline" to clock()
            return Page(library, null)
        }
    }

    private fun TestScope.api() = FakeApi { currentTime }

    private fun TestScope.source(
        api: PhotosApi,
        store: FrameStore = MemoryStore(),
        months: List<YearMonth> = emptyList(),
        seed: Int = 1,
        now: () -> Long = { currentTime },
    ) = FrameSource(api, store, { months }, Random(seed), now)

    @Test
    fun `a batch is one album's photos without its videos`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A")))
            items = mapOf("A" to listOf(photo("p1"), video("v1"), photo("p2"), video("v2"), photo("p3")))
        }
        val batch = source(api).nextBatch()
        assertEquals(setOf("p1", "p2", "p3"), batch.map { it.item.key }.toSet())
        assertEquals(listOf("Album A"), batch.map { it.albumTitle }.distinct())
    }

    @Test
    fun `no more than twenty photos from an album`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A")))
            items = mapOf("A" to photos("p", 50))
        }
        assertEquals(20, source(api).nextBatch().size)
    }

    @Test
    fun `albums come round once each before any repeats`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B"), album("C")))
            items = mapOf("A" to photos("a", 2), "B" to photos("b", 2), "C" to photos("c", 2))
        }
        val source = source(api)
        val firstRound = (1..3).map { source.nextBatch().first().albumTitle }
        assertEquals(setOf("Album A", "Album B", "Album C"), firstRound.toSet())
        assertTrue(source.nextBatch().first().albumTitle in firstRound)
    }

    @Test
    fun `the queue of albums is kept between runs`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B"), album("C")))
            items = mapOf("A" to photos("a", 2), "B" to photos("b", 2), "C" to photos("c", 2))
        }
        val store = MemoryStore()
        val first = source(api, store, seed = 1).nextBatch().first().albumTitle
        val second = source(api, store, seed = 2).nextBatch().first().albumTitle
        assertNotEquals(first, second)
    }

    @Test
    fun `saved albums that no longer exist are dropped`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A")))
            items = mapOf("A" to photos("a", 2))
        }
        val batch = source(api, MemoryStore(listOf("gone", "A"))).nextBatch()
        assertEquals("Album A", batch.first().albumTitle)
    }

    @Test
    fun `an album with nothing to show is skipped`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B")))
            items = mapOf("A" to listOf(video("v1"), video("v2")), "B" to photos("b", 2))
        }
        // Whatever order the shuffle gives, the first batch is B's.
        assertEquals("Album B", source(api, MemoryStore(listOf("A", "B"))).nextBatch().first().albumTitle)
    }

    @Test
    fun `when every album has nothing to show, the library is used`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B")))
            items = mapOf("A" to listOf(video("v1")), "B" to emptyList())
            library = photos("lib", 4)
        }
        val batch = source(api).nextBatch()
        assertEquals(4, batch.size)
        assertNull(batch.first().albumTitle)
    }

    @Test
    fun `without albums the library is used`() = runTest {
        val api = api().apply { library = photos("lib", 5) + video("v") }
        val batch = source(api, months = listOf(YearMonth.of(2025, 12))).nextBatch()
        assertEquals(5, batch.size)
        assertNull(batch.first().albumTitle)
        assertTrue(api.calls.any { it.first == "timelineAt" })
    }

    @Test
    fun `without albums or months the newest photos are used`() = runTest {
        val api = api().apply { library = photos("lib", 3) }
        assertEquals(3, source(api).nextBatch().size)
        assertTrue(api.calls.any { it.first == "timeline" })
    }

    @Test
    fun `signed out gives nothing`() = runTest {
        val api = api().apply { albumsFailure = NotSignedInException() }
        assertEquals(emptyList<FramePhoto>(), source(api).nextBatch())
    }

    @Test
    fun `a rate limit is passed on`() = runTest {
        val api = api().apply { albumsFailure = RateLimitedException("Z5xsfc") }
        try {
            source(api).nextBatch()
            fail("the rate limit was swallowed")
        } catch (e: RateLimitedException) {
            // What the caller needs to know to back off.
        }
    }

    @Test
    fun `requests are at least 700 ms apart`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A")), listOf(album("B")))
            items = mapOf("A" to listOf(video("v")), "B" to photos("b", 2))
        }
        source(api, MemoryStore(listOf("A", "B"))).nextBatch()
        val times = api.calls.map { it.second }
        assertTrue("several requests were made: ${api.calls}", times.size >= 4)
        assertTrue("gaps: ${times.zipWithNext { a, b -> b - a }}", times.zipWithNext { a, b -> b - a }.all { it >= 700 })
    }

    @Test
    fun `the album list is read again only after six hours`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A")))
            items = mapOf("A" to photos("a", 2))
        }
        var later = 0L
        val source = source(api, now = { currentTime + later })
        fun albumListReads() = api.calls.count { it.first == "albums:first" }

        source.nextBatch()
        later = 60 * 60 * 1000L
        source.nextBatch()
        assertEquals(1, albumListReads())

        later = 7 * 60 * 60 * 1000L
        source.nextBatch()
        assertEquals(2, albumListReads())
    }

    @Test
    fun `an album whose page cannot be had is passed over`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B")))
            items = mapOf("B" to photos("b", 2))
            failingAlbums = setOf("A")
        }
        assertEquals("Album B", source(api, MemoryStore(listOf("A", "B"))).nextBatch().first().albumTitle)
    }

    @Test
    fun `after two albums in a row fail, the rest are left for later`() = runTest {
        val api = api().apply {
            albumPages = listOf(listOf(album("A"), album("B"), album("C")))
            items = mapOf("C" to photos("c", 2))
            failingAlbums = setOf("A", "B", "C")
        }
        assertEquals(emptyList<FramePhoto>(), source(api, MemoryStore(listOf("A", "B", "C"))).nextBatch())
        assertEquals(2, api.calls.count { it.first.startsWith("items:") })
    }
}
