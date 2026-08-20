package com.haven.app.ui.chat

import androidx.compose.ui.unit.dp

/**
 * Vertical rhythm shared by the streaming renderer and the final markdown render.
 *
 * These exist because the two drifted: markdown's defaults put a full blank line between list
 * items while [StreamingText] packed them at 2dp, so a bulleted reply visibly expanded the instant
 * generation finished. Any spacing either renderer uses belongs here, so the handover stays
 * invisible.
 */
object ChatSpacing {
    /** Between paragraphs / top-level blocks. */
    val BLOCK = 8.dp

    /** Around a list as a whole. */
    val LIST = 4.dp

    /** Between items within a list. */
    val LIST_ITEM = 3.dp
}
