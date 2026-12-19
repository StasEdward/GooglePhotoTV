package com.jjmluz.photostv.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class OnThisDayTest {

    private val today = LocalDate.of(2026, 12, 19)

    private fun item(key: String, date: String) =
        MediaItem(key, "u", 1, 1, LocalDateTime.parse("${date}T12:00:00").toInstant(ZoneOffset.UTC).toEpochMilli(), 0, null)

    @Test
    fun `only years whose month has photos are asked for`() {
        val months = listOf(YearMonth.of(2025, 12), YearMonth.of(2023, 12), YearMonth.of(2023, 11))
        assertEquals(listOf(LocalDate.of(2025, 12, 19), LocalDate.of(2023, 12, 19)), memoryDates(today, months))
    }

    @Test
    fun `nothing is asked for before the month index has loaded`() {
        assertEquals(emptyList<LocalDate>(), memoryDates(today, emptyList()))
    }

    @Test
    fun `no more than ten years back`() {
        val months = (2010..2025).map { YearMonth.of(it, 12) }
        assertEquals((2016..2025).reversed().map { LocalDate.of(it, 12, 19) }, memoryDates(today, months))
    }

    @Test
    fun `the 29th of February only matches leap years`() {
        val months = (2020..2027).map { YearMonth.of(it, 2) }
        assertEquals(listOf(LocalDate.of(2024, 2, 29), LocalDate.of(2020, 2, 29)), memoryDates(LocalDate.of(2028, 2, 29), months))
    }

    @Test
    fun `only photos taken on that date count`() {
        val items = listOf(item("a", "2025-12-20"), item("b", "2025-12-19"), item("c", "2025-12-18"))
        assertEquals(listOf("b"), itemsOn(LocalDate.of(2025, 12, 19), items).map { it.key })
    }

    private class FakeApi(val answer: () -> Page<MediaItem>) : PhotosApi(OkHttpClient()) {
        var requests = 0
        override suspend fun timelineAt(timestamp: Long, pageSize: Int): Page<MediaItem> {
            requests++
            return answer()
        }
    }

    @Test
    fun `a rate limit stops the lookup and that year is asked for again next time`() = runTest {
        var limited = true
        val api = FakeApi { if (limited) throw RateLimitedException("lcxiM") else Page(emptyList(), null) }
        val onThisDay = OnThisDay(api, this)
        val months = listOf(YearMonth.of(2025, 12), YearMonth.of(2024, 12))

        onThisDay.load(today, months)
        advanceUntilIdle()
        assertEquals("stops at the refusal", 1, api.requests)

        limited = false
        onThisDay.load(today, months)
        advanceUntilIdle()
        assertEquals("both years, the refused one again", 3, api.requests)
    }

    @Test
    fun `a year that fails for another reason is skipped and the rest are still asked for`() = runTest {
        var first = true
        val api = FakeApi { if (first) { first = false; throw java.io.IOException("boom") } else Page(listOf(item("b", "2024-12-19")), null) }
        val onThisDay = OnThisDay(api, this)

        onThisDay.load(today, listOf(YearMonth.of(2025, 12), YearMonth.of(2024, 12)))
        advanceUntilIdle()

        assertEquals(2, api.requests)
        assertEquals(listOf(2), onThisDay.memories.value.map { it.yearsAgo })
    }
}
