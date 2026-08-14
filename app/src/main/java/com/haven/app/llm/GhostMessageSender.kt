package com.haven.app.llm

import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.db.entity.MessageEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.agent.HavenAgent
import com.haven.app.llm.providers.ClaudeProvider
import com.haven.app.llm.providers.GeminiProvider
import com.haven.app.llm.providers.GhostProvider
import com.haven.app.util.KeystoreHelper
import com.haven.app.util.Keys
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private const val GHOST_BASE_PROMPT =
    "You are Ghost, a helpful assistant inside the Haven app. Use tools to answer questions about the user's calendar and tasks."

/**
 * Current date/time, injected fresh into every request (not baked into a constant) so the model
 * can actually resolve relative ranges like "next week" or "tomorrow" instead of falling back to
 * whatever fixed-range tool it has (e.g. defaulting to "this month" when asked for "next week").
 * Applies to every provider, not just Ghost — none of them had this before.
 */
fun ghostSystemPrompt(memories: List<String> = emptyList()): String {
    val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy, h:mm a", Locale.getDefault())
    val memorySection = if (memories.isEmpty()) "" else
        "\n\nWhat you remember about the user (use the 'remember'/'forget' tools to keep this up to date):\n" +
            memories.joinToString("\n") { "- $it" }
    return "$GHOST_BASE_PROMPT\n\nCurrent date and time: ${fmt.format(Date())}.$memorySection"
}

sealed interface SendResult {
    data class Success(val conversationId: Long, val assistantText: String, val providerName: String?) : SendResult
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
    suspend fun send(conversationId: Long?, userText: String): SendResult {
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

        val history = conversationId?.let { messageDao.getForConversation(it).first() }.orEmpty()
        val memories = memoryDao.getAll().first().map { it.content }
        val fullHistory = listOf(ChatMessage(role = "system", content = ghostSystemPrompt(memories))) +
            history.map { ChatMessage(role = it.role, content = it.content, providerName = it.providerName) } +
            ChatMessage(role = "user", content = userText)

        return runCatching { agent.run(provider, fullHistory) }
            .fold(
                onSuccess = { result ->
                    val assistantReply = result.lastOrNull { it.role == "assistant" }
                    val resolvedId = persistTurn(conversationId, userText, assistantReply)
                    SendResult.Success(resolvedId, assistantReply?.content.orEmpty(), assistantReply?.providerName)
                },
                onFailure = {
                    val detail = if (it is HttpException) {
                        it.response()?.errorBody()?.string() ?: it.message()
                    } else it.message
                    SendResult.Failed("Sorry, something went wrong: $detail")
                }
            )
    }

    private suspend fun persistTurn(conversationId: Long?, userText: String, assistantMessage: ChatMessage?): Long {
        val now = System.currentTimeMillis()
        val resolvedId = if (conversationId == null) {
            conversationDao.insert(ConversationEntity(title = userText.take(50), createdAt = now, updatedAt = now))
        } else {
            conversationDao.touch(conversationId, now)
            conversationId
        }

        messageDao.insert(MessageEntity(conversationId = resolvedId, role = "user", content = userText, providerName = null, timestamp = now))
        if (assistantMessage != null && assistantMessage.content.isNotBlank()) {
            messageDao.insert(
                MessageEntity(
                    conversationId = resolvedId,
                    role = "assistant",
                    content = assistantMessage.content,
                    providerName = assistantMessage.providerName,
                    timestamp = now
                )
            )
        }
        return resolvedId
    }
}
