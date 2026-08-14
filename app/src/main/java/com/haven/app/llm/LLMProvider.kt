package com.haven.app.llm

interface LLMProvider {
    val name: String
    val isLocal: Boolean
    val supportsToolUse: Boolean

    suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<Tool> = emptyList()
    ): LLMResponse
}

data class ChatMessage(
    val role: String,           // "user", "assistant", "system", "tool"
    val content: String,
    val toolCalls: List<ToolCall>? = null,
    val providerName: String? = null,  // which LLMProvider produced this assistant message
    val isError: Boolean = false,      // true for locally-generated error bubbles (not sent back to the LLM as real history)
    val durationMs: Long? = null,      // wall-clock time to produce this assistant message, including any tool round-trips
    val source: String? = null         // where the answer came from: "Search", "Wiki", "Model", "Calendar"…
)

data class ToolCall(
    val id: String,
    val functionName: String,
    val arguments: String,       // JSON string
    val providerMeta: String? = null   // opaque provider-specific data to replay verbatim (e.g. Gemini's thoughtSignature)
)

data class LLMResponse(
    val content: String?,
    val toolCalls: List<ToolCall>? = null
)

data class Tool(
    val name: String,
    val description: String,
    val parameters: Map<String, Any>
)

data class ToolResult(
    val toolCallId: String,
    val result: String          // JSON string
)
