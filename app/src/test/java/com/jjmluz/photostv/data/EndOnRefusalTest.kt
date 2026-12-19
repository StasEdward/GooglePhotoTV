package com.jjmluz.photostv.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class EndOnRefusalTest {

    private val page = Page(listOf("a", "b"), "next")

    @Test
    fun `a page that loads is passed on as it is`() = runTest {
        assertEquals(page, endOnRefusal<String>(null) { page })
        assertEquals(page, endOnRefusal<String>("token") { page })
    }

    @Test
    fun `a later page that is refused ends the list`() = runTest {
        val ended = endOnRefusal<String>("token") { throw IOException("EzkLib: empty reply") }
        assertEquals(emptyList<String>(), ended.items)
        assertNull(ended.nextPageId)
    }

    @Test
    fun `the first page failing is still a failure`() {
        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking { endOnRefusal<String>(null) { throw IOException("boom") } }
        }
    }

    @Test
    fun `a rate limit or a lost session on a later page is not the end of the list`() {
        assertThrows(RateLimitedException::class.java) {
            kotlinx.coroutines.runBlocking { endOnRefusal<String>("token") { throw RateLimitedException("EzkLib") } }
        }
        assertThrows(NotSignedInException::class.java) {
            kotlinx.coroutines.runBlocking { endOnRefusal<String>("token") { throw NotSignedInException() } }
        }
    }
}
