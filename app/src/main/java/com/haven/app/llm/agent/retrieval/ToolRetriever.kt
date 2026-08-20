package com.haven.app.llm.agent.retrieval

import com.haven.app.llm.Tool

/**
 * Scores every tool group against a message so the caller can send only the relevant ones.
 *
 * This is a seam, and deliberately so. The implementation today is lexical ([LexicalToolRetriever]);
 * the intended successor embeds the group's text once and the query per message, then ranks by
 * cosine similarity — which is the only way to match a paraphrase sharing no words with the
 * description. Swapping one for the other should touch nothing but the construction of
 * [ToolRelevance]'s retriever, so keep this interface free of anything lexical.
 *
 * Scores are **not** normalised and are only meaningful relative to each other within one call.
 * [ToolRelevance] therefore cuts on a fraction of the top score plus an absolute floor, rather than
 * on a tuned constant that would mean something different for every implementation.
 */
interface ToolRetriever {

    /**
     * @param available every tool the registry could offer, already filtered for configuration.
     * @return one entry per group present in [available], highest score first. Groups that score
     * zero are included — deciding what's too weak is the caller's policy, not the ranker's.
     */
    fun rank(query: String, available: List<Tool>): List<ScoredGroup>
}

data class ScoredGroup(val group: String, val score: Double, val tools: List<Tool>)
