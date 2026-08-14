package com.haven.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import dagger.hilt.android.AndroidEntryPoint

/**
 * Handles the RemoteInput "Reply" action on the persistent Ghost notification/bubble.
 *
 * Deliberately does nothing but hand off to [GhostReplyService]. Running the turn here ANR'd every
 * time — a receiver gets ~10s even with `goAsync()`, and a Ghost turn is 60-110s of pegged CPU.
 */
@AndroidEntryPoint
class GhostReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val replyText = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REMOTE_INPUT_KEY)?.toString()
        if (replyText.isNullOrBlank()) return
        GhostReplyService.start(context, replyText)
    }
}
