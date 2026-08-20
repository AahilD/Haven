package com.haven.app.llm.agent

import com.haven.app.llm.Tool
import com.haven.app.llm.agent.retrieval.LexicalToolRetriever
import com.haven.app.llm.agent.retrieval.ToolGroups
import com.haven.app.llm.agent.retrieval.ToolRetriever

/**
 * Picks which tool groups are worth sending for a given message.
 *
 * Tool declarations are serialised into the prompt and are part of GhostProvider's cached prefix,
 * so a set that changes between turns costs a ~29s rebuild against a ~1.3s cache hit. Sending few
 * tools, and the *same* few, is the biggest speed lever available.
 *
 * Selection is **ranked, not gated**: a [ToolRetriever] scores every group and the cut is made once
 * over all of them. A keyword gate missed by one word meant a tool was never offered at all, so
 * Ghost denied capabilities it had; a ranked group that fits less well merely scores lower.
 *
 * Failure modes are asymmetric — a wrongly included group costs prefill, a wrongly excluded one
 * makes Ghost deny a capability — so every knob here errs wide.
 */
object ToolRelevance {

    /** Keep a group scoring at least this fraction of the best one. Wide on purpose. */
    private const val RELATIVE_CUTOFF = 0.35

    /**
     * Below this, treat a score as noise. Measured, not picked: genuine matches score 3.0–9.2,
     * unrelated questions 0, and incidental single-word collisions 1.1–2.0. This sits in that gap.
     */
    private const val ABSOLUTE_FLOOR = 2.5

    /** Ceiling on how much prefill one message can buy, regardless of score. */
    private const val MAX_GROUPS = 3

    /**
     * Nudges the groups about the user's own life, as insurance against vocabulary the ranker
     * doesn't know. Deliberately below [ABSOLUTE_FLOOR] so it can never pull a group in alone —
     * it only rescues one that already half-matched.
     */
    private const val PERSONAL_BOOST = 0.8

    /** "me" is absent on purpose — "tell me"/"show me" are ordinary phrasing for any question. */
    private val personalMarkers = setOf("my", "mine", "i", "i'm", "im", "i've")

    private val retriever: ToolRetriever = LexicalToolRetriever()

    /**
     * @param available every tool the registry could offer, already filtered for configuration.
     * @param forcedToolNames set by a leading /command; null means rank normally. An **empty** set
     * means no tools at all, which is different from no preference.
     * @return the subset worth sending, in [available]'s original order so prompt ordering stays
     * stable across turns that select the same groups.
     */
    fun select(message: String, available: List<Tool>, forcedToolNames: Set<String>? = null): List<Tool> {
        // A /command names the tools outright, so no ranking is needed. See SlashCommand.
        if (forcedToolNames != null) return available.filter { it.name in forcedToolNames }

        val tokens = message.lowercase().split(Regex("[^a-z']+")).filter { it.isNotBlank() }.toSet()
        val isPersonal = personalMarkers.any { it in tokens }

        val ranked = retriever.rank(message, available)
            .map { scored ->
                val boosted = if (isPersonal && scored.group in ToolGroups.PERSONAL) {
                    scored.score + PERSONAL_BOOST
                } else {
                    scored.score
                }
                scored.group to boosted
            }
            .filterNot { (group, _) -> group in ToolGroups.ALWAYS_OFFERED }
            .sortedByDescending { (_, score) -> score }

        val topScore = ranked.firstOrNull()?.second ?: 0.0
        val cutoff = maxOf(ABSOLUTE_FLOOR, topScore * RELATIVE_CUTOFF)
        val selected = ranked
            .filter { (_, score) -> score >= cutoff }
            .take(MAX_GROUPS)
            .map { (group, _) -> group }
            .toSet() + ToolGroups.ALWAYS_OFFERED

        return available.filter { ToolGroups.groupOf(it.name) in selected }
    }
}
