package com.haven.app.llm.providers

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.tool
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.GHOST_SYSTEM_PROMPT
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.LLMResponse
import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device Gemma 4 via LiteRT-LM (Google's actively-maintained successor to the older
 * MediaPipe Tasks GenAI API — see Obsidian "Gemma 4 & Jarvis Vision" for the research trail).
 *
 * Manual tool-calling mode: HavenAgent (not this class, and not LiteRT-LM's own automatic
 * dispatch) owns the tool-call loop, exactly like ClaudeProvider/GeminiProvider — this class
 * only translates Haven's shared Tool/ToolCall/ChatMessage shapes into/out of LiteRT-LM's API.
 *
 * Session model: LiteRT-LM's `Conversation` is a stateful object, but Haven's architecture is
 * stateless-per-call (the full message history is rebuilt from the DB and resent every time,
 * same as the Claude/Gemini HTTP APIs). Rather than caching a long-lived Conversation, each
 * `chat()` call creates a fresh one seeded via `ConversationConfig.initialMessages` — confirmed
 * as the correct pattern (no per-message inference triggered by seeding, unlike calling
 * `sendMessage()` for each historical turn).
 */
@Singleton
class GhostProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : LLMProvider {
    override val name = "Ghost"
    override val isLocal = true
    override val supportsToolUse = true

    private var engine: Engine? = null

    override suspend fun chat(messages: List<ChatMessage>, tools: List<Tool>): LLMResponse = withContext(Dispatchers.IO) {
        val engine = ensureEngine()

        val systemPrompt = messages.firstOrNull { it.role == "system" }?.content ?: GHOST_SYSTEM_PROMPT
        val history = messages.filter { it.role != "system" }
        val newestUserIndex = history.indexOfLast { it.role == "user" }
        check(newestUserIndex != -1) { "No user message to send" }

        val priorTurns = history.subList(0, newestUserIndex)
        val newestUserText = history[newestUserIndex].content

        val response = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                initialMessages = priorTurns.toSeedMessages(),
                tools = tools.map { tool(it.toOpenApiTool()) },
                automaticToolCalling = false
            )
        ).use { conversation -> conversation.sendMessage(newestUserText) }

        if (response.toolCalls.isNotEmpty()) {
            LLMResponse(
                content = null,
                toolCalls = response.toolCalls.map { ToolCall(id = it.name, functionName = it.name, arguments = mapToJson(it.arguments).toString()) }
            )
        } else {
            LLMResponse(content = response.extractText(), toolCalls = null)
        }
    }

    private fun Message.extractText(): String? =
        contents.contents.filterIsInstance<Content.Text>()
            .joinToString("") { it.text }
            .ifBlank { null }

    private fun ensureEngine(): Engine {
        engine?.let { return it }
        val modelFile = File(context.filesDir, "ghost/model.litertlm")
        check(modelFile.exists()) { "Ghost model not downloaded yet — expected at ${modelFile.absolutePath}" }
        val eng = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU()))
        eng.initialize()
        engine = eng
        return eng
    }

    /**
     * Only simple user/assistant text turns are replayed (Haven's DB only persists final text,
     * never intermediate tool-call round-trips — see GhostMessageSender). Assistant messages that
     * were pure tool-calls with no final text (blank content) are skipped rather than inserting
     * an empty turn.
     */
    private fun List<ChatMessage>.toSeedMessages(): List<Message> = mapNotNull { msg ->
        when (msg.role) {
            "user" -> Message.user(msg.content)
            "assistant" -> msg.content.takeIf { it.isNotBlank() }?.let { Message.model(it) }
            else -> null
        }
    }

    private fun Tool.toOpenApiTool(): OpenApiTool = object : OpenApiTool {
        override fun getToolDescriptionJsonString(): String =
            JSONObject()
                .put("operationId", name)
                .put("description", description)
                .put("parameters", mapToJson(parameters))
                .toString()

        // Never invoked — automaticToolCalling is false, HavenAgent dispatches tool calls itself.
        override fun execute(paramsJsonString: String): String =
            throw IllegalStateException("Ghost tool auto-dispatch is disabled; HavenAgent should handle tool calls")
    }

    private fun mapToJson(map: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        map.forEach { (key, value) ->
            when (value) {
                null -> obj.put(key, JSONObject.NULL)
                is Map<*, *> -> obj.put(key, mapToJson(value.entries.associate { it.key.toString() to it.value }))
                is List<*> -> obj.put(key, org.json.JSONArray(value))
                else -> obj.put(key, value)
            }
        }
        return obj
    }
}
