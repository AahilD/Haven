package com.haven.app.llm

import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.db.entity.MessageEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.agent.HavenAgent
import com.haven.app.llm.agent.SlashCommand
import com.haven.app.llm.providers.ClaudeProvider
import com.haven.app.llm.providers.GeminiProvider
import com.haven.app.llm.providers.GhostProvider
import com.haven.app.util.KeystoreHelper
import com.haven.app.util.Keys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Deliberately does NOT enumerate individual tools.
 *
 * It used to describe web_search and the memory tools by name, which broke once tools became
 * per-turn (see ToolRelevance): the prompt promised capabilities that weren't in that turn's tool
 * list, and Gemma answered "I do have access to a web search tool... let me search for MKBHD now"
 * while holding zero tools. Every tool already carries its own description, so restating them here
 * was both redundant and a source of hallucinated capability.
 *
 * Keeping it tool-agnostic also keeps it *static*, which matters because this text is the cached
 * prefix for GhostProvider's session reuse — and shorter, since it's prefilled on every miss.
 */
private const val GHOST_BASE_PROMPT =
    "You are Ghost, a helpful assistant inside the Haven app. " +
        "Use the tools available to you when they're relevant, and answer directly from your own " +
        "knowledge when they aren't. Never claim to be using a tool you haven't been given. " +
        "Write in plain text and markdown only — never LaTeX or math delimiters like $...$ or \\(...\\); " +
        "write 7 × 7 = 49, not $7\\times 7 = 49$. " +
        // Length is conditional, not blanket. This used to read "Keep answers short — every extra
        // sentence is noticeably slower to generate on-device", which applied just as hard to
        // "explain how engines work in depth" as to "what is 7x7" — it discouraged exactly the
        // answers worth waiting for, while a casual question still came back as a 250-word
        // structured comparison. The cost argument is real but belongs only on padding, so it is
        // scoped to padding here.
        "Match the length of your answer to what was asked. A simple factual question gets one or " +
        "two sentences — no preamble, no restating the question back, no summary at the end; " +
        "padding nobody asked for is noticeably slow to generate on-device. When the user asks for " +
        "detail, or asks how or why something works, answer thoroughly — depth that was asked for " +
        "is worth the wait. " +
        "When a reply covers several items, steps, or comparisons, use a markdown bullet list " +
        "instead of a paragraph; a wall of prose is harder to scan. " +
        "Do not use markdown tables. This runs on a phone-width screen, and even a three-column " +
        "table gets truncated to unreadable fragments. Compare things as bullets instead — one " +
        "bullet per item, with the comparison in the text."

/**
 * Current date/time, injected fresh into every request (not baked into a constant) so the model
 * can actually resolve relative ranges like "next week" or "tomorrow" instead of falling back to
 * whatever fixed-range tool it has (e.g. defaulting to "this month" when asked for "next week").
 * Applies to every provider, not just Ghost — none of them had this before.
 *
 * Memories are deliberately NOT dumped into the prompt in full here — only a count, so Ghost knows
 * they exist without every saved fact bloating every single request. Ghost pulls specifics on demand
 * via the search_memories/list_memories tools, the same "small index always loaded, details fetched
 * on demand" shape as this project's own memory system rather than always-everything-in-context.
 */
fun ghostSystemPrompt(memoryCount: Int = 0): String {
    val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
    val memoryNote = if (memoryCount > 0) "\n\nYou have $memoryCount saved memories about the user." else ""
    return "$GHOST_BASE_PROMPT\n\nCurrent date: ${fmt.format(Date())} (${timeOfDay()})." +
        " If you need the exact time, say so rather than guessing." +
        "\nThe next seven days are: ${upcomingDays()}." +
        " Use these dates directly — do not count forward yourself.$memoryNote"
}

