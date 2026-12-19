package com.jjmluz.photostv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchVoiceTest {

    private val tv = "com.google.android.katniss" to "VoiceInputActivity"
    private val speech = "com.google.android.tts" to "GoogleTTSActivity"

    @Test
    fun `of the apps that can listen, the TV's own voice search is asked`() {
        assertEquals(tv, voiceHandler(listOf(speech, tv)))
        assertEquals(tv, voiceHandler(listOf(tv, speech)))
    }

    @Test
    fun `without the TV's voice search, the first app that can listen is asked`() {
        assertEquals(speech, voiceHandler(listOf(speech, "other.app" to "Listen")))
    }

    @Test
    fun `no app that can listen, none to ask`() {
        assertNull(voiceHandler(emptyList()))
    }
}
