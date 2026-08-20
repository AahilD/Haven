package com.haven.app.ui.chat

/**
 * Whether [text] contains anything [StreamingText] cannot draw, and so needs the full markdown
 * renderer.
 *
 * Exists to remove a class of bug rather than to tune one. Two renderers drawing the same reply
 * disagreed on spacing and on bullet indentation, so every answer visibly re-flowed at the instant
 * generation finished; each mismatch was fixable, but only one at a time, and the next formatting
 * feature would introduce another. Answers that use only what the streaming renderer already
 * handles — paragraphs, bullets, bold, headings — now keep it for good, so there is no handover to
 * mismatch. The markdown renderer is reserved for replies that genuinely need it, where a one-off
 * re-flow is the honest price of tables and code blocks appearing.
 */
fun needsFullMarkdown(text: String): Boolean =
    text.contains("```") ||          // code fences
        text.contains('`') ||        // inline code
        text.contains('|') ||        // tables
        text.contains("](") ||       // links and images
        text.lineSequence().any { line ->
            val trimmed = line.trimStart()
            trimmed.startsWith("> ") ||                        // block quotes
                trimmed.startsWith("---") ||                   // horizontal rules
                ORDERED_ITEM.containsMatchIn(trimmed)          // numbered lists
        }

private val ORDERED_ITEM = Regex("""^\d+[.)]\s""")