/**
 * The next seven days spelled out, e.g. "Sat Aug 15, Sun Aug 16, Wed Aug 19…".
 *
 * Gemma 4 E2B cannot reliably do calendar arithmetic. Asked to add a task for "next Wednesday" on
 * Friday 14 August it produced "Wednesday, August 28" — both the wrong date (the 19th) and the
 * wrong weekday (the 28th is a Friday), then wrote that straight into Google Tasks. Wrong data in a
 * real calendar is worse than a slow answer, and no amount of prompt wording fixes arithmetic.
 *
 * Listing the dates turns the computation into a lookup. Costs ~120 characters, and changes once a
 * day — so unlike a clock time it barely disturbs GhostProvider's cached prefix.
 */
private fun upcomingDays(): String {
    val fmt = SimpleDateFormat("EEE MMM d", Locale.getDefault())
    val cal = Calendar.getInstance()
    return (1..7).joinToString(", ") {
        cal.add(Calendar.DAY_OF_YEAR, 1)
        fmt.format(cal.time)
    }
}

/**
 * Coarse time-of-day label instead of a clock time.
 *
 * The system prompt is the cached prefix for [com.haven.app.llm.providers.GhostProvider]'s session
 * reuse, so anything in it that changes invalidates the cache and forces a full re-prefill. A
 * timestamp to the minute changed 288×/day; a 5-minute bucket still changed 288/5×/day, and was
 * measured on-device costing ~12s instead of ~4s on the first question after each boundary.
 *
 * This changes four times a day, so the cache survives for hours. Nothing is really lost: the model
 * uses this for relative reasoning ("tomorrow", "next week", "tonight"), where the date plus a
 * rough part of day is sufficient, and any exact time the user cares about comes from their own
 * message. The prompt tells it to ask rather than invent a precise time it doesn't have.
 */
private fun timeOfDay(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "morning"
    in 12..16 -> "afternoon"
    in 17..20 -> "evening"
    else -> "night"
}

sealed interface SendResult {
    data class Success(
        val conversationId: Long,
        val assistantText: String,
        val providerName: String?,
        val durationMs: Long? = null,
        val source: String? = null,
        val citations: List<Citation> = emptyList()
    ) : SendResult
    data class Failed(val message: String) : SendResult
}

/**
 * Provider selection + agent run + persistence, driven entirely off the DB rather than an
 * in-memory message list — usable from contexts with no live ViewModel (notification quick-reply,
 * bubble activity on cold start), unlike [com.haven.app.ui.chat.ChatViewModel] which keeps its
 * own in-memory StateFlow for snappy UI updates while the chat screen is open.
 */
