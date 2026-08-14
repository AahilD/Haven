package com.haven.app.data.remote.websearch

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Brave Search API.
 *
 * Replaced Google Custom Search, which returned
 * `403 "This project does not have the access to Custom Search JSON API"` for ~13 hours across a
 * correctly-configured project (API enabled, key scoped to it, billing activated) — reproduced
 * verbatim in a plain browser request, so it was never an app-side problem. Brave authenticates
 * with a single header token and has no project/enablement/billing layer to misconfigure.
 */
interface WebSearchApi {
    @GET("res/v1/web/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("count") count: Int = 5
    ): WebSearchResponse
}

data class WebSearchResponse(
    val web: Web? = null
) {
    data class Web(val results: List<Result>? = null)

    data class Result(
        val title: String? = null,
        val url: String? = null,
        val description: String? = null
    )
}
