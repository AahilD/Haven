package com.haven.app.llm

import com.haven.app.llm.agent.ToolRelevance
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRelevanceTest {

    private val all = listOf(
        "get_today_events", "create_event",
        "list_tasks", "create_task",
        "follow_topic",
        "open_app", "set_timer",
        "remember", "search_memories",
        "web_search", "wikipedia_lookup"
    ).map { Tool(name = it, description = it, parameters = emptyMap()) }

    private fun selectNames(message: String) = ToolRelevance.select(message, all).map { it.name }

    /**
     * The regression that produced "web search failed": knowledge tools were keyword-gated, and
     * "do some research on X" contains none of the keywords, so the model was never offered a way
     * to look anything up. Search is now unconditional.
     */
    @Test
    fun `search is always offered, whatever the phrasing`() {
        for (message in listOf(
            "do some research on the a6700",
            "what is the capital of Peru",
            "tell me about MKBHD",
            "hey",
            ""
        )) {
            assertTrue("message=$message", selectNames(message).containsAll(listOf("web_search", "wikipedia_lookup")))
        }
    }

    @Test
    fun `an unrelated question does not drag in device or calendar tools`() {
        val selected = selectNames("what is the capital of Peru")
        assertTrue(selected.none { it in setOf("open_app", "set_timer", "create_event", "create_task") })
    }

    @Test
    fun `calendar wording offers calendar tools`() {
        assertTrue(selectNames("what's on my calendar tomorrow").contains("get_today_events"))
    }

    @Test
    fun `task wording offers task tools`() {
        assertTrue(selectNames("add a task to buy milk").contains("create_task"))
    }

    @Test
    fun `device wording offers device tools`() {
        assertTrue(selectNames("set a timer for 10 minutes").contains("set_timer"))
    }

    /** Anything about the user personally should be able to reach stored memories. */
    @Test
    fun `personal phrasing offers memory tools`() {
        assertTrue(selectNames("what do you know about me").contains("search_memories"))
        assertTrue(selectNames("remember that I like mangoes").contains("remember"))
    }
}
