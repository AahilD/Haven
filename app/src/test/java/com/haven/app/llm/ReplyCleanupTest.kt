package com.haven.app.llm

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for the openers Ghost adds to its own replies.
 *
 * Every "strips" case below was seen on-device; the "leaves alone" cases guard the risk that comes
 * with fixing them, which is eating the first words of a reply that merely mentions ghosts.
 */
class ReplyCleanupTest {

    @Test
    fun `strips the opener seen on-device`() {
        assertEquals(
            "I can tell you about the latest MacBook Pros.",
            ReplyCleanup.stripSelfIntroduction("Ghost here. I can tell you about the latest MacBook Pros.")
        )
    }

    @Test
    fun `strips the bare colon form the original pattern covered`() {
        assertEquals("hello there", ReplyCleanup.stripSelfIntroduction("Ghost: hello there"))
    }

    @Test
    fun `strips first-person and em-dash variants`() {
        assertEquals("here's the answer.", ReplyCleanup.stripSelfIntroduction("I'm Ghost — here's the answer."))
        assertEquals("the weather is 12 degrees.", ReplyCleanup.stripSelfIntroduction("Ghost here, the weather is 12 degrees."))
        assertEquals("ready.", ReplyCleanup.stripSelfIntroduction("This is Ghost speaking. ready."))
    }

    @Test
    fun `leaves a reply that genuinely starts with the word`() {
        val text = "Ghosts are a folklore staple worldwide."
        assertEquals(text, ReplyCleanup.stripSelfIntroduction(text))
    }

    @Test
    fun `leaves an ordinary reply untouched`() {
        val text = "The newest MacBook Pros are powered by Apple's latest silicon."
        assertEquals(text, ReplyCleanup.stripSelfIntroduction(text))
    }

    @Test
    fun `strips only the leading occurrence`() {
        assertEquals(
            "the name Ghost: comes from the icon.",
            ReplyCleanup.stripSelfIntroduction("Ghost: the name Ghost: comes from the icon.")
        )
    }

    @Test
    fun `handles an empty reply`() {
        assertEquals("", ReplyCleanup.stripSelfIntroduction(""))
    }
}
