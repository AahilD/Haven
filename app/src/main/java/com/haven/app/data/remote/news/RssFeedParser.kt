package com.haven.app.data.remote.news

import com.haven.app.data.model.NewsArticle
import com.rometools.rome.io.SyndFeedInput
import com.rometools.rome.io.XmlReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RssFeedParser @Inject constructor() {

    suspend fun fetchFeed(url: String): List<NewsArticle> = withContext(Dispatchers.IO) {
        val feed = SyndFeedInput().build(XmlReader(URL(url)))
        feed.entries.map { entry ->
            NewsArticle(
                title       = entry.title ?: "",
                description = entry.description?.value,
                url         = entry.link ?: "",
                source      = feed.title,
                publishedAt = entry.publishedDate
            )
        }
    }

    fun googleNewsUrl(topic: String): String =
        "https://news.google.com/rss/search?q=${topic.replace(" ", "+")}&hl=en-US&gl=US&ceid=US:en"
}
