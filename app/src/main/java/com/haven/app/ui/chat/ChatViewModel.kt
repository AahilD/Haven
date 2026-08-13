package com.haven.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.db.entity.MessageEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.agent.HavenAgent
import com.haven.app.llm.providers.ClaudeProvider
import com.haven.app.llm.providers.GeminiProvider
import com.haven.app.util.KeystoreHelper
import com.haven.app.util.Keys
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

private const val SYSTEM_PROMPT =
    "You are Ghost, a helpful assistant inside the Haven app. Use tools to answer questions about the user's calendar and tasks."

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val agent: HavenAgent,
    private val claudeProvider: ClaudeProvider,
    private val geminiProvider: GeminiProvider,
    private val prefs: HavenPreferences,
    private val keystore: KeystoreHelper,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(listOf(systemMessage()))
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId

    val conversations: StateFlow<List<ConversationEntity>> = conversationDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastUserText: String? = null

    private fun systemMessage() = ChatMessage(role = "system", content = SYSTEM_PROMPT)

    fun newConversation() {
        _activeConversationId.value = null
        lastUserText = null
        _messages.value = listOf(systemMessage())
    }

    fun switchConversation(id: Long) {
        viewModelScope.launch {
            val history = messageDao.getForConversation(id).first()
            _activeConversationId.value = id
            lastUserText = null
            _messages.value = listOf(systemMessage()) + history.map {
                ChatMessage(role = it.role, content = it.content, providerName = it.providerName)
            }
        }
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            conversationDao.delete(id)
            if (_activeConversationId.value == id) newConversation()
        }
    }

    fun renameConversation(id: Long, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { conversationDao.updateTitle(id, title.take(50)) }
    }

    fun sendMessage(text: String) {
        lastUserText = text
        val withUserMessage = _messages.value + ChatMessage(role = "user", content = text)
        runTurn(withUserMessage, text)
    }

    /** Retries the last failed turn: strips the trailing error bubble(s) and resends the same user text. */
    fun retryLastMessage() {
        val text = lastUserText ?: return
        val withoutError = _messages.value.let { list ->
            val cutIndex = list.indexOfLast { it.role == "user" && it.content == text }
            if (cutIndex == -1) list else list.subList(0, cutIndex + 1)
        }
        runTurn(withoutError, text)
    }

    private fun runTurn(withUserMessage: List<ChatMessage>, userText: String) {
        _messages.value = withUserMessage
        _isLoading.value = true

        viewModelScope.launch {
            val providerName = prefs.llmProviderFlow.first()
            val provider = when (providerName) {
                "Claude" -> claudeProvider
                "Gemini" -> geminiProvider
                else -> null
            }
            if (provider == null) {
                fail(withUserMessage, "$providerName isn't wired up yet — switch to Claude or Gemini in Settings → Assistant.")
                return@launch
            }
            val keyName = if (providerName == "Gemini") Keys.GEMINI else Keys.CLAUDE
            if (keystore.get(keyName).isNullOrBlank()) {
                fail(withUserMessage, "No API key set for $providerName. Add one in Settings → Assistant before chatting.")
                return@launch
            }
            runCatching { agent.run(provider, withUserMessage) }
                .onSuccess { result ->
                    _messages.value = result
                    val assistantReply = result.lastOrNull { it.role == "assistant" }
                    persistTurn(userText = userText, assistantMessage = assistantReply)
                }
                .onFailure {
                    val detail = if (it is HttpException) {
                        it.response()?.errorBody()?.string() ?: it.message()
                    } else it.message
                    android.util.Log.e("ChatViewModel", "agent.run failed", it)
                    android.util.Log.e("ChatViewModel", "error detail: $detail")
                    fail(withUserMessage, "Sorry, something went wrong: $detail")
                }
            _isLoading.value = false
        }
    }

    private fun fail(withUserMessage: List<ChatMessage>, content: String) {
        _messages.value = withUserMessage + ChatMessage(role = "assistant", content = content, isError = true)
        _isLoading.value = false
    }

    private suspend fun persistTurn(userText: String, assistantMessage: ChatMessage?) {
        val now = System.currentTimeMillis()
        var conversationId = _activeConversationId.value

        if (conversationId == null) {
            conversationId = conversationDao.insert(
                ConversationEntity(
                    title = userText.take(50),
                    createdAt = now,
                    updatedAt = now
                )
            )
            _activeConversationId.value = conversationId
        } else {
            conversationDao.touch(conversationId, now)
        }

        messageDao.insert(MessageEntity(conversationId = conversationId, role = "user", content = userText, providerName = null, timestamp = now))
        if (assistantMessage != null && assistantMessage.content.isNotBlank()) {
            messageDao.insert(
                MessageEntity(
                    conversationId = conversationId,
                    role = "assistant",
                    content = assistantMessage.content,
                    providerName = assistantMessage.providerName,
                    timestamp = now
                )
            )
        }
    }
}
