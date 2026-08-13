package com.haven.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.GhostMessageSender
import com.haven.app.llm.SendResult
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the RemoteInput "Reply" action on the persistent Ghost notification/bubble. */
@AndroidEntryPoint
class GhostReplyReceiver : BroadcastReceiver() {

    @Inject lateinit var sender: GhostMessageSender
    @Inject lateinit var prefs: HavenPreferences
    @Inject lateinit var messageDao: MessageDao
    @Inject lateinit var notifications: GhostNotificationController

    override fun onReceive(context: Context, intent: Intent) {
        val replyText = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REMOTE_INPUT_KEY)?.toString()
        if (replyText.isNullOrBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val conversationId = prefs.quickAccessConversationIdFlow.first()
                when (val result = sender.send(conversationId, replyText)) {
                    is SendResult.Success -> {
                        prefs.saveQuickAccessConversationId(result.conversationId)
                        val history = messageDao.getForConversation(result.conversationId).first()
                        notifications.show(history)
                    }
                    is SendResult.Failed -> {
                        val history = conversationId?.let { messageDao.getForConversation(it).first() }.orEmpty()
                        notifications.show(history, transientError = result.message)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
