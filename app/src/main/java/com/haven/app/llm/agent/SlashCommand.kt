package com.haven.app.llm.agent

/**
 * An optional `/command` at the start of a message that names the tools Ghost may use for it.
 *
 * Two things motivated this, and the second is the bigger one.
 *
 * **It makes tool choice certain.** [ToolRelevance] guesses from keywords, and guessing has been
 * wrong in both directions — "do some research on the a6700" matched nothing, so search was never
 * offered and the answer came back as "web search failed".
 *
 * **It cuts prefill.** Every tool declaration is serialised into the prompt, and the selected set is
 * part of GhostProvider's cached prefix — so changing tools between turns throws away the KV cache
 * and re-prefills the system prompt, every tool schema and the whole conversation. Naming one group
 * sends the fewest possible schemas, and `/model` sends none at all, which is the cheapest question
 * Ghost can be asked.
 *
 * Unrecognised commands are deliberately left alone: a message starting with a slash that isn't a
 * command is just a message, not an error.
 */
object SlashCommand {

    /** Tool names each command unlocks. An empty set means "answer from your own knowledge only". */
    private val COMMANDS: Map<String, Set<String>> = mapOf(
        "search" to setOf("web_search"),
        "web" to setOf("web_search"),
        "wiki" to setOf("wikipedia_lookup"),
        "look" to setOf("web_search", "wikipedia_lookup"),

        "task" to setOf("list_tasks", "create_task", "complete_task", "delete_task"),
        "tasks" to setOf("list_tasks", "create_task", "complete_task", "delete_task"),
        "calendar" to setOf("get_today_events", "get_month_events", "create_event", "delete_event"),
        "cal" to setOf("get_today_events", "get_month_events", "create_event", "delete_event"),
        "news" to setOf("follow_topic", "unfollow_topic", "list_followed_topics"),
        "device" to setOf("open_app", "call_number", "send_text", "media_control", "set_alarm", "set_timer"),
        "remember" to setOf("remember", "list_memories", "search_memories", "forget"),
        "memory" to setOf("remember", "list_memories", "search_memories", "forget"),

        // No tools at all — the fastest possible turn, since nothing but the system prompt is
        // prefilled. For questions that plainly need no lookup.
        "model" to emptySet(),
        "ask" to emptySet()
    )

    /** The commands a user can type, for help text and autocomplete. Sorted for stable display. */
    val available: List<String> = COMMANDS.keys.sorted()

    /**
     * @param toolNames the tools this turn may use, or null when no command was given (fall back to
     * [ToolRelevance]'s keyword matching). An **empty** set is meaningful and different from null:
     * it means the user explicitly asked for no tools.
     * @param message the message with the command removed — what the model should actually read.
     */
    data class Parsed(val toolNames: Set<String>?, val message: String)

    private val LEADING_COMMAND = Regex("""^\s*/([a-zA-Z]+)\b[ \t]*""")

    fun parse(raw: String): Parsed {
        val match = LEADING_COMMAND.find(raw) ?: return Parsed(null, raw)
        val tools = COMMANDS[match.groupValues[1].lowercase()] ?: return Parsed(null, raw)
        val remainder = raw.removeRange(match.range).trim()
        // "/wiki" with nothing after it isn't a question. Keep the raw text so the model sees
        // something rather than an empty turn, but still honour the tool choice.
        return Parsed(tools, remainder.ifBlank { raw.trim() })
    }
}
