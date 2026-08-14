package com.haven.app.llm.providers

import com.haven.app.data.remote.gemini.GeminiApi
import com.haven.app.data.remote.gemini.GeminiContent
import com.haven.app.data.remote.gemini.GeminiFunctionCall
import com.haven.app.data.remote.gemini.GeminiFunctionDeclaration
import com.haven.app.data.remote.gemini.GeminiFunctionResponse
import com.haven.app.data.remote.gemini.GeminiPart
import com.haven.app.data.remote.gemini.GeminiRequest
import com.haven.app.data.remote.gemini.GeminiToolWrapper
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.LLMResponse
import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import javax.inject.Inject

class GeminiProvider @Inject constructor(
    private val api: GeminiApi,
    moshi: Moshi
) : LLMProvider {
    override val name = "Gemini"
    override val isLocal = false
    override val supportsToolUse = true

    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    override suspend fun chat(messages: List<ChatMessage>, tools: List<Tool>,
        onPartial: ((String) -> Unit)?
    ): LLMResponse {
        val system = messages.firstOrNull { it.role == "system" }?.content
        val contents = messages.filter { it.role != "system" }.map { it.toGeminiContent() }
        val geminiTools = if (tools.isEmpty()) null else listOf(
            GeminiToolWrapper(tools.map { GeminiFunctionDeclaration(it.name, it.description, it.parameters) })
        )

        val response = api.generateContent(
            model = "gemini-3.5-flash",
            request = GeminiRequest(
                contents = contents,
                tools = geminiTools,
                systemInstruction = system?.let { GeminiContent("system", listOf(GeminiPart(text = it))) }
            )
        )

        val parts = response.candidates?.firstOrNull()?.content?.parts.orEmpty()

        val text = parts.mapNotNull { it.text }.joinToString("\n").ifBlank { null }

        val toolCalls = parts.filter { it.functionCall != null }
            .mapIndexed { i, part ->
                val fc = part.functionCall!!
                ToolCall(id = "$i", functionName = fc.name, arguments = mapAdapter.toJson(fc.args.orEmpty()), providerMeta = part.thoughtSignature)
            }
            .ifEmpty { null }

        return LLMResponse(content = text, toolCalls = toolCalls)
    }

    private fun ChatMessage.toGeminiContent(): GeminiContent = when (role) {
        "tool" -> GeminiContent(
            role = "user",
            parts = listOf(
                GeminiPart(
                    functionResponse = GeminiFunctionResponse(
                        name = toolCalls?.firstOrNull()?.functionName.orEmpty(),
                        response = parseJson(content)
                    )
                )
            )
        )
        "assistant" -> GeminiContent(
            role = "model",
            parts = buildList {
                if (content.isNotBlank()) add(GeminiPart(text = content))
                toolCalls?.forEach {
                    add(GeminiPart(functionCall = GeminiFunctionCall(it.functionName, parseJson(it.arguments)), thoughtSignature = it.providerMeta))
                }
            }
        )
        else -> GeminiContent(role = "user", parts = listOf(GeminiPart(text = content)))
    }

    private fun parseJson(json: String): Map<String, Any> = mapAdapter.fromJson(json).orEmpty()
}
