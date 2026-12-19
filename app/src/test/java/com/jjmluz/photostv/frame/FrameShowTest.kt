package com.jjmluz.photostv.frame

import com.jjmluz.photostv.data.MediaItem
import com.jjmluz.photostv.data.RateLimitedException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

@OptIn(ExperimentalCoroutinesApi::class)
class FrameShowTest {

    private fun photo(key: String) = FramePhoto(MediaItem(key, "u", 1, 1, 0, 0, null), "Album")
    private fun photos(prefix: String, count: Int) = (1..count).map { photo("$prefix$it") }

    /** What the frame was told to show, and when. */
    private class Display(private val clock: () -> Long) : FrameDisplay<String> {
        val events = mutableListOf<Pair<String, Long>>()
        override fun showPhoto(image: String, caption: String) { events += "photo:$image" to clock() }
        override fun setPlace(place: String?) { events += "place:$place" to clock() }
        override fun showClockOnly() { events += "clock" to clock() }
        fun times(prefix: String) = events.filter { it.first.startsWith(prefix) }.map { it.second }
        fun names(prefix: String) = events.filter { it.first.startsWith(prefix) }.map { it.first.substringAfter(':') }
    }

    /** A show over [batches], served in order and then empty; every request and load is timed. */
    private class Rig(scope: TestScope, val batches: MutableList<() -> List<FramePhoto>>) {
        val clock = { scope.currentTime }
        val display = Display(clock)
        val quiet = Quiet()
        val batchTimes = mutableListOf<Long>()
        val loadTimes = mutableListOf<Pair<String, Long>>()
        val lookups = mutableListOf<Pair<String, Long>>()
        var load: suspend (FramePhoto) -> String? = { it.item.key }
        var place: suspend (FramePhoto) -> String? = { null }

        fun show() = FrameShow(
            nextBatch = {
                batchTimes += clock()
                if (batches.isEmpty()) emptyList() else batches.removeAt(0)()
            },
            load = { loadTimes += it.item.key to clock(); load(it) },
            lookUpPlace = { lookups += it.item.key to clock(); place(it) },
            display = display,
            caption = { it.item.key },
            quiet = quiet,
            now = clock,
        )
    }

    private fun TestScope.rig(vararg batches: () -> List<FramePhoto>) = Rig(this, batches.toMutableList())

    @Test
    fun `photos are shown in turn, each for fifteen seconds`() = runTest {
        val rig = rig({ photos("p", 3) })
        val job = launch { rig.show().run() }
        advanceTimeBy(40_000)
        job.cancel()
        assertEquals(listOf("p1", "p2", "p3"), rig.display.names("photo"))
        assertEquals(listOf(0L, 15_000L, 30_000L), rig.display.times("photo"))
    }

    @Test
    fun `the next photo starts loading only after the one showing has faded in`() = runTest {
        val rig = rig({ photos("p", 2) })
        val job = launch { rig.show().run() }
        advanceTimeBy(5_000)
        job.cancel()
        assertEquals(listOf("p1" to 0L, "p2" to 1_000L), rig.loadTimes)
    }

    @Test
    fun `a refused place lookup ends lookups for the run and keeps the frame quiet for five minutes`() = runTest {
        val rig = rig({ photos("a", 2) }, { photos("b", 2) }, { photos("c", 2) })
        rig.place = { throw RateLimitedException("fDcn4b") }
        val job = launch { rig.show().run() }
        advanceTimeBy(20 * MINUTE)
        job.cancel()

        assertEquals("one lookup, then no more: ${rig.lookups}", 1, rig.lookups.size)
        val refusedAt = rig.lookups.single().second
        // The batch showing plays out, since its photos need no request; the next list waits.
        assertEquals(0L, rig.batchTimes[0])
        assertTrue("next list at ${rig.batchTimes[1]}, refused at $refusedAt", rig.batchTimes[1] >= refusedAt + 5 * MINUTE)
        assertTrue("the frame keeps to its clock meanwhile", rig.display.times("clock").any { it < rig.batchTimes[1] })
    }

    @Test
    fun `a place that arrives late is not put on the next photo, and no second lookup starts meanwhile`() = runTest {
        val rig = rig({ photos("p", 3) })
        rig.place = { delay(20_000); "Paris (${it.item.key})" }
        val job = launch { rig.show().run() }
        advanceTimeBy(16_000)
        assertEquals("p2 is showing, p1's lookup is still out", listOf("p1"), rig.lookups.map { it.first })
        advanceTimeBy(30_000)
        job.cancel()
        assertFalse("p1's place must not land on another photo: ${rig.display.events}", "Paris (p1)" in rig.display.names("place"))
        assertEquals("p2 was skipped while p1's lookup ran; p3 got one", listOf("p1", "p3"), rig.lookups.map { it.first })
    }

    @Test
    fun `a place that arrives in time is shown`() = runTest {
        val rig = rig({ photos("p", 1) })
        rig.place = { "Paris" }
        val job = launch { rig.show().run() }
        advanceTimeBy(10_000)
        job.cancel()
        assertEquals(listOf("Paris"), rig.display.names("place"))
    }

    @Test
    fun `a rate limit on the list is five minutes of clock and no place lookups after it`() = runTest {
        val rig = rig({ throw RateLimitedException("Z5xsfc") }, { photos("p", 2) })
        val job = launch { rig.show().run() }
        advanceTimeBy(7 * MINUTE)
        job.cancel()
        assertEquals(listOf(0L, 5 * MINUTE), rig.batchTimes.take(2))
        assertTrue(rig.display.times("clock").isNotEmpty())
        assertEquals(listOf("p1", "p2"), rig.display.names("photo"))
        assertEquals(emptyList<Pair<String, Long>>(), rig.lookups)
    }

    @Test
    fun `nothing to show is five minutes of clock`() = runTest {
        val rig = rig({ emptyList() }, { photos("p", 1) })
        val job = launch { rig.show().run() }
        advanceTimeBy(6 * MINUTE)
        job.cancel()
        assertEquals(listOf(0L, 5 * MINUTE), rig.batchTimes.take(2))
        assertEquals(listOf(5 * MINUTE), rig.display.times("photo"))
    }

    @Test
    fun `five photos in a row that will not load mean the clock`() = runTest {
        val rig = rig({ photos("p", 8) }, { photos("q", 1) })
        rig.load = { if (it.item.key.startsWith("p")) null else it.item.key }
        val job = launch { rig.show().run() }
        advanceTimeBy(6 * MINUTE)
        job.cancel()
        assertEquals("gave up after five", 5, rig.loadTimes.count { it.first.startsWith("p") })
        assertTrue(rig.display.times("clock").isNotEmpty())
        assertTrue("next list after five minutes: ${rig.batchTimes}", rig.batchTimes[1] >= 5 * MINUTE)
    }

    @Test
    fun `quiet time carries over to a new run`() = runTest {
        val rig = rig({ photos("p", 1) })
        rig.quiet.until = 3 * MINUTE
        val job = launch { rig.show().run() }
        advanceTimeBy(4 * MINUTE)
        job.cancel()
        assertEquals(3 * MINUTE, rig.batchTimes.first())
        assertEquals(0L, rig.display.times("clock").first())
    }

    @Test
    fun `a failure nobody expected is five minutes of clock, not a crash`() = runTest {
        val rig = rig({ error("boom") }, { photos("p", 1) })
        val job = launch { rig.show().run() }
        advanceTimeBy(6 * MINUTE)
        job.cancel()
        assertEquals(listOf(0L, 5 * MINUTE), rig.batchTimes.take(2))
        assertEquals(listOf("p1"), rig.display.names("photo"))
    }
}
