package com.haven.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.GHOST_SYSTEM_PROMPT
import com.haven.app.llm.GhostMessageSender
import com.haven.app.llm.SendResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val sender: GhostMessageSender,
    private val prefs: HavenPreferences,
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
    private var isQuickAccessSession = false

    private fun systemMessage() = ChatMessage(role = "system", content = GHOST_SYSTEM_PROMPT)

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

    /** Opens (or creates) the dedicated conversation backing the quick-access bubble/notification. */
    fun openQuickAccessConversation() {
        isQuickAccessSession = true
        viewModelScope.launch {
            val id = prefs.quickAccessConversationIdFlow.first()
            if (id != null) switchConversation(id) else newConversation()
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
        _messages.value = _messages.value + ChatMessage(role = "user", content = text)
        runTurn(text)
    }

    /** Retries the last failed turn: strips the trailing error bubble(s) and resends the same user text. */
    fun retryLastMessage() {
        val text = lastUserText ?: return
        _messages.value = _messages.value.let { list ->
            val cutIndex = list.indexOfLast { it.role == "user" && it.content == text }
            if (cutIndex == -1) list else list.subList(0, cutIndex + 1)
        }
        runTurn(text)
    }

    private fun runTurn(userText: String) {
        _isLoading.value = true
        val conversationIdBefore = _activeConversationId.value

        viewModelScope.launch {
            when (val result = sender.send(conversationIdBefore, userText)) {
                is SendResult.Success -> {
                    _activeConversationId.value = result.conversationId
                    if (conversationIdBefore == null && isQuickAccessSession) {
                        prefs.saveQuickAccessConversationId(result.conversationId)
                    }
                    _messages.value = _messages.value + ChatMessage(
                        role = "assistant",
                        content = result.assistantText,
                        providerName = result.providerName
                    )
                }
                is SendResult.Failed -> {
                    _messages.value = _messages.value + ChatMessage(
                        role = "assistant",
                        content = result.message,
                        isError = true
                    )
                }
            }
            _isLoading.value = false
        }
    }
}
