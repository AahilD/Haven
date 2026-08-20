package com.haven.app.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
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
 * Doing this in [GhostReplyReceiver] ANR'd every time: a BroadcastReceiver gets ~10 seconds even
 * with `goAsync()`, and a Ghost turn is 60-110s of pegged CPU.
 *
 * `dataSync` rather than `shortService` — the latter caps at ~3 minutes, and a multi-tool turn has
 * already measured 111s.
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

        // A failure to go foreground must not take the process with it. startForeground can throw
        // ForegroundServiceStartNotAllowedException if the notification-action allowlist window has
        // lapsed, and on API 34+ it can also throw over the service type — neither is worth a crash
        // when the honest outcome is just "this reply didn't run".
        if (!startAsForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        scope.launch {
            try {
                val conversationId = prefs.activeConversationIdFlow.first()
                val result = sender.send(
                    conversationId = conversationId,
                    userText = replyText,
                    // Saved as soon as the row exists, not only on success: beginTurn creates the
                    // conversation before inference, so a failed reply used to leave an orphaned
                    // thread holding the user's message that nothing pointed at.
                    onConversationResolved = { id ->
                        scope.launch { prefs.saveActiveConversationId(id) }
                    }
                )
                when (result) {
                    is SendResult.Success -> {
                        prefs.saveActiveConversationId(result.conversationId)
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
    private fun startAsForeground(): Boolean = try {
        val notification = notifications.buildThinkingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (e: Exception) {
        Log.e(TAG, "Couldn't start in the foreground — dropping this quick reply", e)
        false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "GhostReplyService"
        const val EXTRA_REPLY_TEXT = "reply_text"

        fun start(context: Context, replyText: String) {
            val intent = Intent(context, GhostReplyService::class.java)
                .putExtra(EXTRA_REPLY_TEXT, replyText)
            context.startForegroundService(intent)
        }
    }
}
