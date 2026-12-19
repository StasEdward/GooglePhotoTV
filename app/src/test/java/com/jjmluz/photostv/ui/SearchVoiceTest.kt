package com.jjmluz.photostv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchVoiceTest {

    private val tv = "com.google.android.katniss" to "VoiceInputActivity"
    private val speech = "com.google.android.tts" to "GoogleTTSActivity"

    @Test
    fun `of the apps that can listen, one that hands the words back is asked`() {
        assertEquals(speech, voiceHandler(listOf(speech, tv)))
        assertEquals(speech, voiceHandler(listOf(tv, speech)))
    }

    @Test
    fun `the TV's voice search, which keeps the words, is asked only when nothing else can listen`() {
        assertEquals(tv, voiceHandler(listOf(tv)))
    }

    @Test
    fun `no app that can listen, none to ask`() {
        assertNull(voiceHandler(emptyList()))
    }
}
