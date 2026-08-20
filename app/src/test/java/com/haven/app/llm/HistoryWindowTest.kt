package com.haven.app.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryWindowTest {

    private fun short(n: Int) = List(n) { 100 }

    @Test
    fun `a small conversation is never trimmed`() {
        assertEquals(0, HistoryWindow.dropCount(short(10)))
        assertEquals(0, HistoryWindow.dropCount(emptyList()))
        assertEquals(0, HistoryWindow.dropCount(listOf(999_999)))
    }

    @Test
    fun `many short messages are capped by count`() {
        assertEquals(HistoryWindow.CHUNK, HistoryWindow.dropCount(short(HistoryWindow.MAX_MESSAGES + 1)))
    }

    /**
     * The reason this counts characters rather than messages: a handful of long answers costs far
     * more to replay than a message count suggests. Six 3,000-character replies are well under the
     * message cap and roughly triple the character budget.
     */
    @Test
    fun `a few long messages are trimmed even though the count is small`() {
        val longReplies = List(6) { 3_000 }
        assertTrue("6 long messages should be trimmed", HistoryWindow.dropCount(longReplies) > 0)
    }

    @Test
    fun `what remains fits the budget, or is a single message that cannot be dropped`() {
        val cases = listOf(short(40), List(10) { 5_000 }, List(30) { 400 }, List(3) { 20_000 })
        for (lengths in cases) {
            val kept = lengths.drop(HistoryWindow.dropCount(lengths))
            assertTrue("kept must never be empty", kept.isNotEmpty())
            assertTrue(
                "kept=${kept.sum()} chars from ${lengths.size} msgs",
                kept.sum() <= HistoryWindow.MAX_CHARS || kept.size == 1
            )
        }
    }

    /**
     * The property the whole design rests on. Every change to the replayed prefix invalidates
     * GhostProvider's cached session, and a rebuild was measured on-device at ~29s against ~1.3s
     * for a reuse — so a trim point that moved every turn would be worse than no trimming at all.
     */
    @Test
    fun `the drop count holds still across a run of turns`() {
        val base = HistoryWindow.MAX_MESSAGES + 1
        val expected = HistoryWindow.dropCount(short(base))
        for (n in base until base + HistoryWindow.CHUNK) {
            assertEquals("n=$n", expected, HistoryWindow.dropCount(short(n)))
        }
        assertEquals(expected + HistoryWindow.CHUNK, HistoryWindow.dropCount(short(base + HistoryWindow.CHUNK)))
    }

    @Test
    fun `the newest message is never dropped`() {
        for (lengths in listOf(listOf(50_000, 50_000), List(5) { 100_000 })) {
            assertTrue(HistoryWindow.dropCount(lengths) <= lengths.size - 1)
        }
    }

    @Test
    fun `trim keeps the most recent messages in order`() {
        val history = (1..40).map { "m$it" }
        val kept = HistoryWindow.trim(history) { 400 }
        assertEquals("m40", kept.last())
        assertEquals(kept, kept.sortedBy { it.removePrefix("m").toInt() })
    }
}
