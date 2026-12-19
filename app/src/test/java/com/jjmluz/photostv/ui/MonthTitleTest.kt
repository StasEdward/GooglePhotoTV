package com.jjmluz.photostv.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

class MonthTitleTest {

    @Test
    fun `month title is the capitalised standalone month and the year`() {
        assertEquals("Июнь 2026", monthTitle(YearMonth.of(2026, 6), Locale.forLanguageTag("ru")))
        assertEquals("June 2026", monthTitle(YearMonth.of(2026, 6), Locale.ENGLISH))
    }
}
