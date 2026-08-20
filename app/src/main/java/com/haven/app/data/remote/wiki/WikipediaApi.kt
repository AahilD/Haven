package com.haven.app.data.remote.wiki

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Wikipedia's public action API — free, no key, no quota, no signup.
 *
 * `generator=search` + `prop=extracts` gets matching articles *and* their intro text in a single
 * round trip, which matters on-device where every extra HTTP call is felt. `exintro` limits the
 * extract to the lead section and `explaintext` strips the HTML that would otherwise be noise the
 * model has to read past.
 *
 * Wikipedia asks API clients to send a descriptive User-Agent; that's set on the OkHttp client.
 */
interface WikipediaApi {
    @GET("w/api.php?action=query&format=json&prop=extracts&exintro=1&explaintext=1&generator=search")
    suspend fun search(
        @Query("gsrsearch") query: String,
        @Query("gsrlimit") limit: Int = 3
    ): WikipediaResponse
}

data class WikipediaResponse(
    val query: Query? = null
) {
    data class Query(
        // Keyed by page id, so the shape is a map rather than a list.
        val pages: Map<String, Page>? = null
    )

    data class Page(
        val title: String? = null,
        val extract: String? = null,
        /**
         * Wikipedia's search rank for this result.
         *
         * Essential, not incidental: `pages` is a JSON object keyed by page id, so iterating its
         * values yields *page-id* order, which is arbitrary. Ignoring this field is why a search
         * for "mango" surfaced the disambiguation page and the clothing retailer while the actual
         * fruit article — ranked first — was shuffled out of the top three.
         */
        val index: Int? = null
    )
}
