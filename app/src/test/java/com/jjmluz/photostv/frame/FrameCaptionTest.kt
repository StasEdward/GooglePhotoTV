package com.jjmluz.photostv.frame

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class FrameCaptionTest {

    private val day = LocalDate.of(2023, 4, 12)

    @Test
    fun `the caption is the album and the long date`() {
        assertEquals("Кипр 04.2023 · 12 апреля 2023 г.", frameCaption("Кипр 04.2023", day, Locale.forLanguageTag("ru")))
        assertEquals("Cyprus · April 12, 2023", frameCaption("Cyprus", day, Locale.ENGLISH))
    }

    @Test
    fun `without an album the caption is the date`() {
        assertEquals("April 12, 2023", frameCaption(null, day, Locale.ENGLISH))
        assertEquals("April 12, 2023", frameCaption("  ", day, Locale.ENGLISH))
    }
}
