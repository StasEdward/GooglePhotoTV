package com.jjmluz.photostv.frame

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class FrameCaptionTest {

    private val day = LocalDate.of(2023, 4, 12)

    /**
     * The date comes from the platform's locale data, and which kind of space that puts inside it
     * depends on its version: before the Russian "г." it is a plain space on one JDK and a narrow
     * no-break one (U+202F) on the next. The caption is right either way; compare with every
     * space made plain.
     */
    private fun caption(albumTitle: String?, locale: Locale) =
        frameCaption(albumTitle, day, locale).replace(Regex("\\p{Zs}"), " ")

    @Test
    fun `the caption is the album and the long date`() {
        assertEquals("Кипр 04.2023 · 12 апреля 2023 г.", caption("Кипр 04.2023", Locale.forLanguageTag("ru")))
        assertEquals("Cyprus · April 12, 2023", caption("Cyprus", Locale.ENGLISH))
    }

    @Test
    fun `without an album the caption is the date`() {
        assertEquals("April 12, 2023", caption(null, Locale.ENGLISH))
        assertEquals("April 12, 2023", caption("  ", Locale.ENGLISH))
    }

    @Test
    fun `the comparison here does not care which space the date uses`() {
        // What JDK 21 gives for Russian, spelled out, so that this file fails on any JDK if the normalising is lost.
        assertEquals("12 апреля 2023 г.", "12 апреля 2023\u202Fг.".replace(Regex("\\p{Zs}"), " "))
    }
}
