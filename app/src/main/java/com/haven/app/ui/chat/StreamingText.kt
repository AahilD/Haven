package com.haven.app.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * A deliberately tiny renderer used only while a reply is streaming.
 *
 * The full markdown renderer rebuilds its entire composable tree whenever its content changes.
 * Re-running that several times a second tore the reply down and re-created it repeatedly, which is
 * what showed up as flickering — it's a teardown, not a repaint, so throttling only changed how
 * often it happened (80ms and 200ms both flickered).
 *
 * This handles the three things Ghost actually emits mid-answer — bold, bullets, headings — with
 * plain [Text] and an [AnnotatedString]. Cost is linear in the text and it recomposes in place
 * rather than rebuilding, so it stays visually stable while growing.
 *
 * The complete message still renders through real markdown once it's finished, which is when the
 * markdown is well-formed anyway; a half-written `**` or an unclosed list has nothing sensible to
 * render. Typography matches so the handover is invisible for ordinary prose.
 */
@Composable
fun StreamingText(text: String, modifier: Modifier = Modifier) {
    val lines = remember(text) { text.split('\n') }

    Column(modifier = modifier) {
        lines.forEachIndexed { index, raw ->
            val line = raw.trimEnd()
            val trimmed = line.trimStart()
            // Indent drives nesting depth. Matching on the raw line missed indented sub-items
            // entirely, so nested lists rendered as plain text with their "*" marker showing.
            val indent = line.length - trimmed.length
            when {
                trimmed.isBlank() -> Spacer(Modifier.height(ChatSpacing.BLOCK))

                trimmed.startsWith("#") -> Text(
                    text = inlineStyled(trimmed.trimStart('#').trim()),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                isBullet(trimmed) -> Row(
                    modifier = Modifier.padding(start = nestingIndent(indent))
                ) {
                    Text(
                        // Hollow marker for nested levels, matching how markdown renders them.
                        text = if (indent >= 2) "◦" else "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = inlineStyled(trimmed.substring(2)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                else -> Text(
                    text = inlineStyled(trimmed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (index < lines.lastIndex && trimmed.isNotBlank()) {
                Spacer(Modifier.height(if (isBullet(trimmed)) ChatSpacing.LIST_ITEM else ChatSpacing.BLOCK))
            }
        }
    }
}

private fun isBullet(trimmed: String): Boolean =
    trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")

/** Capped so a deeply-indented model response can't push text off the right edge. */
private fun nestingIndent(spaces: Int): androidx.compose.ui.unit.Dp =
    (minOf(spaces / 2, 3) * 14).dp

/**
 * Applies `**bold**` inline.
 *
 * An unclosed trailing `**` is left as-is rather than styled — mid-stream the closing marker simply
 * hasn't arrived yet, and guessing makes text flip between weights as it completes.
 */
private fun inlineStyled(line: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < line.length) {
        val open = line.indexOf("**", i)
        if (open == -1) { append(line.substring(i)); break }
        val close = line.indexOf("**", open + 2)
        if (close == -1) { append(line.substring(i)); break }
        append(line.substring(i, open))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(line.substring(open + 2, close))
        }
        i = close + 2
    }
}

