package com.haven.app.llm.agent

import com.haven.app.llm.Tool
import com.haven.app.llm.agent.retrieval.LexicalToolRetriever
import com.haven.app.llm.agent.retrieval.ToolGroups
import com.haven.app.llm.agent.retrieval.ToolRetriever

/**
 * Picks which tool groups are worth sending for a given message.
 *
 * Every tool declaration is serialised into the prompt, so shipping all 23 costs ~2,300 tokens of
 * prefill on *every* message. Worse, the selected set is part of GhostProvider's cached prefix, so
 * a set that changes between turns throws the KV cache away — a ~29s rebuild against a ~1.3s hit.
 * Sending few tools, and sending the *same* few, is the single biggest speed lever available.
 *
 * ## Why this stopped being keyword matching
 *
 * The original version held a hand-written keyword set per group and offered the group if any word
 * hit. That failed the way any gate fails: a missing word meant the tool was never offered, so
 * Ghost told the user it couldn't browse the web while holding an unused `wikipedia_lookup`. Both
 * recorded misses — "wikipedia" and "web" — were words sitting in the tool's own description, which
 * the matcher never looked at.
 *
 * It also doesn't survive v3. Six more domains (Gmail, Drive, Photos, Contacts, Music, Messages)
 * plausibly means 60+ tools, and hand-maintaining a disjoint keyword list per group is exactly the
 * work that gets skipped and then silently rots.
 *
 * So selection is now **ranked, not gated**: a [ToolRetriever] scores every group, and the cut is
 * made once over all of them. Nothing has to be predicted in advance; a group that would previously
 * have missed by one word now merely scores lower than the one that fits better.
 *
 * ## The policy
 *
 * The failure modes stay asymmetric — a wrongly included group costs prefill, a wrongly excluded
 * one makes Ghost deny a capability it has — so every knob here errs wide:
 *
 * - [ToolGroups.ALWAYS_OFFERED] bypasses ranking entirely.
 * - The cut is a **fraction of the top score**, not an absolute constant, because scores aren't
 *   normalised and won't mean the same thing once the retriever is swapped for an embedder.
 * - [ABSOLUTE_FLOOR] keeps a message that matched nothing from dragging in whichever group happened
 *   to score least badly. It's the fast path: general questions send two tools, not fourteen.
 * - Groups are all-or-nothing; see [ToolGroups].
 */
object ToolRelevance {

    /** Keep a group scoring at least this fraction of the best one. Wide on purpose. */
    private const val RELATIVE_CUTOFF = 0.35

    /**
     * Below this, treat a score as noise.
     *
     * Set from measured scores rather than picked. Across a spread of real phrasings, genuine
     * matches score 3.0–9.2 and unrelated questions score 0; the only things in between are
     * incidental single-word collisions — the device group at 1.96 on "tell me about the latest
     * pixel phones" ("phone" appears in call_number's description), the calendar group at 1.13 on
     * "what's the difference between rust and go". 2.5 sits in that gap with margin on both sides.
     *
     * It is also what makes the fast path fast: a general-knowledge question clears nothing and
     * sends two tools instead of twenty-three.
     */
    private const val ABSOLUTE_FLOOR = 2.5

    /**
     * A ceiling on how much prefill one message can buy, regardless of score. Three groups is
     * roughly the widest request that has ever turned out to be genuine ("what's on today and
     * remind me to call mum").
     */
    private const val MAX_GROUPS = 3

    /**
     * First-person phrasing nudges the groups about the user's own life, as insurance against
     * vocabulary the ranker doesn't know.
     *
     * Deliberately far smaller than [ABSOLUTE_FLOOR], which is the whole design: on its own it can
     * never pull a group in, so "I want to know about the a6700" doesn't drag in twelve personal
     * tools the way the old hard include did. It only rescues a group that already half-matched.
     */
    private const val PERSONAL_BOOST = 0.8

    /**
     * "me" is deliberately absent despite being first-person: "tell me", "show me" and "give me"
     * are ordinary phrasing for general questions, and including it dragged the whole personal tool
     * set into "tell me about the latest pixel phones". Possessives and "I" are the forms that
     * actually correlate with a question about the user's own data.
     */
    private val personalMarkers = setOf("my", "mine", "i", "i'm", "im", "i've")

    private val retriever: ToolRetriever = LexicalToolRetriever()

    /**
     * @param available every tool the registry could offer, already filtered for configuration.
     * @param forcedToolNames set by a leading /command; null means rank normally. An **empty** set
     * means the user explicitly asked for no tools, which is different from no preference.
     * @return the subset worth sending, in [available]'s original order so the prompt's tool
     * ordering stays stable across turns that select the same groups.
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
