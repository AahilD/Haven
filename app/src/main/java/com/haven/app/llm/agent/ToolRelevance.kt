package com.haven.app.llm.agent

import com.haven.app.llm.Tool

/**
 * Picks which tool groups are worth sending for a given message.
 *
 * Every tool declaration is serialised into the prompt, so shipping all 21 of them costs ~2,300
 * tokens of prefill on *every* message — measured at ~38s on-device to answer "what is the capital
 * of Canada", a question needing no tools and eight tokens of output. Prefill dominates latency
 * here, so not sending irrelevant tools is the single biggest speed lever available.
 *
 * Deliberately keyword-based rather than a classifier: it has to be effectively free (any model
 * call to decide would cost more than it saves) and predictable enough to debug.
 *
 * The failure modes are asymmetric and that shapes the tuning. Wrongly *including* a group only
 * costs latency; wrongly *excluding* one makes Ghost claim it can't do something it can. So the
 * matching is deliberately generous — broad keyword lists, plus a catch-all for first-person
 * phrasing, which almost always signals the user is asking about their own data.
 */
object ToolRelevance {

    private val calendarWords = setOf(
        "calendar", "event", "events", "schedule", "scheduled", "meeting", "meetings",
        "appointment", "appointments", "busy", "free", "agenda", "booked", "booking",
        "tomorrow", "today", "tonight", "week", "weekend", "month", "monday", "tuesday",
        "wednesday", "thursday", "friday", "saturday", "sunday", "am", "pm"
    )

    private val taskWords = setOf(
        "task", "tasks", "todo", "todos", "to-do", "reminder", "remind", "checklist",
        "done", "complete", "completed", "finish", "finished", "cross off", "tick off",
        "groceries", "shopping list", "list"
    )

    private val newsWords = setOf(
        "news", "headline", "headlines", "article", "articles", "topic", "topics",
        "follow", "unfollow", "subscribe", "feed"
    )

    private val deviceWords = setOf(
        "open", "launch", "start", "call", "phone", "dial", "text", "message", "sms",
        "alarm", "timer", "wake", "play", "pause", "resume", "skip", "previous",
        "music", "song", "spotify", "app", "contact", "contacts"
    )

    private val memoryWords = setOf(
        "remember", "forget", "memory", "memories", "know about me", "preference",
        "preferences", "my name", "call me"
    )

    // Broader than the other groups on purpose. The others describe *actions* the user names
    // ("calendar", "task", "call"), which keywords catch well. Search is different: whether it's
    // needed depends on whether the model already knows the answer, which no keyword can determine.
    // "you should have access to the web now can you tell me about MKBHD" matched nothing here and
    // got no search tool at all — so this list covers web-intent phrasing and "tell me about X"
    // openers, and errs toward offering the single search tool (~90 tokens) rather than missing.
    private val searchWords = setOf(
        "search", "look up", "lookup", "google", "browse", "web", "internet", "online",
        "latest", "current", "recent", "news", "today", "price", "stock", "weather",
        "who won", "released", "who is", "who's", "what's happening", "find out",
        "tell me about", "tell me more", "what is going on", "up to date", "up-to-date",
        // Naming the source is about as explicit as intent gets. "can you use Wikipedia to tell me
        // more about glucose" matched nothing and got zero tools, so Ghost answered "I do not have
        // the capability to browse external websites" while holding an unused wikipedia_lookup.
        "wikipedia", "wiki", "encyclopedia", "look it up", "search for"
    )

    // First-person phrasing is a strong signal the question is about the user's own data, which is
    // exactly what the personal tool groups exist for. Cheap insurance against a missed keyword.
    //
    // "me" is deliberately absent despite being first-person: "tell me", "show me" and "give me"
    // are ordinary phrasing for general questions, and including it dragged the whole personal
    // tool set into "tell me about the latest pixel phones". Possessives and "I" are the signals
    // that actually correlate with the user asking about their own data.
    private val personalMarkers = setOf("my", "mine", "i", "i'm", "im", "i've")

    /**
     * @param available every tool the registry could offer, already filtered for configuration.
     * @return the subset worth sending, or an empty list when nothing looks relevant — the fast
     * path that makes general-knowledge questions answer in seconds instead of tens of seconds.
     */
    fun select(message: String, available: List<Tool>, forcedToolNames: Set<String>? = null): List<Tool> {
        // A /command names the tools outright, so no guessing is needed — and an empty set is a
        // deliberate "no tools", not a missing value. See SlashCommand.
        if (forcedToolNames != null) return available.filter { it.name in forcedToolNames }

        val words = message.lowercase()
        val tokens = words.split(Regex("[^a-z']+")).filter { it.isNotBlank() }.toSet()

        fun matches(vocabulary: Set<String>): Boolean =
            vocabulary.any { entry ->
                if (entry.contains(' ')) words.contains(entry) else entry in tokens
            }

        val isPersonal = personalMarkers.any { it in tokens }

        val groups = mutableSetOf<String>()
        if (matches(calendarWords) || isPersonal) groups += CALENDAR
        if (matches(taskWords) || isPersonal) groups += TASKS
        if (matches(newsWords)) groups += NEWS
        if (matches(deviceWords)) groups += DEVICE
        if (matches(memoryWords) || isPersonal) groups += MEMORY

        // SEARCH is always offered — never keyword-gated. See the note on searchWords.
        groups += SEARCH

        return available.filter { groupOf(it.name) in groups }
    }

    const val CALENDAR = "calendar"
    const val TASKS = "tasks"
    const val NEWS = "news"
    const val DEVICE = "device"
    const val MEMORY = "memory"
    const val SEARCH = "search"

    private fun groupOf(toolName: String): String = when (toolName) {
        "get_today_events", "get_month_events", "create_event", "delete_event" -> CALENDAR
        "list_tasks", "create_task", "complete_task", "delete_task" -> TASKS
        "follow_topic", "unfollow_topic", "list_followed_topics" -> NEWS
        "open_app", "call_number", "send_text", "media_control", "set_alarm", "set_timer" -> DEVICE
        "remember", "list_memories", "search_memories", "forget" -> MEMORY
        "web_search", "wikipedia_lookup" -> SEARCH
        else -> ""
    }
}
