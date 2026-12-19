package com.jjmluz.photostv.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineAtTest {

    private val photo = MediaItem("p", "u", 1, 1, 0, 0, null)

    /** A library whose date lookup answers [empties] empty pages, each with a token, before the photos. */
    private class Api(private val empties: Int, private val clock: () -> Long, private val found: MediaItem) : PhotosApi(OkHttpClient()) {
        val requests = mutableListOf<Long>()

        override suspend fun timelinePage(pageId: String?, timestamp: Long?, pageSize: Int): Page<MediaItem> {
            requests += clock()
            return if (requests.size <= empties) Page(emptyList(), "token${requests.size}") else Page(listOf(found), null)
        }
    }

    @Test
    fun `a lookup that finds photos at once makes one request`() = runTest {
        val api = Api(empties = 0, clock = { currentTime }, found = photo)
        assertEquals(listOf(photo), api.timelineAt(0, 30).items)
        assertEquals(listOf(0L), api.requests)
    }

    @Test
    fun `the requests that follow an empty page are spaced out`() = runTest {
        val api = Api(empties = 3, clock = { currentTime }, found = photo)
        assertEquals(listOf(photo), api.timelineAt(0, 30).items)
        assertEquals(4, api.requests.size)
        val gaps = api.requests.zipWithNext { a, b -> b - a }
        assertTrue("gaps: $gaps", gaps.all { it >= 700 })
    }
}
