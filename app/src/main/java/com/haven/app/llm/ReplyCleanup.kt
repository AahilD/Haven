package com.haven.app.llm

/**
 * Text fixes applied to a model reply before anyone sees it.
 *
 * Separate from the provider so it is plain, testable Kotlin: these are the rules that stopped
 * being prompt wording and became code, and each one is here because the prompt lost.
 */
object ReplyCleanup {

    private val SELF_INTRO = Regex(
        """^\s*(?:I'm |I am |This is |As )?Ghost(?: here| speaking)?\s*[:,.!—-]+\s*""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Drops a leading "Ghost here." / "Ghost:" style self-introduction.
     *
     * The system prompt has told the model not to announce itself through several rewordings and it
     * still does it intermittently — its name sits in its own system instruction, so it stays a
     * plausible opener however that instruction is phrased. Stripping it deterministically makes it
     * impossible rather than discouraged. An earlier version matched only a bare "Ghost:" and so
     * sailed straight past the observed "Ghost here. I can tell you about…".
     *
     * A delimiter is required, so a reply that genuinely opens with the word — "Ghosts are a
     * folklore staple" — is left alone.
     */
    fun stripSelfIntroduction(text: String): String = text.replaceFirst(SELF_INTRO, "").trimStart()
}
