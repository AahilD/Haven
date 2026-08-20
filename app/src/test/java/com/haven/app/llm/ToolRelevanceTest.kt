package com.haven.app.llm

import com.haven.app.llm.agent.ToolRelevance
import com.haven.app.llm.agent.retrieval.ToolGroups
import com.haven.app.llm.tools.CalendarTools
import com.haven.app.llm.tools.DeviceTools
import com.haven.app.llm.tools.GhostMemoryTools
import com.haven.app.llm.tools.NewsTools
import com.haven.app.llm.tools.TaskTools
import com.haven.app.llm.tools.WebSearchTools
import com.haven.app.llm.tools.WikiTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs against the **real** tool declarations, not fixtures: a stand-in with `description = name`
 * would pass while the shipped descriptions failed, which is the bug class this replaced.
 */
class ToolRelevanceTest {

    private val all = CalendarTools.tools + TaskTools.tools + NewsTools.tools + DeviceTools.tools +
        GhostMemoryTools.tools + WikiTools.tools + WebSearchTools.tools

    private fun selectNames(message: String) = ToolRelevance.select(message, all).map { it.name }

    private fun groupsFor(message: String) =
        ToolRelevance.select(message, all).map { ToolGroups.groupOf(it.name) }.toSet()

    // ── the always-offered core ─────────────────────────────────────────────

    /**
     * Ranking can't fix this on its own — the give-away word is a product name that scores against
     * nothing — so search stays unconditional.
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

    // ── the fast path ───────────────────────────────────────────────────────

    @Test
    fun `an unrelated question sends only the core, not the personal tools`() {
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("what is the capital of Peru"))
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("explain how a car engine works"))
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("how do i make sourdough starter"))
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("who won the world cup in 2018"))
    }

    /**
     * The two highest-scoring wrong answers found while calibrating: "phones" folds to "phone" in
     * call_number's description, "rust and go" brushes calendar. Both score under 2.0 where genuine
     * matches score over 3.0. If a change narrows that gap, these fail first.
     */
    @Test
    fun `incidental word collisions stay below the floor`() {
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("tell me about the latest pixel phones"))
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("what's the difference between rust and go"))
    }

    /**
     * The old hard include pulled in calendar, tasks *and* memory on any first-person word — twelve
     * schemas for a camera question. The boost is now below the floor, so it can't do that.
     */
    @Test
    fun `first-person phrasing alone does not drag in the personal groups`() {
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("i want to know about the a6700"))
        assertEquals(setOf(ToolGroups.SEARCH), groupsFor("i think my flight is cheaper on a tuesday"))
    }

    // ── each group is reachable ─────────────────────────────────────────────

    @Test
    fun `calendar wording offers calendar tools`() {
        assertTrue(selectNames("what's on my calendar tomorrow").contains("get_today_events"))
        assertTrue(selectNames("am i free thursday afternoon").contains("get_today_events"))
    }

    @Test
    fun `task wording offers task tools`() {
        assertTrue(selectNames("add a task to buy milk").contains("create_task"))
        assertTrue(selectNames("what's on my todo list").contains("list_tasks"))
    }

    @Test
    fun `device wording offers device tools`() {
        assertTrue(selectNames("set a timer for 10 minutes").contains("set_timer"))
        assertTrue(selectNames("open spotify").contains("open_app"))
    }

    @Test
    fun `news wording offers news tools`() {
        assertTrue(selectNames("follow the formula 1 topic").contains("follow_topic"))
    }

    /** Anything about the user personally should be able to reach stored memories. */
    @Test
    fun `personal phrasing offers memory tools`() {
        assertTrue(selectNames("what do you know about me").contains("search_memories"))
        assertTrue(selectNames("remember that I like mangoes").contains("remember"))
    }

    // ── the misses that motivated the rewrite ───────────────────────────────

    /**
     * Both were live bugs under keyword matching, and both words were sitting in the tool's own
     * description. They pass because descriptions are now read, not because a keyword list grew.
     */
    @Test
    fun `naming the source reaches the tool that serves it`() {
        assertTrue(selectNames("can you use wikipedia to tell me more about glucose").contains("wikipedia_lookup"))
        assertTrue(selectNames("you should have access to the web now, tell me about MKBHD").contains("web_search"))
    }

    // ── the cost ceiling ────────────────────────────────────────────────────

    @Test
    fun `no message can select more than the group cap`() {
        for (message in listOf(
            "what's on today, remind me to call mum, open spotify and follow the f1 topic",
            "my schedule my tasks my memories my news my apps my alarms"
        )) {
            val groups = groupsFor(message)
            // The cap applies to ranked groups; the always-offered core sits outside it.
            assertTrue("message=$message groups=$groups", groups.size <= 3 + ToolGroups.ALWAYS_OFFERED.size)
        }
    }

    @Test
    fun `a selection is a whole group, never a lone tool`() {
        // create_event without get_today_events would let Ghost book over a meeting it can't see.
        val selected = ToolRelevance.select("book me a meeting tomorrow at 3", all).map { it.name }.toSet()
        assertTrue(selected.containsAll(CalendarTools.tools.map { it.name }))
    }
}
