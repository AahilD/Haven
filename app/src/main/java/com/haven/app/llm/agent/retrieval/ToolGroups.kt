package com.haven.app.llm.agent.retrieval

import com.haven.app.llm.Tool

/**
 * Which tools belong together, and the extra vocabulary that points at each group.
 *
 * Tools are selected a **group at a time**: ranking single tools would offer `create_event` without
 * `get_today_events`, letting the model book over a meeting it couldn't see. Groups are also the
 * unit new domains are added in, so this is the file a new tool set edits.
 *
 * [aliases] exist because descriptions are written for the *model*, in schema words, while users
 * say "agenda", "am I free", "cross it off". Multi-word entries match as phrases — see
 * [LexicalToolRetriever].
 */
object ToolGroups {

    const val CALENDAR = "calendar"
    const val TASKS = "tasks"
    const val NEWS = "news"
    const val DEVICE = "device"
    const val MEMORY = "memory"
    const val SEARCH = "search"

    /** Groups about the user's own life. First-person phrasing nudges these; see [ToolRelevance]. */
    val PERSONAL = setOf(CALENDAR, TASKS, MEMORY)

    /**
     * Offered every turn regardless of score. Whether a lookup is needed depends on what the model
     * already knows, which ranking the *question* can't determine — "do some research on the a6700"
     * scores against nothing because the give-away word is a product name. ~180 tokens combined.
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
            // "phone" is absent on purpose: already in call_number's description, and as an alias
            // it weighted "tell me about the latest pixel phones" into this group.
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
