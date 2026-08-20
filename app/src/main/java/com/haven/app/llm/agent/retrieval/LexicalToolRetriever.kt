package com.haven.app.llm.agent.retrieval

import com.haven.app.llm.Tool
import kotlin.math.ln

/**
 * Ranks tool groups by BM25 over their names, descriptions and [ToolGroups.aliasesFor] vocabulary.
 *
 * BM25 rather than the keyword sets it replaces, for two reasons that both bite at v3's tool count:
 *
 * **It scores instead of gating.** A keyword list answers yes/no, so one missing word means a tool
 * is never offered and Ghost claims it can't do something it can — the recorded failures were
 * "wikipedia" and "web". A ranked list degrades instead: a partial match still scores, and the cut
 * is made once, over everything, rather than independently per group.
 *
 * **It weights words by how distinctive they are.** IDF is computed over the tool corpus itself, so
 * "event" — which appears in one group — outweighs "get", "the" or "list", which appear in most of
 * them. That's the part hand-written keyword lists can't do and the part that decays as the corpus
 * grows: at 23 tools a stopword list would nearly do; at 60+ the discrimination has to be learned
 * from the corpus.
 *
 * What it still can't do is match a paraphrase with no shared vocabulary. That's the embedder's job
 * — see [ToolRetriever]. The [ToolGroups] alias lists are the stopgap, and the honest reason they
 * exist.
 */
class LexicalToolRetriever : ToolRetriever {

    /** Saturation point for repeated terms; the standard BM25 value. */
    private val k1 = 1.2

    /** How much to penalise long documents. Standard value. */
    private val b = 0.75

    /**
     * A verbatim multi-word alias is much stronger evidence than the sum of its words — "know about
     * me" means the memory group, while "know", "about" and "me" individually mean nothing (all
     * three are stopwords). Added outright rather than folded into the term counts so it can't be
     * diluted by document length.
     *
     * Sized against measurement, not taste: a phrase hit has to outrank the strongest *incidental*
     * single-term hit observed, which was the device group scoring 1.96 on "tell me about the latest
     * pixel phones" via "phone" in call_number's description. At 3.0 a phrase clears that with room,
     * which is what lets [ToolRelevance]'s floor sit between the two.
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
     * Rebuilding is cheap, but the set of tools only changes when the Brave key is added or removed,
     * so the index is kept until it does. Keyed by group membership rather than by identity: `Tool`
     * instances are recreated on every `ToolRegistry.allTools` read.
     *
     * `@Volatile` for visibility, and no lock beyond that: selection runs off whichever coroutine is
     * starting a turn, so two can race here, and the worst outcome is both building an identical
     * index and one of them winning. An index is immutable once published, so a reader either sees
     * the old one or the new one, never a half-built one.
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
     * Function words, removed from both the query and the documents before scoring.
     *
     * IDF is supposed to make this unnecessary — a word in every document weighs nothing — but that
     * argument needs a corpus, and there are only as many documents here as there are tool groups.
     * At six, a word appearing in two of them scores a *high* idf, so "what is the capital of Peru"
     * ranked the news group top: "what" occurs in the alias phrase "what am i following" and in
     * nowhere else. The list is small and closed on purpose — these are words that can never
     * distinguish one tool group from another in any language the app speaks.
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

    /**
     * Plural folding only. Real stemming would collapse "meeting" into "meet" and with it the
     * distinction between the calendar group and the device group's "meet"-ish verbs; the endings
     * that actually cost matches here are plurals ("tasks", "events", "memories").
     */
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
