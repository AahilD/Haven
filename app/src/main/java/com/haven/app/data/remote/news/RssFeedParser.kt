package com.haven.app.data.remote.news

import com.haven.app.data.model.NewsArticle
import com.rometools.rome.io.SyndFeedInput
import com.rometools.rome.io.XmlReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RssFeedParser @Inject constructor(
    private val okHttp: OkHttpClient
) {
    suspend fun fetchFeed(url: String): List<NewsArticle> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0")
            .build()
        okHttp.newCall(request).execute().use { response ->
            val body = response.body ?: return@withContext emptyList()
            val feed = SyndFeedInput().build(XmlReader(body.byteStream()))
            feed.entries.map { entry ->
                NewsArticle(
                    title       = entry.title ?: "",
                    description = entry.description?.value?.stripHtml(),
                    url         = entry.link ?: "",
                    source      = feed.title,
                    publishedAt = entry.publishedDate
                )
            }
        }
    }

    fun googleNewsUrl(topic: String): String =
        "https://news.google.com/rss/search?q=${topic.replace(" ", "+")}&hl=en-US&gl=US&ceid=US:en"

    private fun String.stripHtml(): String =
        replace(Regex("<[^>]*>"), "").trim()
}
