package com.haven.app.llm.agent

import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import javax.inject.Inject

class HavenAgent @Inject constructor(
    private val toolRegistry: ToolRegistry
) {
    suspend fun run(provider: LLMProvider, history: List<ChatMessage>, maxSteps: Int = 5): List<ChatMessage> {
        val messages = history.toMutableList()

        // Selected once from the triggering user message, not re-derived per step: the tool set has
        // to stay constant across the whole turn or a mid-loop change would invalidate the model's
        // view of what it can call (and, for Ghost, throw away the cached session in GhostProvider).
        val latestUserMessage = history.lastOrNull { it.role == "user" }?.content.orEmpty()
        val tools = if (provider.supportsToolUse) {
            ToolRelevance.select(latestUserMessage, toolRegistry.allTools)
        } else {
            emptyList()
        }

        repeat(maxSteps) {
            val response = provider.chat(messages, tools)

            if (response.toolCalls.isNullOrEmpty()) {
                messages += ChatMessage(role = "assistant", content = response.content.orEmpty(), providerName = provider.name)
                return messages
            }

            messages += ChatMessage(
                role = "assistant",
                content = response.content.orEmpty(),
                toolCalls = response.toolCalls
            )

            response.toolCalls.forEach { call ->
                val result = toolRegistry.execute(call)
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
