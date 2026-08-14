package com.haven.app.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.GhostMessageSender
import com.haven.app.llm.SendResult
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Runs a notification quick-reply turn.
 *
 * This exists because doing the work in [GhostReplyReceiver] ANR'd every single time: a
 * BroadcastReceiver gets roughly 10 seconds (even with `goAsync()`), while a Ghost turn takes
 * 60-110s of pegged CPU on-device. Android logged it as
 * `ANR in com.haven.app / Reason: Broadcast of Intent { cmp=.../GhostReplyReceiver }`.
 *
 * A foreground service is the sanctioned mechanism for user-initiated work that has to run to
 * completion. `dataSync` rather than `shortService` because shortService caps at ~3 minutes and a
 * multi-tool Ghost turn has already been measured at 111s — too close to that ceiling to rely on.
 */
@AndroidEntryPoint
class GhostReplyService : Service() {

    @Inject lateinit var sender: GhostMessageSender
    @Inject lateinit var prefs: HavenPreferences
    @Inject lateinit var messageDao: MessageDao
    @Inject lateinit var notifications: GhostNotificationController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val replyText = intent?.getStringExtra(EXTRA_REPLY_TEXT)
        if (replyText.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        startAsForeground()

        scope.launch {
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
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Reuses the existing quick-access notification as the foreground notification, so the user
     * sees their own chat thread rather than a second "Haven is running" entry.
     */
    private fun startAsForeground() {
        val notification = notifications.buildThinkingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_REPLY_TEXT = "reply_text"

        fun start(context: Context, replyText: String) {
            val intent = Intent(context, GhostReplyService::class.java)
                .putExtra(EXTRA_REPLY_TEXT, replyText)
            context.startForegroundService(intent)
        }
    }
}
