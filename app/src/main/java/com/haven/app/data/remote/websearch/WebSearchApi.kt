package com.haven.app.data.remote.websearch

import retrofit2.http.GET
import retrofit2.http.Query

interface WebSearchApi {
    @GET("customsearch/v1")
    suspend fun search(
        @Query("q") query: String,
        @Query("num") num: Int = 5
    ): WebSearchResponse
}

data class WebSearchResponse(
    val items: List<Item>? = null
) {
    data class Item(
        val title: String,
        val snippet: String,
        val link: String
    )
}
