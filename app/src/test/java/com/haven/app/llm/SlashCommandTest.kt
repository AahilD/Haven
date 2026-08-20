package com.haven.app.llm

import com.haven.app.llm.agent.SlashCommand
import com.haven.app.llm.agent.ToolRelevance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlashCommandTest {

    @Test
    fun `a command names the tools and is stripped from the message`() {
        val parsed = SlashCommand.parse("/wiki what are mangoes")
        assertEquals(setOf("wikipedia_lookup"), parsed.toolNames)
        assertEquals("what are mangoes", parsed.message)
    }

    @Test
    fun `commands are case-insensitive and tolerate extra spacing`() {
        assertEquals(setOf("web_search"), SlashCommand.parse("/Search   latest M5 benchmarks").toolNames)
        assertEquals("latest M5 benchmarks", SlashCommand.parse("/Search   latest M5 benchmarks").message)
    }

    /** An empty set is a real answer — "use no tools" — and must not be confused with null. */
    @Test
    fun `model command asks for no tools at all`() {
        val parsed = SlashCommand.parse("/model what is the capital of Peru")
        assertEquals(emptySet<String>(), parsed.toolNames)
        assertEquals("what is the capital of Peru", parsed.message)
    }

    @Test
    fun `no command means fall back to keyword matching`() {
        val parsed = SlashCommand.parse("what is the capital of Peru")
        assertNull(parsed.toolNames)
        assertEquals("what is the capital of Peru", parsed.message)
    }

    @Test
    fun `an unrecognised slash word is left as ordinary text`() {
        val parsed = SlashCommand.parse("/notacommand hello")
        assertNull(parsed.toolNames)
        assertEquals("/notacommand hello", parsed.message)
    }

    @Test
    fun `a slash mid-message is not a command`() {
        val parsed = SlashCommand.parse("what does TCP/IP stand for")
        assertNull(parsed.toolNames)
        assertEquals("what does TCP/IP stand for", parsed.message)
    }

    @Test
    fun `a bare command keeps something for the model to read`() {
        val parsed = SlashCommand.parse("/wiki")
        assertEquals(setOf("wikipedia_lookup"), parsed.toolNames)
        assertTrue(parsed.message.isNotBlank())
    }

    // ── interaction with tool selection ─────────────────────────────────────

    private val all = listOf(
        "get_today_events", "create_event", "list_tasks", "create_task",
        "open_app", "set_timer", "remember", "web_search", "wikipedia_lookup"
    ).map { Tool(name = it, description = it, parameters = emptyMap()) }

    @Test
    fun `a forced set overrides keyword matching entirely`() {
        // Wording that would normally pull in calendar tools.
        val selected = ToolRelevance.select(
            "what's on my calendar tomorrow",
            all,
            forcedToolNames = setOf("wikipedia_lookup")
        )
        assertEquals(listOf("wikipedia_lookup"), selected.map { it.name })
    }

    @Test
    fun `forcing an empty set sends no tools, which keyword matching would never do`() {
        assertTrue(ToolRelevance.select("what's on my calendar tomorrow", all, forcedToolNames = emptySet()).isEmpty())
        // ...whereas the same message without a command always offers search at minimum.
        assertTrue(ToolRelevance.select("what's on my calendar tomorrow", all).isNotEmpty())
    }

    @Test
    fun `every advertised command resolves to known tools`() {
        val knownNames = all.map { it.name }.toSet() + setOf(
            "get_month_events", "delete_event", "complete_task", "delete_task",
            "follow_topic", "unfollow_topic", "list_followed_topics",
            "call_number", "send_text", "media_control", "set_alarm",
            "list_memories", "search_memories", "forget"
        )
        for (command in SlashCommand.available) {
            val tools = SlashCommand.parse("/$command something").toolNames
            assertTrue("/$command did not parse", tools != null)
            assertTrue("/$command names unknown tools: ${tools!! - knownNames}", knownNames.containsAll(tools))
        }
    }
}
