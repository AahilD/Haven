package com.haven.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.Citation
import com.haven.app.llm.ghostSystemPrompt
import com.haven.app.llm.GhostMessageSender
import com.haven.app.llm.SendResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// How often the revealed text advances. ~30fps: fast enough that character-by-character reads as
// smooth writing, slow enough that re-rendering the answer each tick stays cheap.
private const val REVEAL_FRAME_MS = 33L

// Characters revealed per tick when caught up. Decode produces roughly 10-20 chars/sec, so one
// character per frame (~30/sec) always outruns it and the text is never behind.
private const val MIN_REVEAL_STEP = 1

// When a burst arrives at once, drain the backlog by this fraction per frame instead of crawling
// through it one character at a time.
private const val REVEAL_CATCHUP_DIVISOR = 6

// How long the reveal may keep running after the answer is complete, so the last few characters
// finish being written instead of snapping into place.
private const val REVEAL_DRAIN_TIMEOUT_MS = 600L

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

    // The answer as it generates. Non-null only while a streaming turn is in flight; the UI shows
    // it in place of the typing indicator so a long reply reads as progress rather than a dead wait.
    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId

    val conversations: StateFlow<List<ConversationEntity>> = conversationDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastUserText: String? = null
    private var turnJob: Job? = null

    init {
        // Overlaps the model load with the user reading the screen and typing — see warmUp.
        viewModelScope.launch { runCatching { sender.warmUp() } }

        // Rebuild the last open conversation from disk. The process gets killed often (Haven holds
        // ~2.8GB while the Ghost model is loaded), and without this the user lands on a blank thread
        // every time they switch apps and come back — the messages were in the DB the whole time,
        // just never reloaded.
        viewModelScope.launch {
            prefs.activeConversationIdFlow.first()?.let { id ->
                if (conversationDao.exists(id)) switchConversation(id)
            }
        }
    }

    private fun systemMessage() = ChatMessage(role = "system", content = ghostSystemPrompt())

    fun newConversation() {
        _activeConversationId.value = null
        lastUserText = null
        _messages.value = listOf(systemMessage())
        viewModelScope.launch { prefs.saveActiveConversationId(null) }
    }

    fun switchConversation(id: Long) {
        viewModelScope.launch {
            val history = messageDao.getForConversation(id).first()
            _activeConversationId.value = id
            lastUserText = null
            _messages.value = listOf(systemMessage()) + history.map {
                ChatMessage(role = it.role, content = it.content, providerName = it.providerName, durationMs = it.durationMs, source = it.source, citations = Citation.fromJson(it.citations))
            }
            prefs.saveActiveConversationId(id)
        }
    }

    /**
     * Opens whatever conversation is currently active — the same one the in-app chat shows.
     *
     * The bubble used to keep its own separate thread, which meant asking Ghost something in the
     * app and following up from the bubble started from nothing, twice over. For an assistant
     * that's meant to be continuously available, the surface you happen to reach it through
     * shouldn't fork the conversation.
     */
    fun openQuickAccessConversation() {
        viewModelScope.launch {
            val id = prefs.activeConversationIdFlow.first()
            if (id != null && conversationDao.exists(id)) switchConversation(id) else newConversation()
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
        // Guard against overlapping turns. Ghost's on-device inference takes ~60s, so double-sends
        // are easy to trigger, and two in-flight turns interleave writes to both _messages and the
        // DB — and would drive two concurrent GhostProvider.chat() calls.
        if (_isLoading.value) return
        lastUserText = text
        _messages.value = _messages.value + ChatMessage(role = "user", content = text)
        runTurn(text)
    }

    /** Retries the last failed turn: strips the trailing error bubble(s) and resends the same user text. */
    fun retryLastMessage() {
        if (_isLoading.value) return
        val text = lastUserText ?: return
        _messages.value = _messages.value.let { list ->
            val cutIndex = list.indexOfLast { it.role == "user" && it.content == text }
            if (cutIndex == -1) list else list.subList(0, cutIndex + 1)
        }
        runTurn(text)
    }

    /**
     * Abandons the in-flight turn.
     *
     * Only the half-written reply is discarded — the question survives, since it is written to the
     * database before inference starts. Keeping the partial would mean showing text that was never
     * persisted, which vanishes on the next reload; dropping it deliberately beats losing it
     * confusingly.
     */
    fun cancelTurn() {
        turnJob?.cancel()
        turnJob = null
        _streamingText.value = null
        _isLoading.value = false
    }

    private fun runTurn(userText: String) {
        _isLoading.value = true
        val conversationIdBefore = _activeConversationId.value

        turnJob = viewModelScope.launch {
            // Display is decoupled from arrival.
            //
            // Text used to be pushed to the UI straight from the provider callback on a 200ms
            // throttle, so it appeared in lumpy bursts of several words at whatever uneven rate the
            // model happened to decode at. Instead, arrival just fills a buffer, and a steady loop
            // reveals it a character at a time — so the writing looks even regardless of how
            // unevenly the tokens actually landed.
            val arrived = MutableStateFlow("")
            var arrivalFinished = false
            val revealJob = launch {
                var shown = 0
                while (isActive) {
                    val target = arrived.value
                    if (shown < target.length) {
                        val remaining = target.length - shown
                        val step = maxOf(MIN_REVEAL_STEP, remaining / REVEAL_CATCHUP_DIVISOR)
                        shown = minOf(target.length, shown + step)
                        _streamingText.value = target.take(shown)
                    } else if (arrivalFinished) {
                        // Everything written has been shown, and no more is coming.
                        break
                    }
                    delay(REVEAL_FRAME_MS)
                }
            }

            val result = sender.send(
                conversationId = conversationIdBefore,
                userText = userText,
                onConversationResolved = { id ->
                    // Adopted here rather than on success so that stopping or failing a brand-new
                    // conversation's first message keeps the next one in the same thread.
                    _activeConversationId.value = id
                    if (conversationIdBefore == null) {
                        viewModelScope.launch { prefs.saveActiveConversationId(id) }
                    }
                }
            ) { partial ->
                // Already stripped of any "Ghost here." opener by GhostProvider, which does it on
                // the accumulated text so the prefix never reaches the screen at all.
                arrived.value = partial
            }
            // Let the tail drain at the normal pace rather than snapping to the end, but don't let
            // a large backlog hold the finished message back. Joined rather than merely cancelled:
            // cancel() isn't immediate, so the loop could otherwise write one more partial *after*
            // the final text had been swapped in, leaving stale text on screen.
            arrivalFinished = true
            withTimeoutOrNull(REVEAL_DRAIN_TIMEOUT_MS) { revealJob.join() }
            revealJob.cancelAndJoin()
            _streamingText.value = null
            when (result) {
                is SendResult.Success -> {
                    _activeConversationId.value = result.conversationId
                    if (conversationIdBefore == null) {
                        prefs.saveActiveConversationId(result.conversationId)
                    }
                    _messages.value = _messages.value + ChatMessage(
                        role = "assistant",
                        content = result.assistantText,
                        providerName = result.providerName,
                        durationMs = result.durationMs,
                        source = result.source,
                        citations = result.citations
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
