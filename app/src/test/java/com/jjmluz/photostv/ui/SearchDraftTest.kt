package com.jjmluz.photostv.ui

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchDraftTest {

    @Test
    fun `typing starts with the last search selected, so that new words replace it`() {
        val draft = draftOf("sea")

        assertEquals("sea", draft.text)
        assertEquals(TextRange(0, 3), draft.selection)
    }

    @Test
    fun `typing the first search starts from nothing`() {
        assertEquals(TextRange(0, 0), draftOf("").selection)
    }
}
