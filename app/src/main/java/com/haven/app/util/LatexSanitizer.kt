package com.haven.app.util

/**
 * Converts the LaTeX that models habitually emit into plain Unicode, because Haven's markdown
 * renderer has no math support and renders it literally — a plain "what is 7x7" came back as
 * `$7\times 7 = 49$` on screen.
 *
 * A prompt instruction alone isn't enough here: Gemma 4 E2B has already demonstrated (see the
 * search_web saga) that it will ignore soft "don't do X" instructions, so this cleans up at the
 * render layer where the outcome is deterministic. The system prompt asks for plain text too, but
 * this is the part that actually guarantees it.
 *
 * Intentionally narrow — it handles the arithmetic/symbol cases that show up in chat, not general
 * LaTeX. Anything unrecognised keeps its original text rather than being mangled.
 */
object LatexSanitizer {

    private val symbols = listOf(
        "\\times" to "×", "\\div" to "÷", "\\cdot" to "·", "\\pm" to "±",
        "\\leq" to "≤", "\\geq" to "≥", "\\neq" to "≠", "\\approx" to "≈",
        "\\ne" to "≠", "\\le" to "≤", "\\ge" to "≥",
        "\\rightarrow" to "→", "\\leftarrow" to "←", "\\Rightarrow" to "⇒",
        "\\infty" to "∞", "\\degree" to "°", "\\percent" to "%",
        "\\alpha" to "α", "\\beta" to "β", "\\pi" to "π", "\\Delta" to "Δ",
        "\\sum" to "∑", "\\sqrt" to "√", "\\ldots" to "…", "\\dots" to "…",
        "\\," to " ", "\\;" to " ", "\\!" to "", "\\ " to " "
    )

    // Unambiguous math delimiters — $$...$$, \(...\), \[...\] are always math.
    private val blockDelimited = Regex("""\$\$(.+?)\$\$|\\\((.+?)\\\)|\\\[(.+?)\\]""", RegexOption.DOT_MATCHES_ALL)

    // Single $...$ is ambiguous: "$5 and $10" is money, not math, and an earlier version of this
    // happily turned that into "5 and10". Only treated as math when the body actually contains
    // something math-shaped (a LaTeX command, a superscript, or a subscript).
    private val inlineDelimited = Regex("""\$([^$\n]*[\\^_][^$\n]*)\$""")

    private val fraction = Regex("""\\frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""")
    private val textCmd = Regex("""\\(?:text|mathrm|mathbf|mathit)\s*\{([^{}]*)\}""")
    private val leftoverBraces = Regex("""(?<![\\])[{}]""")

    // Binary operators need breathing room ("7\times 7" collapses to "7× 7" otherwise). Prefix
    // symbols like √ are deliberately excluded — "√ 16" would be wrong.
    private val binaryOps = "×÷·±≤≥≠≈→←⇒"
    private val tightBefore = Regex("""(\S)([$binaryOps])""")
    private val tightAfter = Regex("""([$binaryOps])(\S)""")

    fun sanitize(input: String): String {
        if (!input.contains('$') && !input.contains('\\')) return input

        var result = blockDelimited.replace(input) { match ->
            val body = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: return@replace match.value
            convert(body).trim()
        }
        result = inlineDelimited.replace(result) { match -> convert(match.groupValues[1]).trim() }

        // Models also emit bare commands outside any delimiter (e.g. "7 \times 7").
        return convert(result)
    }

    private fun convert(body: String): String {
        var s = body
        s = fraction.replace(s) { "${it.groupValues[1]}/${it.groupValues[2]}" }
        s = textCmd.replace(s) { it.groupValues[1] }
        for ((cmd, replacement) in symbols) {
            s = s.replace(cmd, replacement)
        }
        s = leftoverBraces.replace(s, "")
        s = tightBefore.replace(s, "$1 $2")
        s = tightAfter.replace(s, "$1 $2")
        return s
    }
}
