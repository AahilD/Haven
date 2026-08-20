package com.haven.app.llm.providers

import android.content.Context
import android.os.SystemClock
import android.util.Log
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
import com.haven.app.llm.ReplyCleanup
import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device Gemma 4 E2B via LiteRT-LM.
 *
 * Manual tool-calling: HavenAgent owns the loop, as it does for the cloud providers. This class
 * only translates between Haven's Tool/ToolCall/ChatMessage shapes and LiteRT-LM's API.
 *
 * A [CachedSession] is held between calls so the KV cache survives; see [chat].
 */
private const val TAG = "GhostProvider"

@Singleton
class GhostProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : LLMProvider {
    override val name = "Ghost"
    override val isLocal = true
    override val supportsToolUse = true

    private var engine: Engine? = null

    /**
     * Serialises engine creation *and* inference. One [Engine] holds the whole ~2.6GB model, so
     * two concurrent callers would each build one and OOM. In-app chat and the notification
     * quick-reply run on independent scopes, so concurrent turns are reachable.
     */
    private val inferenceLock = Mutex()

    private var session: CachedSession? = null

    /**
     * A live [Conversation] kept between calls so its KV cache can be reused. A hit prefills in
     * ~1.3s; a miss costs ~29s.
     *
     * Correctness outranks the speedup: a session reused when it shouldn't be would silently answer
     * from the wrong context. So [canContinue] verifies the entire prefix rather than a counter.
     */
    private class CachedSession(
        val conversation: Conversation,
        val systemPrompt: String,
        /** The exact tools this session was built with — see the union in [chat]. */
        val tools: List<Tool>,
        var sentHistory: List<ChatMessage>
    ) {
        val toolsSignature: String = tools.joinToString(",") { it.name }

        fun canContinue(
            currentSystemPrompt: String,
            currentToolsSignature: String,
            priorTurns: List<ChatMessage>
        ): Boolean {
            if (currentSystemPrompt != systemPrompt) return false
            if (currentToolsSignature != toolsSignature) return false
            // Assistant turns are compared too — the model's own output is part of the cached state.
            if (priorTurns.size != sentHistory.size) return false
            return priorTurns.zip(sentHistory).all { (incoming, sent) ->
                incoming.role == sent.role && incoming.content == sent.content
            }
        }

        fun close() = runCatching { conversation.close() }
    }

    override suspend fun chat(
        messages: List<ChatMessage>,
        tools: List<Tool>,
        onPartial: ((String) -> Unit)?
    ): LLMResponse = withContext(Dispatchers.IO) {
        inferenceLock.withLock {
            val engine = ensureEngine()

            val systemPrompt = messages.firstOrNull { it.role == "system" }?.content ?: ghostSystemPrompt()
            val history = messages.filter { it.role != "system" }
            check(history.isNotEmpty()) { "No messages to send" }

            // Send whatever is LAST in history — a user question normally, or a tool result when
            // HavenAgent is continuing. Assuming "last user message" breaks tool continuations: the
            // last user message is stale by then, so the same question got resent forever.
            val priorTurns = history.dropLast(1)
            val lastTurn = history.last()
            val lastNativeMessage = lastTurn.toSeedMessage()
                ?: error("Ghost: last message (role=${lastTurn.role}) has nothing to send")

            // The tool set is part of the cached prefix, so changing it re-prefills everything.
            // The set therefore only ever grows within a session: if this turn's tools fit inside
            // what the session holds, send the session's set verbatim; otherwise rebuild once with
            // the union. Widening is safe where narrowing isn't — withdrawing a tool the model used
            // earlier changes what it can do mid-conversation.
            val requested = tools
            val cached = session
            val effectiveTools = if (cached != null && cached.tools.map { it.name }.containsAll(requested.map { it.name })) {
                cached.tools
            } else if (cached != null) {
                (cached.tools + requested).distinctBy { it.name }
            } else {
                requested
            }

            val toolsSignature = effectiveTools.joinToString(",") { it.name }
            val reusable = session
                // Liveness before prefix equality: a Conversation whose native handle is gone still
                // compares equal on the Kotlin side, and using one segfaults.
                ?.takeIf { it.conversation.isAlive }
                ?.takeIf { it.canContinue(systemPrompt, toolsSignature, priorTurns) }

            val response = try {
                if (reusable != null) {
                    // Cache hit: only the new message is prefilled.
                    Log.i(TAG, "session REUSED (prefix ${priorTurns.size} msgs, ${effectiveTools.size} tools)")
                    reusable.conversation.send(lastNativeMessage, onPartial)
                } else {
                    Log.i(TAG, "session REBUILT (prefix ${priorTurns.size} msgs, ${effectiveTools.size} tools) — " +
                        "reason=${if (session == null) "no session" else "prefix/tools/prompt changed"}")
                    session?.close()
                    val conversation = engine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(systemPrompt),
                            initialMessages = priorTurns.mapNotNull { it.toSeedMessage() },
                            tools = effectiveTools.map { tool(it.toOpenApiTool()) },
                            automaticToolCalling = false
                        )
                    )
                    session = CachedSession(conversation, systemPrompt, effectiveTools, history)
                    conversation.send(lastNativeMessage, onPartial)
                }
            } catch (cancellation: CancellationException) {
                // A stopped turn leaves the KV cache holding half a reply that no longer matches
                // sentHistory. Safe to close here because send() already waited for the native
                // runtime to stop.
                session?.close()
                session = null
                throw cancellation
            }

