package com.haven.app.llm

import org.json.JSONArray
import org.json.JSONObject

/**
 * A source Ghost actually consulted to produce an answer.
 *
 * Search and Wikipedia results already carry a title, a link and a snippet — the model reads them
 * and then they're discarded, leaving the user a paragraph of prose with no way to see where any of
 * it came from or to follow up. Keeping them turns an unverifiable wall of text into something with
 * visible provenance.
 */
data class Citation(
    val title: String,
    val url: String?,
    val snippet: String?,
    val kind: Kind
) {
    enum class Kind { WEB, WIKI }

    companion object {
        /** Parses whatever a tool handed back; unknown shapes yield nothing rather than throwing. */
        fun fromToolResult(toolName: String, resultJson: String): List<Citation> = runCatching {
            val root = JSONObject(resultJson)
            when (toolName) {
                "web_search" -> root.optJSONArray("results").toList { item ->
                    Citation(
                        title = item.optString("title").ifBlank { return@toList null },
                        url = item.optString("link").ifBlank { null },
                        snippet = item.optString("snippet").ifBlank { null },
                        kind = Kind.WEB
                    )
                }
                "wikipedia_lookup" -> root.optJSONArray("articles").toList { item ->
                    val title = item.optString("title").ifBlank { return@toList null }
                    Citation(
                        title = title,
                        // The API returns extracts, not URLs; Wikipedia titles map to a stable path.
                        url = "https://en.wikipedia.org/wiki/${title.replace(' ', '_')}",
                        snippet = item.optString("summary").ifBlank { null }?.take(200),
                        kind = Kind.WIKI
                    )
                }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())

        fun toJson(citations: List<Citation>): String? {
            if (citations.isEmpty()) return null
            val array = JSONArray()
            citations.forEach {
                array.put(
                    JSONObject()
                        .put("title", it.title)
                        .put("url", it.url ?: JSONObject.NULL)
                        .put("snippet", it.snippet ?: JSONObject.NULL)
                        .put("kind", it.kind.name)
                )
            }
            return array.toString()
        }

        fun fromJson(json: String?): List<Citation> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                JSONArray(json).toList { item ->
                    Citation(
                        title = item.optString("title").ifBlank { return@toList null },
                        url = item.optString("url").ifBlank { null },
                        snippet = item.optString("snippet").ifBlank { null },
                        kind = runCatching { Kind.valueOf(item.optString("kind")) }.getOrDefault(Kind.WEB)
                    )
                }
            }.getOrDefault(emptyList())
        }

        private inline fun JSONArray?.toList(build: (JSONObject) -> Citation?): List<Citation> {
            if (this == null) return emptyList()
            return (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(build) }
        }
    }
}
