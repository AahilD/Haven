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
     * Serializes engine creation *and* inference. A single [Engine] holds the whole ~2.6GB model,
     * so an unguarded check-then-act in [ensureEngine] lets two concurrent callers each build one
     * and OOM the process. Concurrent turns are genuinely reachable: the in-app chat
     * (`ChatViewModel`) and the notification quick-reply (`GhostReplyReceiver`) run on completely
     * independent coroutine scopes. Decoding two turns at once on one native engine would also
     * thrash a CPU-bound backend, so the whole call is held rather than just the lazy init.
     */
    private val inferenceLock = Mutex()

    private var session: CachedSession? = null

    /**
     * A live [Conversation] kept between calls so its KV cache can be reused.
     *
     * Rebuilding the conversation every call meant re-prefilling the identical prefix — system
     * prompt plus every tool declaration, ~2,300 tokens — from scratch each time, and a
     * tool-calling turn paid that two or three times over as HavenAgent looped. Holding the session
     * lets the engine prefill only what's actually new.
     *
     * Correctness matters more than the speedup here: a session reused when it shouldn't be would
     * silently answer from the wrong context, which is far worse than being slow. So [canContinue]
     * verifies the entire prefix rather than trusting a counter — the system prompt, the tool set,
     * and every prior message must match what this session was actually fed.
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
            // Everything before the new message must be exactly what this session already consumed,
            // in the same order — otherwise the engine's cached state doesn't describe this history.
            // Note assistant turns are compared too: the model's own output is part of that state.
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

            // The tool set is part of the cached prefix, so *changing* it re-prefills the system
            // prompt, every schema and the whole conversation. Keyword selection varies per message,
            // which meant a calendar question followed by a general one paid a full rebuild — the
            // gating that was added to cut prefill was quietly causing it.
            //
            // So the set only ever grows within a session: if this turn's tools already fit inside
            // what the session holds, send the session's set verbatim and keep the cache. Otherwise
            // rebuild once with the union, after which that wider set keeps matching. Widening is
            // safe in a way narrowing wouldn't be — offering a tool the model doesn't need costs
            // nothing but tokens, while withdrawing one it used earlier changes what it can do
            // mid-conversation.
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
                // Native liveness is checked before prefix equality: a Conversation whose native
                // handle is gone still compares equal on the Kotlin side, and using one is a
                // straight segfault rather than a cache miss.
                ?.takeIf { it.conversation.isAlive }
                ?.takeIf { it.canContinue(systemPrompt, toolsSignature, priorTurns) }

            val response = try {
                if (reusable != null) {
                    // Cache hit: the engine still holds the KV cache for this prefix, so only the
                    // new message is prefilled, not the whole prompt + tools + history.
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
                // A stopped turn leaves the KV cache holding half an assistant reply that no longer
                // matches sentHistory. Reusing it would continue from that stump; keeping it around
                // to close later is what crashed the app. Closing here is safe because [send] has
                // already waited for the native runtime to come to a stop.
                session?.close()
                session = null
                throw cancellation
            }

            val llmResponse = if (response.toolCalls.isNotEmpty()) {
                LLMResponse(
                    content = null,
                    // Index-suffixed so two calls to the same tool in one turn stay distinguishable —
                    // tool-result matching keys off this id.
                    toolCalls = response.toolCalls.mapIndexed { i, call ->
                        ToolCall(id = "${call.name}_$i", functionName = call.name, arguments = mapToJson(call.arguments).toString())
                    }
                )
            } else {
                LLMResponse(content = response.text, toolCalls = null)
            }

            // The reply the model just produced is now part of the session's own state, so record it
            // as sent. Without this, the next turn's priorTurns (which include that assistant turn,
            // appended by HavenAgent) would never line up and every continuation would miss the
            // cache. Content is mirrored exactly as HavenAgent will append it, since that's what
            // canContinue compares.
            session?.sentHistory = history + ChatMessage(
                role = "assistant",
                content = llmResponse.content.orEmpty(),
                toolCalls = llmResponse.toolCalls
            )

            llmResponse
        }
    }

    /**
     * Loads the engine ahead of the first question, if it isn't loaded already.
     *
     * Engine init reads ~2.6GB off disk and is the largest single component of a cold first answer —
     * it is charged entirely to whatever the user happens to ask first. Called when the chat opens,
     * it overlaps with the seconds they spend typing, so by the time they hit send it is usually
     * already done. Idempotent, and silent if there is no model downloaded yet.
     */
    suspend fun warmUp() = withContext(Dispatchers.IO) {
        // Dispatchers.IO explicitly. chat() already hops off the main thread, but warmUp is called
        // from a ViewModel's default (main) scope, so without this the 2.6GB load blocked the UI
        // thread — measured at 141 dropped frames on opening the chat, i.e. the warm-up meant to
        // remove a wait created a visible freeze instead.
        inferenceLock.withLock {
            if (engine != null) return@withLock
            val startedAt = SystemClock.elapsedRealtime()
            runCatching { ensureEngine() }
                .onSuccess { Log.i(TAG, "warm-up: engine ready in ${SystemClock.elapsedRealtime() - startedAt}ms") }
                .onFailure { Log.w(TAG, "warm-up skipped: ${it.message}") }
        }
    }

    /**
     * Drops the cached engine and frees the ~2.6GB it holds. Must be called when the model file is
     * deleted, otherwise this class keeps serving inference from an engine backed by a file that no
     * longer exists — Settings would show "not downloaded" while chat carried on working until the
     * process died.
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
     * `sendMessageAsync` emits **deltas, not the running answer** — each emission carries only the
     * newly generated fragment. Verified the hard way: treating each one as the whole answer made
     * the UI flick through one word at a time and finish empty, because the "final" message was
     * just the last fragment. So the fragments are appended here, `onPartial` receives the text
     * accumulated so far, and the accumulated buffer (not the last emission) is what gets returned.
     */
    private suspend fun Conversation.send(message: Message, onPartial: ((String) -> Unit)?): TurnResult {
        if (onPartial == null) {
            val complete = sendMessage(message)
            return TurnResult(complete.extractText(), complete.toolCalls)
        }

        val buffer = StringBuilder()
        var toolCalls: List<com.google.ai.edge.litertlm.ToolCall> = emptyList()

        // Split prefill from decode in the logs. Total time alone can't tell "the prompt was huge"
        // apart from "the answer was long", and those have opposite fixes: the first is the cached
        // prefix, the second is how much the model was asked to write.
        val startedAt = SystemClock.elapsedRealtime()
        var firstTokenAt = 0L

        // Captured before entering NonCancellable, where it would resolve to the uncancellable job.
        val callerJob = currentCoroutineContext()[Job]

        // Collected uncancellably, on purpose.
        //
        // Abandoning the Flow on cancellation does not stop the native decode — it runs on its own
        // thread inside liblitertlm_jni. Unwinding here released the inference mutex while that
        // thread was still writing into the Conversation, so the next turn's session.close(), or a
        // releaseEngine() from onTrimMemory, freed the state underneath it. That is the
        // "null pointer dereference" SIGSEGV in liblitertlm_jni.so: two crashes on-device, both
        // seconds after a turn was stopped, one of them taking the question with it.
        //
        // So instead of walking away: ask the runtime to stop via cancelProcess(), then stay until
        // the Flow actually completes. The wait is short (cancelProcess ends generation promptly)
        // and it guarantees no native work outlives the lock.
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
                        // Strip on the accumulated text so a leading "Ghost:" never flashes on screen.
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

        // NonCancellable swallowed the cancellation so the runtime could be shut down cleanly; the
        // caller still needs a stopped turn to read as stopped rather than as a short answer.
        callerJob?.ensureActive()

        return TurnResult(buffer.toString().stripSelfPrefix().ifBlank { null }, toolCalls)
    }

    /**
     * Raw text of one streamed emission, with no blank-filtering.
     *
     * Deliberately does NOT use `ifBlank { null }` the way [extractText] does. A delta containing
     * only a newline is whitespace-only, so blank-filtering silently dropped every standalone line
     * break: markdown tables collapsed onto a single line, paragraph breaks vanished, and a
     * swallowed blank line fused surrounding text into stray `***`. Answers looked like walls of
     * prose because the newlines were eaten in transit, not because the model failed to emit them.
     * While streaming, whitespace is content.
     */
    private fun Message.rawText(): String =
        contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    private fun Message.extractText(): String? =
        contents.contents.filterIsInstance<Content.Text>()
            .joinToString("") { it.text }
            .stripSelfPrefix()
            .ifBlank { null }

    /**
     * Drops a leading "Ghost:" / "Ghost -" the model sometimes writes for itself.
     *
     * It shows up mostly in fresh conversations, where an empty context seems to read as a
     * transcript to continue rather than a reply to write. The UI already labels who is speaking,
     * so the prefix is pure noise — and stripping it here keeps it out of the DB too, rather than
     * hiding it at render time and leaving it in the stored history the model later reads back.
     */
    private fun String.stripSelfPrefix(): String = ReplyCleanup.stripSelfIntroduction(this)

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
