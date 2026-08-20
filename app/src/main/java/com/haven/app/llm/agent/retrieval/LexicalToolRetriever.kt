package com.haven.app.llm.agent.retrieval

import com.haven.app.llm.Tool
import kotlin.math.ln

/**
 * Ranks tool groups by BM25 over their names, descriptions and [ToolGroups.aliasesFor] vocabulary.
 *
 * BM25 rather than keyword sets because it scores instead of gating, and because IDF weights words
 * by how distinctive they are within the tool corpus — "event" outweighs "get" or "list" without
 * anyone maintaining a list saying so.
 *
 * It cannot match a paraphrase with no shared vocabulary; that's the embedder's job, see
 * [ToolRetriever]. The alias lists are the stopgap.
 */
class LexicalToolRetriever : ToolRetriever {

    /** Saturation point for repeated terms; the standard BM25 value. */
    private val k1 = 1.2

    /** How much to penalise long documents. Standard value. */
    private val b = 0.75

    /**
     * A verbatim multi-word alias is stronger evidence than the sum of its words — "know about me"
     * means the memory group, while all three words are individually stopwords. Added outright so
     * document length can't dilute it. Sized to outrank the strongest incidental single-term hit
     * measured (1.96), which is what lets [ToolRelevance]'s floor sit between the two.
     */
    private val phraseBonus = 3.0

    private class Index(
        val signature: String,
        val docs: List<Doc>,
        val averageLength: Double,
        val documentFrequency: Map<String, Int>
    )

    private class Doc(
        val group: String,
        val tools: List<Tool>,
        val termCounts: Map<String, Int>,
        val length: Int,
        val phrases: List<String>
    )

    /**
     * Keyed by group membership, not identity — `Tool` instances are recreated on every
     * `ToolRegistry.allTools` read.
     *
     * `@Volatile` and no lock: two coroutines can race here, and the worst outcome is both building
     * an identical index. An index is immutable once published, so no reader sees a half-built one.
     */
    @Volatile
    private var cached: Index? = null

    override fun rank(query: String, available: List<Tool>): List<ScoredGroup> {
        val index = indexFor(available)
        val normalisedQuery = normalise(query)
        val queryTerms = tokenise(normalisedQuery)

        return index.docs
            .map { doc ->
                var score = 0.0
                for (term in queryTerms.distinct()) {
                    val termFrequency = doc.termCounts[term] ?: continue
                    val documentFrequency = index.documentFrequency[term] ?: continue
                    val idf = ln(
                        1.0 + (index.docs.size - documentFrequency + 0.5) / (documentFrequency + 0.5)
                    )
                    val lengthNorm = 1 - b + b * (doc.length / index.averageLength)
                    score += idf * (termFrequency * (k1 + 1)) / (termFrequency + k1 * lengthNorm)
                }
                score += doc.phrases.count { normalisedQuery.contains(it) } * phraseBonus
                ScoredGroup(doc.group, score, doc.tools)
            }
            .sortedByDescending { it.score }
    }

    private fun indexFor(available: List<Tool>): Index {
        val groups = ToolGroups.groupsOf(available)
        val signature = groups.keys.sorted().joinToString(",")
        cached?.takeIf { it.signature == signature }?.let { return it }

        val docs = groups.map { (group, tools) ->
            val aliases = ToolGroups.aliasesFor(group)
            val text = buildString {
                tools.forEach { append(it.name.replace('_', ' ')).append(' ').append(it.description).append(' ') }
                aliases.forEach { append(it).append(' ') }
            }
            val terms = tokenise(normalise(text))
            Doc(
                group = group,
                tools = tools,
                termCounts = terms.groupingBy { it }.eachCount(),
                length = terms.size,
                phrases = aliases.filter { it.contains(' ') }.map { normalise(it) }
            )
        }

        val documentFrequency = buildMap {
            docs.forEach { doc -> doc.termCounts.keys.forEach { merge(it, 1, Int::plus) } }
        }

        return Index(
            signature = signature,
            docs = docs,
            // Guarded: an empty tool list would otherwise divide by zero in the length norm.
            averageLength = docs.map { it.length }.average().takeIf { it.isFinite() } ?: 1.0,
            documentFrequency = documentFrequency
        ).also { cached = it }
    }

    /**
     * Function words, removed from query and documents before scoring.
     *
     * IDF should make this unnecessary, but that argument needs a corpus and there is one document
     * per tool group. At six, a word in two of them scores a *high* idf — "what is the capital of
     * Peru" ranked news top because "what" appears in one alias phrase and nowhere else.
     */
    private val stopwords = setOf(
        "the", "a", "an", "and", "or", "but", "if", "of", "to", "in", "on", "at", "for", "with",
        "about", "from", "by", "as", "into", "over", "than", "then",
        "is", "are", "was", "were", "be", "been", "being", "am", "do", "doe", "did", "done",
        "have", "ha", "had", "having", "can", "could", "will", "would", "should", "may", "might",
        "what", "which", "who", "whom", "whose", "when", "where", "why", "how",
        "i", "me", "my", "mine", "you", "your", "it", "its", "we", "u", "they", "them", "their",
        "this", "that", "these", "those", "there", "here",
        "some", "any", "all", "no", "not", "only", "just", "more", "most", "other", "new",
        "get", "give", "want", "need", "know", "tell", "show", "make", "use", "please", "hey"
    )

    private fun normalise(text: String) = text.lowercase()

    /** Plural folding only. Real stemming would collapse distinctions the groups depend on. */
    private fun tokenise(text: String): List<String> =
        text.split(Regex("[^a-z0-9']+"))
            .filter { it.length > 1 }
            .map { word ->
                when {
                    word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
                    word.endsWith("ss") -> word
                    word.endsWith("s") && word.length > 3 -> word.dropLast(1)
                    else -> word
                }
            }
            .filterNot { it in stopwords }
}
