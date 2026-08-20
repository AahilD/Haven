package com.haven.app.llm.tools

import android.util.Log
import com.haven.app.data.remote.websearch.WebSearchApi
import com.haven.app.llm.Tool
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import javax.inject.Inject

/**
 * Real web search — unlike the old search_web Intent tool (removed; on-device Ghost kept opening
 * a browser instead of answering), this actually fetches results and hands them back to the model
 * to read and answer from, the same shape as Claude's own web-search tool.
 */
class WebSearchTools @Inject constructor(
    private val api: WebSearchApi
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "web_search",
                description = "Search the web and get back real results (title, snippet, link) to read and answer from. " +
                    "Only for things that change over time or that you genuinely don't know: recent events, prices, " +
                    "today's news, specific current facts. Do NOT use it for general knowledge you already have " +
                    "(capital cities, arithmetic, definitions, history) — answer those directly and instantly. " +
                    "When you do search, answer in your own words from the results rather than pasting them.",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "query" to mapOf("type" to "string", "description" to "Search query")
                    ),
                    "required" to listOf("query")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "web_search" -> {
            val args = JSONObject(argumentsJson)
            try {
                val response = api.search(args.getString("query"))
                val results = JSONArray()
                response.web?.results.orEmpty().take(5).forEach { item ->
                    results.put(
                        JSONObject()
                            .put("title", item.title.orEmpty().stripHtml())
                            .put("snippet", item.description.orEmpty().stripHtml())
                            .put("link", item.url.orEmpty())
                    )
                }
                if (results.length() == 0) {
                    JSONObject().put("results", results)
                        .put("note", "No results found. Answer from your own knowledge if you can.")
                        .toString()
                } else {
                    JSONObject().put("results", results).toString()
                }
            } catch (cancellation: CancellationException) {
                throw cancellation   // a stopped turn is not a search failure
            } catch (e: Exception) {
                val detail = if (e is HttpException) e.response()?.errorBody()?.string() ?: e.message() else e.message
                Log.e("WebSearchTools", "web_search failed: $detail", e)
                // Tells the model what to do next, not just that something broke. The previous
                // wording ("ask the user to check the API key") made it abandon the question
                // entirely — "what is the capital of Canada" came back as a config complaint
                // instead of "Ottawa", after an 87-second round trip.
                JSONObject().put(
                    "error",
                    "Web search is unavailable ($detail). Answer from your own knowledge instead, and only mention " +
                        "the search problem if the question genuinely needs up-to-date information you don't have. " +
                        "Do not claim you are searching."
                ).toString()
            }
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }

    /**
     * Brave wraps query matches in `<strong>` tags for UI highlighting — noise the model has to
     * read past, and it showed up verbatim in results like
     * "known professionally as <strong>MKBHD</strong>". Also decodes the handful of entities that
     * actually appear in snippets.
     */
    private fun String.stripHtml(): String =
        replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .trim()
}
