package com.jjmluz.photostv.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class SavedMonthsTest {

    @Test
    fun `saved months are read back in the order they were saved`() {
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2025, 3)), parseMonths("2026-12,2025-03"))
    }

    @Test
    fun `nothing saved is no months`() {
        assertEquals(emptyList<YearMonth>(), parseMonths(null))
        assertEquals(emptyList<YearMonth>(), parseMonths(""))
    }

    @Test
    fun `what cannot be read as a month is left out`() {
        assertEquals(listOf(YearMonth.of(2024, 1)), parseMonths("2024-01,rubbish,"))
    }

    @Test
    fun `months are saved under the account, or under a common name without one`() {
        assertEquals("months:me@example.com", monthsKey("me@example.com"))
        assertEquals("months", monthsKey(null))
    }
}
