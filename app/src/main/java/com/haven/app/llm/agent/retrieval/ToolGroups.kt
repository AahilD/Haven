package com.haven.app.llm.agent.retrieval

import com.haven.app.llm.Tool

/**
 * Which tools belong together, and the extra vocabulary that points at each group.
 *
 * Tools are selected a **group at a time** rather than individually. Ranking single tools would
 * happily offer `create_event` without `get_today_events`, leaving the model able to book over a
 * meeting it had no way to see — a group is the smallest set that's actually useful on its own.
 * Groups are also the unit v3 grows in (Gmail, Drive, Photos, Contacts), so this is the file that
 * gets edited when a domain is added.
 *
 * [aliases] exist because a tool's description is written for the *model*, not for matching. It
 * says what the tool does in the words a schema uses; the user says "agenda", "am I free", "cross
 * it off". Each list below is vocabulary that has actually been observed to mean a group, carried
 * over from the keyword-matching era — those lists were wrong as a *gate* (a miss meant the tool
 * was never offered at all) but they're good evidence as *ranking signal*, where a miss only costs
 * a bit of score.
 *
 * Multi-word entries are matched as phrases, not as bags of words — see [LexicalToolRetriever].
 */
object ToolGroups {

    const val CALENDAR = "calendar"
    const val TASKS = "tasks"
    const val NEWS = "news"
    const val DEVICE = "device"
    const val MEMORY = "memory"
    const val SEARCH = "search"

    /**
     * Groups about the user's own life rather than about the world. First-person phrasing is weak
     * evidence for all of them at once, which is why it's a score nudge and not a selector — see
     * `PERSONAL_BOOST` in [ToolRelevance].
     */
    val PERSONAL = setOf(CALENDAR, TASKS, MEMORY)

    /**
     * Offered on every turn regardless of score.
     *
     * Whether a lookup is needed depends on what the model already knows, which no amount of
     * ranking the *question* can determine — "do some research on the a6700" scores against nothing
     * because the give-away word is the product name. Withholding these produced Ghost insisting it
     * couldn't browse the web while holding an unused `wikipedia_lookup`, so they stay unconditional
     * at a combined ~180 tokens.
     */
    val ALWAYS_OFFERED = setOf(SEARCH)

    private val membership: Map<String, String> = buildMap {
        fun group(name: String, vararg tools: String) = tools.forEach { put(it, name) }
        group(CALENDAR, "get_today_events", "get_month_events", "create_event", "delete_event")
        group(TASKS, "list_tasks", "create_task", "complete_task", "delete_task")
        group(NEWS, "follow_topic", "unfollow_topic", "list_followed_topics")
        group(DEVICE, "open_app", "call_number", "send_text", "media_control", "set_alarm", "set_timer")
        group(MEMORY, "remember", "list_memories", "search_memories", "forget")
        group(SEARCH, "web_search", "wikipedia_lookup")
    }

    private val aliases: Map<String, List<String>> = mapOf(
        CALENDAR to listOf(
            "schedule", "scheduled", "meeting", "appointment", "agenda", "busy", "booked",
            "booking", "tomorrow", "today", "tonight", "week", "weekend", "monday", "tuesday",
            "wednesday", "thursday", "friday", "saturday", "sunday",
            "am i free", "what's on", "whats on", "double booked", "block off"
        ),
        TASKS to listOf(
            "todo", "to-do", "reminder", "remind", "checklist", "groceries", "errand",
            "shopping list", "cross off", "tick off", "mark done", "still need to"
        ),
        NEWS to listOf(
            "headline", "article", "topic", "feed", "subscribe", "unsubscribe",
            "follow", "unfollow", "stop following", "what am i following"
        ),
        DEVICE to listOf(
            // "phone" is deliberately absent: it's already in call_number's description, and as an
            // alias it doubled the term's weight enough to rank the device group against "tell me
            // about the latest pixel phones". The unambiguous device verbs carry this group.
            "launch", "call", "dial", "text", "sms", "alarm", "timer", "wake me",
            "play", "pause", "resume", "skip", "song", "spotify", "contact",
            "open the", "turn on", "shoot a text", "ring"
        ),
        MEMORY to listOf(
            "remember", "forget", "memories", "preference", "my name", "call me",
            "know about me", "about myself", "keep in mind", "don't forget", "note that i"
        ),
        SEARCH to listOf(
            "look up", "lookup", "google", "browse", "web", "internet", "online", "research",
            "latest", "current", "recent", "price", "who won", "released", "encyclopedia",
            "tell me about", "find out", "what's happening", "up to date", "search for"
        )
    )

    /** The group a tool belongs to, or "" for one no group claims (which is then never offered). */
    fun groupOf(toolName: String): String = membership[toolName] ?: ""

    fun aliasesFor(group: String): List<String> = aliases[group].orEmpty()

    fun groupsOf(tools: List<Tool>): Map<String, List<Tool>> =
        tools.groupBy { groupOf(it.name) }.filterKeys { it.isNotEmpty() }
}
