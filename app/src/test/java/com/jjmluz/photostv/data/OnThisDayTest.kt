package com.jjmluz.photostv.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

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
}
