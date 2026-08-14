package com.haven.app.llm

interface LLMProvider {
    val name: String
    val isLocal: Boolean
    val supportsToolUse: Boolean

    /**
     * @param onPartial called with the answer so far as it generates, when the provider can stream.
     * Optional by design: providers that can't stream simply never call it and the caller still
     * gets the complete [LLMResponse] at the end, so no call site has to care which is which.
     *
     * This exists for the on-device model. Decode is sequential, so a long Ghost answer takes ~18s
     * no matter what — but the first words arrive in about a second, and showing them turns a dead
     * wait into visible progress. Cloud providers return fast enough that it isn't worth the extra
     * plumbing.
     */
    suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<Tool> = emptyList(),
        onPartial: ((String) -> Unit)? = null
    ): LLMResponse
}

data class ChatMessage(
    val role: String,           // "user", "assistant", "system", "tool"
    val content: String,
    val toolCalls: List<ToolCall>? = null,
    val providerName: String? = null,  // which LLMProvider produced this assistant message
    val isError: Boolean = false,      // true for locally-generated error bubbles (not sent back to the LLM as real history)
    val durationMs: Long? = null,      // wall-clock time to produce this assistant message, including any tool round-trips
    val source: String? = null,        // where the answer came from: "Search", "Wiki", "Model", "Calendar"…
    val citations: List<Citation> = emptyList()  // sources actually consulted, shown under the reply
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
