package com.haven.app.data.remote.claude

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

interface ClaudeApi {
    @POST("v1/messages")
    @Headers("anthropic-version: 2023-06-01")
    suspend fun sendMessage(@Body request: ClaudeRequest): ClaudeResponse
}

@JsonClass(generateAdapter = true)
data class ClaudeRequest(
    val model: String = "claude-haiku-4-5",
    @Json(name = "max_tokens") val maxTokens: Int = 1024,
    val system: String? = null,
    val messages: List<ClaudeMessage>,
    val tools: List<ClaudeTool>? = null
)

@JsonClass(generateAdapter = true)
data class ClaudeMessage(
    val role: String,
    val content: List<ClaudeContentBlock>
)

@JsonClass(generateAdapter = true)
data class ClaudeContentBlock(
    val type: String,                         // "text" | "tool_use" | "tool_result"
    val text: String? = null,
    val id: String? = null,                    // tool_use id
    val name: String? = null,                  // tool_use name
    val input: Map<String, Any>? = null,        // tool_use input
    @Json(name = "tool_use_id") val toolUseId: String? = null,  // tool_result
    val content: String? = null                 // tool_result content
)

@JsonClass(generateAdapter = true)
data class ClaudeTool(
    val name: String,
    val description: String,
    @Json(name = "input_schema") val inputSchema: Map<String, Any>
)

@JsonClass(generateAdapter = true)
data class ClaudeResponse(
    val id: String,
    val role: String,
    val content: List<ClaudeContentBlock>,
    @Json(name = "stop_reason") val stopReason: String?
)
