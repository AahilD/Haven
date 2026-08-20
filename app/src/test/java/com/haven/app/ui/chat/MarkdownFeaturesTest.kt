package com.haven.app.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the rule that decides which renderer draws a finished reply.
 *
 * A false negative is the expensive direction: content routed to the streaming renderer that it
 * cannot draw (a table, a code block) would be shown as raw markup, so the "needs markdown" cases
 * matter more than the "doesn't" ones.
 */
class MarkdownFeaturesTest {

    @Test
    fun `plain prose and bullets stay on the streaming renderer`() {
        assertFalse(needsFullMarkdown("Mangoes are tropical stone fruits."))
        assertFalse(needsFullMarkdown("- They grow on Mangifera indica.\n- They are native to South Asia."))
        assertFalse(needsFullMarkdown("**Health Benefits:**\n- High in water content."))
        assertFalse(needsFullMarkdown("# Heading\n\nSome text."))
        assertFalse(needsFullMarkdown(""))
    }

    @Test
    fun `tables need the markdown renderer`() {
        assertTrue(needsFullMarkdown("| Feature | Value |\n| --- | --- |\n| Chip | M5 |"))
    }

    @Test
    fun `code needs the markdown renderer`() {
        assertTrue(needsFullMarkdown("```kotlin\nval x = 1\n```"))
        assertTrue(needsFullMarkdown("Call `sendMessageAsync` to stream."))
    }

    @Test
    fun `links and images need the markdown renderer`() {
        assertTrue(needsFullMarkdown("See [the docs](https://developer.android.com)."))
    }

    @Test
    fun `numbered lists need the markdown renderer`() {
        assertTrue(needsFullMarkdown("1. First step\n2. Second step"))
        assertTrue(needsFullMarkdown("  1) Indented first step"))
    }

    @Test
    fun `block quotes and rules need the markdown renderer`() {
        assertTrue(needsFullMarkdown("> quoted text"))
        assertTrue(needsFullMarkdown("above\n\n---\n\nbelow"))
    }

    /** A year or a price must not be mistaken for an ordered-list marker. */
    @Test
    fun `numbers in prose do not trigger the markdown renderer`() {
        assertFalse(needsFullMarkdown("It was released in 2026. It costs a lot."))
        assertFalse(needsFullMarkdown("The M5 is 2x faster."))
    }
}
