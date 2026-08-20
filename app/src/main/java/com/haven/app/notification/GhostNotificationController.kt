package com.haven.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.haven.app.MainActivity
import com.haven.app.R
import com.haven.app.data.local.db.entity.MessageEntity
import com.haven.app.ui.chat.GhostBubbleActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

// v2: Android refuses to lower an existing channel's importance once created (the original was
// IMPORTANCE_DEFAULT and showed up as mImportance=3 mUserLockedFields=10 in dumpsys, still
// alerting). A new channel id is the only way to actually get a silent one; the old one is
// deleted below so it doesn't linger in system settings.
private const val OLD_CHANNEL_ID = "ghost_quick_access"
private const val CHANNEL_ID = "ghost_quick_access_v2"
internal const val NOTIFICATION_ID = 1001
private const val SHORTCUT_ID = "ghost_quick_access_shortcut"
const val REMOTE_INPUT_KEY = "ghost_quick_reply"

// Distinct request codes. All three PendingIntents previously used 0, which relies on Intent
// component differences alone to keep them apart — fragile, and free to fix.
private const val REQ_REPLY = 1
private const val REQ_BUBBLE = 2
private const val REQ_CONTENT = 3

private const val TAG = "GhostNotification"

/**
 * Builds/updates the single notification that serves as both the persistent quick-access
 * notification (with a RemoteInput quick-reply action) and, when the user has enabled bubbles
 * for Haven, the floating chat bubble — Android surfaces the same MessagingStyle notification
 * as either depending on that per-app setting, no separate code path needed.
 */