            val llmResponse = if (response.toolCalls.isNotEmpty()) {
                LLMResponse(
                    content = null,
                    // Index-suffixed so two calls to the same tool stay distinguishable; tool-result
                    // matching keys off this id.
                    toolCalls = response.toolCalls.mapIndexed { i, call ->
                        ToolCall(id = "${call.name}_$i", functionName = call.name, arguments = mapToJson(call.arguments).toString())
                    }
                )
            } else {
                LLMResponse(content = response.text, toolCalls = null)
            }

            // The reply is now part of the session's state, so record it as sent — otherwise the
            // next turn's priorTurns never line up and every continuation misses the cache.
            // Mirrored exactly as HavenAgent will append it, since that's what canContinue compares.
            session?.sentHistory = history + ChatMessage(
                role = "assistant",
                content = llmResponse.content.orEmpty(),
                toolCalls = llmResponse.toolCalls
            )

            llmResponse
        }
    }

    /**
     * Loads the engine ahead of the first question. Init reads ~2.6GB off disk, which would
     * otherwise all be charged to whatever the user asks first. Idempotent; silent with no model.
     */
    suspend fun warmUp() = withContext(Dispatchers.IO) {
        // Dispatchers.IO explicitly: warmUp is called from a ViewModel's main scope, and without
        // this the 2.6GB load blocks the UI thread (141 dropped frames opening the chat).
        inferenceLock.withLock {
            if (engine != null) return@withLock
            val startedAt = SystemClock.elapsedRealtime()
            runCatching { ensureEngine() }
                .onSuccess { Log.i(TAG, "warm-up: engine ready in ${SystemClock.elapsedRealtime() - startedAt}ms") }
                .onFailure { Log.w(TAG, "warm-up skipped: ${it.message}") }
        }
    }

    /**
     * Drops the cached engine and frees the ~2.6GB. Must be called when the model file is deleted,
     * or inference keeps running off an engine backed by a file that no longer exists.
     */
    suspend fun releaseEngine() = inferenceLock.withLock {
        // Session first: it holds a Conversation belonging to the engine being torn down.
        session?.close()
        session = null
        engine?.close()
        engine = null
    }

    private data class TurnResult(
        val text: String?,
        val toolCalls: List<com.google.ai.edge.litertlm.ToolCall>
    )

    /**
     * Streams when the caller wants partial output, otherwise takes the blocking path.
     *
     * `sendMessageAsync` emits **deltas, not the running answer**. Fragments are accumulated here;
     * the buffer, not the last emission, is the answer.
     */
    private suspend fun Conversation.send(message: Message, onPartial: ((String) -> Unit)?): TurnResult {
        if (onPartial == null) {
            val complete = sendMessage(message)
            return TurnResult(complete.extractText(), complete.toolCalls)
        }

        val buffer = StringBuilder()
        var toolCalls: List<com.google.ai.edge.litertlm.ToolCall> = emptyList()

        // Split prefill from decode: total time alone can't tell "the prompt was huge" from "the
        // answer was long", and those have opposite fixes.
        val startedAt = SystemClock.elapsedRealtime()
        var firstTokenAt = 0L

        // Captured before entering NonCancellable, where it would resolve to the uncancellable job.
        val callerJob = currentCoroutineContext()[Job]

        // Collected uncancellably, on purpose. Abandoning the Flow does not stop the native decode,
        // which runs on its own thread; unwinding here released the mutex while that thread was
        // still writing into the Conversation, and the next close() then freed state underneath it
        // — a SIGSEGV in liblitertlm_jni.so. Instead: cancelProcess(), then wait for the Flow to
        // complete, so no native work outlives the lock.
        withContext(NonCancellable) {
            val cancelHandle = callerJob?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { cancelProcess() }
            }
            try {
                sendMessageAsync(message).collect { chunk ->
                    val fragment = chunk.rawText()
                    if (fragment.isNotEmpty()) {
                        if (firstTokenAt == 0L) firstTokenAt = SystemClock.elapsedRealtime()
                        buffer.append(fragment)
                        // Strip on accumulated text so a leading "Ghost:" never flashes on screen.
                        onPartial(buffer.toString().stripSelfPrefix())
                    }
                    // Tool calls arrive whole rather than in fragments; keep the latest non-empty set.
                    if (chunk.toolCalls.isNotEmpty()) toolCalls = chunk.toolCalls
                }
            } finally {
                cancelHandle?.dispose()
            }
        }

        val finishedAt = SystemClock.elapsedRealtime()
        val prefillMs = if (firstTokenAt == 0L) finishedAt - startedAt else firstTokenAt - startedAt
        val decodeMs = if (firstTokenAt == 0L) 0L else finishedAt - firstTokenAt
        Log.i(TAG, "turn: prefill=${prefillMs}ms decode=${decodeMs}ms chars=${buffer.length}")

        // NonCancellable swallowed the cancellation; the caller still needs a stopped turn to read
        // as stopped rather than as a short answer.
        callerJob?.ensureActive()

        return TurnResult(buffer.toString().stripSelfPrefix().ifBlank { null }, toolCalls)
    }

    /**
     * Raw text of one streamed emission, with no blank-filtering.
     *
     * Deliberately not `ifBlank { null }` like [extractText]: a delta containing only a newline is
     * whitespace-only, and dropping those collapsed markdown tables and paragraph breaks. While
     * streaming, whitespace is content.
     */
    private fun Message.rawText(): String =
        contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    private fun Message.extractText(): String? =
        contents.contents.filterIsInstance<Content.Text>()
            .joinToString("") { it.text }
            .stripSelfPrefix()
            .ifBlank { null }

    /**
     * Drops a leading "Ghost:" / "Ghost -" the model sometimes writes for itself, mostly in fresh
     * conversations. Stripped here rather than at render time so it stays out of the DB, which the
     * model later reads back as history.
     */
    private fun String.stripSelfPrefix(): String = ReplyCleanup.stripSelfIntroduction(this)

    private fun ensureEngine(): Engine {
        engine?.let { return it }
        val modelFile = File(context.filesDir, "ghost/model.litertlm")
        check(modelFile.exists()) { "Ghost model not downloaded yet — expected at ${modelFile.absolutePath}" }

        // CPU deliberately. GPU initialises fine but stuck for 4+ minutes on a single decode step
        // on-device — likely one-time shader compilation, with no progress signal to show for it.
        // Revisit only behind a real "warming up" state.
        Log.i(TAG, "ENGINE INIT — loading model from disk (expensive; should be rare)")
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
