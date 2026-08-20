package com.haven.app.llm.tools

import android.util.Log
import com.haven.app.data.remote.wiki.WikipediaApi
import com.haven.app.llm.Tool
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

/**
 * Encyclopedic lookup, separate from [WebSearchTools].
 *
 * Worth having alongside Brave rather than instead of it: Wikipedia is free and unmetered, and it
 * returns a written summary rather than search snippets, so for "who/what is X" it gives the model
 * better material and costs nothing against the 2,000/month search quota. Brave stays the tool for
 * anything Wikipedia won't have — prices, today's news, this week's releases.
 */
class WikiTools @Inject constructor(
    private val api: WikipediaApi
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "wikipedia_lookup",
                description = "Look up a person, place, organisation, event, or concept on Wikipedia and get " +
                    "its summary. Prefer this over web_search for encyclopedic subjects that don't change " +
                    "day to day. Use web_search instead for current events, prices, or anything recent.",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "topic" to mapOf("type" to "string", "description" to "The subject to look up, e.g. 'Marques Brownlee'")
                    ),
                    "required" to listOf("topic")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "wikipedia_lookup" -> {
            val args = JSONObject(argumentsJson)
            try {
                // Ask for more than needed so filtering disambiguation pages can't leave us short.
                val response = api.search(args.getString("topic"), limit = 5)
                val articles = JSONArray()
                response.query?.pages?.values.orEmpty()
                    .filter { !it.extract.isNullOrBlank() }
                    // Disambiguation pages are navigation stubs — a list of links with no content
                    // to answer from, and they rank highly for exactly the short, ambiguous topics
                    // the model tends to look up.
                    .filterNot { it.title?.contains("(disambiguation)", ignoreCase = true) == true }
                    // Restore Wikipedia's own relevance ranking (see Page.index).
                    .sortedBy { it.index ?: Int.MAX_VALUE }
                    .take(3)
                    .forEach { page ->
                        articles.put(
                            JSONObject()
                                .put("title", page.title.orEmpty())
                                // Capped: full lead sections run long and every character is
                                // prefilled before the model can answer.
                                .put("summary", page.extract.orEmpty().take(1200))
                        )
                    }
                if (articles.length() == 0) {
                    JSONObject()
                        .put("articles", articles)
                        .put("note", "Nothing on Wikipedia for that. Answer from your own knowledge, or try web_search.")
                        .toString()
                } else {
                    JSONObject().put("articles", articles).toString()
                }
            } catch (cancellation: CancellationException) {
                throw cancellation   // a stopped turn is not a lookup failure
            } catch (e: Exception) {
                Log.e("WikiTools", "wikipedia_lookup failed", e)
                JSONObject().put(
                    "error",
                    "Wikipedia lookup is unavailable (${e.message}). Answer from your own knowledge instead. " +
                        "Do not claim you are looking it up."
                ).toString()
            }
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }
}
