package com.haven.app.llm.providers

import com.haven.app.data.remote.claude.ClaudeApi
import com.haven.app.data.remote.claude.ClaudeContentBlock
import com.haven.app.data.remote.claude.ClaudeMessage
import com.haven.app.data.remote.claude.ClaudeRequest
import com.haven.app.data.remote.claude.ClaudeTool
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.LLMResponse
import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import javax.inject.Inject

class ClaudeProvider @Inject constructor(
    private val api: ClaudeApi,
    moshi: Moshi
) : LLMProvider {
    override val name = "Claude"
    override val isLocal = false
    override val supportsToolUse = true

    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    override suspend fun chat(messages: List<ChatMessage>, tools: List<Tool>,
        onPartial: ((String) -> Unit)?
    ): LLMResponse {
        val system = messages.firstOrNull { it.role == "system" }?.content
        val apiMessages = messages.filter { it.role != "system" }.map { it.toClaudeMessage() }
        val apiTools = tools.map { ClaudeTool(it.name, it.description, it.parameters) }

        val response = api.sendMessage(
            ClaudeRequest(
                system = system,
                messages = apiMessages,
                tools = apiTools.ifEmpty { null }
            )
        )

        val text = response.content.filter { it.type == "text" }
            .joinToString("\n") { it.text.orEmpty() }
            .ifBlank { null }

        val toolCalls = response.content.filter { it.type == "tool_use" }
            .map { ToolCall(it.id.orEmpty(), it.name.orEmpty(), mapAdapter.toJson(it.input.orEmpty())) }
            .ifEmpty { null }

        return LLMResponse(content = text, toolCalls = toolCalls)
    }

    private fun ChatMessage.toClaudeMessage(): ClaudeMessage = when (role) {
        "tool" -> ClaudeMessage(
            role = "user",
            content = listOf(
                ClaudeContentBlock(
                    type = "tool_result",
                    toolUseId = toolCalls?.firstOrNull()?.id,
                    content = content
                )
            )
        )
        "assistant" -> ClaudeMessage(
            role = "assistant",
            content = buildList {
                if (content.isNotBlank()) add(ClaudeContentBlock(type = "text", text = content))
                toolCalls?.forEach { add(ClaudeContentBlock(type = "tool_use", id = it.id, name = it.functionName, input = parseJson(it.arguments))) }
            }
        )
        else -> ClaudeMessage(role = "user", content = listOf(ClaudeContentBlock(type = "text", text = content)))
    }

    private fun parseJson(json: String): Map<String, Any> = mapAdapter.fromJson(json).orEmpty()
}
