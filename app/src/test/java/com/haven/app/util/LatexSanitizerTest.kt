package com.haven.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class LatexSanitizerTest {

    /** The reported case: "what is 7x7" came back rendered as literal LaTeX. */
    @Test
    fun `converts the reported inline arithmetic`() {
        assertEquals("7 × 7 = 49", LatexSanitizer.sanitize("""$7\times 7 = 49$"""))
    }

    @Test
    fun `handles block delimiters`() {
        assertEquals("7 × 7 = 49", LatexSanitizer.sanitize("""$$7\times 7 = 49$$"""))
        assertEquals("a ≤ b", LatexSanitizer.sanitize("""\(a \leq b\)"""))
    }

    @Test
    fun `converts bare commands outside any delimiter`() {
        assertEquals("7 × 7", LatexSanitizer.sanitize("""7 \times 7"""))
    }

    @Test
    fun `converts fractions`() {
        assertEquals("1/2", LatexSanitizer.sanitize("""\frac{1}{2}"""))
    }

    /** Money must survive: a single $…$ pair is only math when the body looks like math. */
    @Test
    fun `leaves currency alone`() {
        assertEquals("It costs $5 and $10 in total.", LatexSanitizer.sanitize("It costs \$5 and \$10 in total."))
    }

    @Test
    fun `text with no latex is returned unchanged and cheaply`() {
        val text = "Mangoes are tropical stone fruits."
        assertEquals(text, LatexSanitizer.sanitize(text))
    }

    @Test
    fun `operators get breathing room but prefix symbols do not`() {
        assertEquals("5 ± 1", LatexSanitizer.sanitize("""5\pm1"""))
        assertEquals("√16", LatexSanitizer.sanitize("""\sqrt16"""))
    }
}
