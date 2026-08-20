package com.haven.app.llm.agent

import com.haven.app.llm.ChatMessage
import com.haven.app.llm.Citation
import com.haven.app.llm.LLMProvider
import javax.inject.Inject

class HavenAgent @Inject constructor(
    private val toolRegistry: ToolRegistry
) {
    suspend fun run(
        provider: LLMProvider,
        history: List<ChatMessage>,
        maxSteps: Int = 5,
        onPartial: ((String) -> Unit)? = null,
        /** Set by a leading /command; null means fall back to keyword matching. */
        forcedToolNames: Set<String>? = null
    ): List<ChatMessage> {
        val messages = history.toMutableList()

        // Selected once from the triggering user message, not re-derived per step: the tool set has
        // to stay constant across the whole turn or a mid-loop change would invalidate the model's
        // view of what it can call (and, for Ghost, throw away the cached session in GhostProvider).
        val latestUserMessage = history.lastOrNull { it.role == "user" }?.content.orEmpty()
        val tools = if (provider.supportsToolUse) {
            ToolRelevance.select(latestUserMessage, toolRegistry.allTools, forcedToolNames)
        } else {
            emptyList()
        }

        // Tools actually executed this turn, in order, so the reply can say where its answer came
        // from ("Search" / "Wiki" / "Model") rather than leaving the user guessing whether Ghost
        // looked something up or answered from its own weights.
        val toolsUsed = mutableListOf<String>()
        val citations = mutableListOf<Citation>()

        repeat(maxSteps) {
            val response = provider.chat(messages, tools, onPartial)

            if (response.toolCalls.isNullOrEmpty()) {
                messages += ChatMessage(
                    role = "assistant",
                    content = response.content.orEmpty(),
                    providerName = provider.name,
                    source = AnswerSource.label(toolsUsed),
                    citations = citations.distinctBy { it.url ?: it.title }
                )
                return messages
            }

            messages += ChatMessage(
                role = "assistant",
                content = response.content.orEmpty(),
                toolCalls = response.toolCalls
            )

            response.toolCalls.forEach { call ->
                toolsUsed += call.functionName
                val result = toolRegistry.execute(call)
                citations += Citation.fromToolResult(call.functionName, result.result)
                messages += ChatMessage(
                    role = "tool",
                    content = result.result,
                    toolCalls = listOf(call)
                )
            }
        }
        return messages
    }
}

/**
 * Turns the tools a turn actually used into the short label shown next to the timing.
 *
 * The point is honesty about provenance: "Ghost · Search · 12.3s" tells the user the answer came
 * off the web, while "Ghost · Model · 3.6s" says it came from the model's own knowledge and may be
 * as stale as its training data. Without it there's no way to tell those apart from the text alone.
 */
object AnswerSource {
    const val MODEL = "Model"

    fun label(toolsUsed: List<String>): String {
        if (toolsUsed.isEmpty()) return MODEL
        // Ordered by how much the user cares where the answer came from: an externally-sourced
        // fact matters more than which local domain was touched. Distinct labels are joined so a
        // turn that searched *and* checked the calendar reports both.
        val labels = linkedSetOf<String>()
        toolsUsed.forEach { name ->
            when (name) {
                "web_search" -> labels += "Search"
                "wikipedia_lookup" -> labels += "Wiki"
                "get_today_events", "get_month_events", "create_event", "delete_event" -> labels += "Calendar"
                "list_tasks", "create_task", "complete_task", "delete_task" -> labels += "Tasks"
                "follow_topic", "unfollow_topic", "list_followed_topics" -> labels += "News"
                "remember", "list_memories", "search_memories", "forget" -> labels += "Memory"
                "open_app", "call_number", "send_text", "media_control", "set_alarm", "set_timer" -> labels += "Device"
                else -> labels += "Tools"
            }
        }
        return labels.joinToString(" + ")
    }
}