class GhostMessageSender @Inject constructor(
    private val agent: HavenAgent,
    private val claudeProvider: ClaudeProvider,
    private val geminiProvider: GeminiProvider,
    private val ghostProvider: GhostProvider,
    private val prefs: HavenPreferences,
    private val keystore: KeystoreHelper,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val memoryDao: GhostMemoryDao
) {
    /**
     * Starts loading the on-device engine, if Ghost is the selected provider.
     *
     * Called when a chat surface opens rather than at app start: loading 2.6GB for someone who only
     * glanced at the dashboard would be wasteful, but by the time a question is typed the load has
     * usually finished, so the first answer no longer pays for it.
     */
    suspend fun warmUp() {
        if (prefs.llmProviderFlow.first() == "Ghost") ghostProvider.warmUp()
    }

    suspend fun send(
        conversationId: Long?,
        userText: String,
        /**
         * Fires as soon as the turn has a conversation row, before inference starts.
         *
         * The caller needs the id early: if the turn is cancelled or fails, [send] either never
         * returns or returns [SendResult.Failed], and a caller that only learned the id from
         * [SendResult.Success] would start a *second* conversation on the next message, orphaning
         * the one holding the question just asked.
         */
        onConversationResolved: ((Long) -> Unit)? = null,
        onPartial: ((String) -> Unit)? = null
    ): SendResult {
        val providerName = prefs.llmProviderFlow.first()
        val provider = when (providerName) {
            "Claude" -> claudeProvider
            "Gemini" -> geminiProvider
            "Ghost" -> ghostProvider
            else -> null
        } ?: return SendResult.Failed("$providerName isn't wired up yet — switch to Claude, Gemini, or Ghost in Settings → Assistant.")

        if (providerName != "Ghost") {
            val keyName = if (providerName == "Gemini") Keys.GEMINI else Keys.CLAUDE
            if (keystore.get(keyName).isNullOrBlank()) {
                return SendResult.Failed("No API key set for $providerName. Add one in Settings → Assistant before chatting.")
            }
        }

        // Written before inference rather than as part of one end-of-turn commit. Persisting the
        // whole turn at the end meant stopping generation — or any failure — discarded the question
        // along with the answer: the bubble stayed on screen until the next reload, then silently
        // vanished. What you sent is now saved the moment you send it, whatever becomes of the reply.
        val resolvedId = beginTurn(conversationId, userText)
        onConversationResolved?.invoke(resolvedId)

        // Parsed from the raw text, but stripped before the model reads it: the stored message
        // keeps the "/wiki" the user typed so the transcript matches what they did, while the model
        // gets a clean question instead of a token it has to interpret.
        val command = SlashCommand.parse(userText)

        val memoryCount = memoryDao.count()
        // Read back rather than appending userText by hand — the row above is already the last
        // message, and appending it again would send the model the same question twice.
        val fullHistory = listOf(ChatMessage(role = "system", content = ghostSystemPrompt(memoryCount))) +
            HistoryWindow.trim(messageDao.getForConversation(resolvedId).first()) { it.content.length }
                .map {
                    val content = if (it.role == "user") SlashCommand.parse(it.content).message else it.content
                    ChatMessage(role = it.role, content = content, providerName = it.providerName)
                }

        val startTime = System.currentTimeMillis()
        return try {
            val result = agent.run(
                provider,
                fullHistory,
                onPartial = onPartial,
                forcedToolNames = command.toolNames
            )
            val durationMs = System.currentTimeMillis() - startTime
            val assistantReply = result.lastOrNull { it.role == "assistant" }?.copy(durationMs = durationMs)
            persistAssistant(resolvedId, assistantReply)
            SendResult.Success(
                resolvedId,
                assistantReply?.content.orEmpty(),
                assistantReply?.providerName,
                durationMs,
                assistantReply?.source,
                assistantReply?.citations.orEmpty()
            )
        } catch (cancellation: CancellationException) {
            // Rethrown, never folded into a failure. This was `runCatching`, which catches
            // Throwable — and CancellationException is a Throwable — so stopping a turn came back
            // as an ordinary error and the chat posted a bubble reading "Sorry, something went
            // wrong: Job was cancelled". Cancellation is not a failure; it has to keep propagating
            // so the caller's coroutine actually ends.
            throw cancellation
        } catch (t: Throwable) {
            val detail = if (t is HttpException) {
                t.response()?.errorBody()?.string() ?: t.message()
            } else t.message
            SendResult.Failed("Sorry, something went wrong: $detail")
        }
    }

    /** Creates or touches the conversation and records the user's message. */
    private suspend fun beginTurn(conversationId: Long?, userText: String): Long {
        val now = System.currentTimeMillis()
        val resolvedId = if (conversationId == null) {
            conversationDao.insert(ConversationEntity(title = userText.take(50), createdAt = now, updatedAt = now))
        } else {
            conversationDao.touch(conversationId, now)
            conversationId
        }
        messageDao.insert(MessageEntity(conversationId = resolvedId, role = "user", content = userText, providerName = null, timestamp = now))
        return resolvedId
    }

    private suspend fun persistAssistant(resolvedId: Long, assistantMessage: ChatMessage?) {
        val now = System.currentTimeMillis()
        if (assistantMessage != null && assistantMessage.content.isNotBlank()) {
            messageDao.insert(
                MessageEntity(
                    conversationId = resolvedId,
                    role = "assistant",
                    content = assistantMessage.content,
                    providerName = assistantMessage.providerName,
                    timestamp = now,
                    durationMs = assistantMessage.durationMs,
                    source = assistantMessage.source,
                    citations = Citation.toJson(assistantMessage.citations)
                )
            )
        }
    }

}