@Singleton
class GhostNotificationController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val notificationManager = NotificationManagerCompat.from(context)

    init {
        // IMPORTANCE_LOW: this notification is a permanent fixture, not an alert. DEFAULT made it
        // buzz and play a sound on every update — including every Ghost reply.
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Ghost quick access",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent quick-reply and bubble access to Ghost"
            setSound(null, null)
            enableVibration(false)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(OLD_CHANNEL_ID)
        manager.createNotificationChannel(channel)
    }

    private val ghostPerson = Person.Builder().setName("Ghost").build()
    private val userPerson = Person.Builder().setName("You").build()

    /**
     * @param forceNewPost cancels the existing notification before re-posting. Android treats a
     * re-post under the same id as an *update*, and an update to a bubble the user dismissed is
     * deliberately not re-floated — dismissal is a strong signal the platform protects. Cancelling
     * first makes it a genuinely new notification, which is eligible to bubble again. Only used
     * when the user has clearly asked for it back (i.e. reopened the app), never on routine updates.
     */
    fun show(
        recentMessages: List<MessageEntity> = emptyList(),
        transientError: String? = null,
        forceNewPost: Boolean = false
    ) {
        if (forceNewPost) {
            when (bubbleState()) {
                // Already floating — do nothing. Re-posting here is what orphaned the old bubble
                // task (GhostBubbleActivity is documentLaunchMode="always", so every re-post spawns
                // a fresh document) and left two bubbles on screen, one of them dead.
                BubbleState.BUBBLED -> return
                // Live notification that is no longer bubbled: the user dismissed the bubble.
                // Android won't re-float an *update*, so it has to be cancelled and posted fresh.
                BubbleState.POSTED_NOT_BUBBLED -> notificationManager.cancel(NOTIFICATION_ID)
                // Nothing there at all — a plain post is enough.
                BubbleState.ABSENT -> Unit
            }
        }
        // Posting without POST_NOTIFICATIONS silently does nothing, which is the worst outcome
        // here: the bubble *is* this notification, so a denied permission looks like the bubble
        // feature being broken rather than a permission being off. Checked explicitly so the reason
        // is at least in the log.
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted — no notification, and therefore no bubble")
            return
        }
        notificationManager.notify(NOTIFICATION_ID, build(recentMessages, transientError))
    }

    /** Foreground-service notification shown while a quick-reply turn is running. */
    fun buildThinkingNotification(): android.app.Notification =
        build(emptyList(), transientMessage = "Thinking…")

    private fun build(
        recentMessages: List<MessageEntity>,
        transientError: String? = null,
        transientMessage: String? = null
    ): android.app.Notification {
        ensureShortcut()

        val style = NotificationCompat.MessagingStyle(userPerson)
        if (recentMessages.isEmpty() && transientError == null) {
            style.addMessage("Ask me anything or tell me what to do.", System.currentTimeMillis(), ghostPerson)
        } else {
            recentMessages.takeLast(10).forEach { msg ->
                val sender = if (msg.role == "user") userPerson else ghostPerson
                style.addMessage(msg.content, msg.timestamp, sender)
            }
        }
        if (transientError != null) {
            style.addMessage(transientError, System.currentTimeMillis(), ghostPerson)
        }
        if (transientMessage != null) {
            style.addMessage(transientMessage, System.currentTimeMillis(), ghostPerson)
        }

        val replyIntent = Intent(context, GhostReplyReceiver::class.java)
        val replyPendingIntent = PendingIntent.getBroadcast(
            context, REQ_REPLY, replyIntent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val remoteInput = RemoteInput.Builder(REMOTE_INPUT_KEY)
            .setLabel("Reply to Ghost")
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send, "Reply", replyPendingIntent
        ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

        // FLAG_MUTABLE only — deliberately NOT FLAG_UPDATE_CURRENT. Updating a PendingIntent that
        // a live bubble is already holding rewrites the target underneath it, which is a strong
        // candidate for the bubble that floats but refuses to expand. Distinct request codes so
        // this can never be confused with the content intent either.
        val bubbleTargetIntent = PendingIntent.getActivity(
            context, REQ_BUBBLE,
            Intent(context, GhostBubbleActivity::class.java),
            PendingIntent.FLAG_MUTABLE
        )
        val bubbleMetadata = NotificationCompat.BubbleMetadata.Builder(bubbleTargetIntent, IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setDesiredHeight(600)
            .setAutoExpandBubble(false)
            // Hide the shade entry and leave only the floating bubble. Android falls back to
            // showing the notification anyway if bubbles are unavailable or switched off for the
            // app, so this can't strip away the only way to reach Ghost.
            .setSuppressNotification(true)
            .build()

        val contentIntent = PendingIntent.getActivity(
            context, REQ_CONTENT,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_ghost_notification)
            .setStyle(style)
            .setShortcutId(SHORTCUT_ID)
            // addPerson is part of what makes Android treat this as a *conversation*; without it
            // conversation handling is inconsistent, which is likely why "selected conversations
            // can bubble" produced a bubble that wouldn't open.
            .addPerson(ghostPerson)
            .setBubbleMetadata(bubbleMetadata)
            .addAction(replyAction)
            .setContentIntent(contentIntent)
            // Not setOngoing(true): Google's bubble samples don't, and an undismissable
            // notification fights the bubble's own dismiss lifecycle. The bubble persists on its
            // own; it doesn't need the notification pinned to stay reachable.
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // Silent + low priority: it's a persistent affordance, not an alert. setOnlyAlertOnce
            // stops each Ghost reply re-alerting as the thread updates.
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()

        return notification
    }

    private enum class BubbleState { BUBBLED, POSTED_NOT_BUBBLED, ABSENT }

    /**
     * Distinguishes "bubble is on screen" from "notification exists".
     *
     * These are not the same thing, which is what broke the previous attempt: dismissing a bubble
     * does *not* cancel the notification — with setSuppressNotification(true) it stays active and
     * merely stops being bubbled. Checking only for existence therefore saw a live notification,
     * skipped the re-post, and left the user with no bubble at all. FLAG_BUBBLE is the bit that
     * actually says whether it's floating.
     */
    private fun bubbleState(): BubbleState {
        val active = context.getSystemService(NotificationManager::class.java)
            ?.activeNotifications
            ?.firstOrNull { it.id == NOTIFICATION_ID }
            ?: return BubbleState.ABSENT
        val bubbled = (active.notification.flags and Notification.FLAG_BUBBLE) != 0
        return if (bubbled) BubbleState.BUBBLED else BubbleState.POSTED_NOT_BUBBLED
    }

    fun dismiss() {
        notificationManager.cancel(NOTIFICATION_ID)
    }

    private fun ensureShortcut() {
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel("Ghost")
            .setLongLived(true)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW))
            .setPerson(ghostPerson)
            .setCategories(setOf("android.shortcut.conversation"))
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }
}
