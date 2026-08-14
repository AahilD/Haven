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
import com.haven.app.llm.ghostSystemPrompt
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

        val systemPrompt = messages.firstOrNull { it.role == "system" }?.content ?: ghostSystemPrompt()
        val history = messages.filter { it.role != "system" }
        check(history.isNotEmpty()) { "No messages to send" }

        // The message actually being "sent" this call is whatever is LAST in history — a fresh
        // user question on a normal turn, or a tool result when HavenAgent is continuing after a
        // tool call. Everything before it is seeded as context. (Bug found on-device: assuming
        // "last user message" is always the one to send breaks tool continuations, since the last
        // *user* message is stale by then — the real new content is the tool result after it,
        // which was silently getting sliced off and the same stale question resent forever.)
        val priorTurns = history.dropLast(1)
        val lastTurn = history.last()
        val lastNativeMessage = lastTurn.toSeedMessage()
            ?: error("Ghost: last message (role=${lastTurn.role}) has nothing to send")

        val response = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                initialMessages = priorTurns.mapNotNull { it.toSeedMessage() },
                tools = tools.map { tool(it.toOpenApiTool()) },
                automaticToolCalling = false
            )
        ).use { conversation -> conversation.sendMessage(lastNativeMessage) }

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

        // GPU was tried and reverted: it initializes fine but real-device testing showed it stuck
        // for 4+ minutes on a single decode step (device visibly heating up the whole time —
        // genuinely computing, not hung) — looks like a one-time GPU shader-compilation/weight-
        // conversion cost with no progress signal, not something to surface to a chat UI as-is.
        // CPU is slower per-token but predictable and already proven to complete in well under a
        // minute. Worth revisiting GPU later with a proper "warming up" state and a background
        // warm-up pass, not as a silent first-message surprise.
        val eng = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU())).also { it.initialize() }
        engine = eng
        return eng
    }

    /** Converts one Haven ChatMessage (user/assistant-with-toolCalls/tool-result) into LiteRT-LM's native Message shape. */
    private fun ChatMessage.toSeedMessage(): Message? = when (role) {
        "user" -> Message.user(content)
        "assistant" -> {
            val nativeToolCalls = toolCalls?.map { com.google.ai.edge.litertlm.ToolCall(it.functionName, parseArgs(it.arguments)) }.orEmpty()
            if (content.isBlank() && nativeToolCalls.isEmpty()) null
            else Message.model(Contents.of(content), nativeToolCalls)
        }
        "tool" -> {
            val toolName = toolCalls?.firstOrNull()?.functionName ?: return null
            Message.tool(Contents.of(listOf(Content.ToolResponse(toolName, content))))
        }
        else -> null
    }

    private fun parseArgs(json: String): Map<String, Any?> {
        val obj = JSONObject(json)
        return obj.keys().asSequence().associateWith { key ->
            obj.get(key).takeIf { it != JSONObject.NULL }
        }
    }

    private fun Tool.toOpenApiTool(): OpenApiTool = object : OpenApiTool {
        override fun getToolDescriptionJsonString(): String =
            JSONObject()
                .put("name", name)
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
