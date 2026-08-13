package com.haven.app.data.remote.news

import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.data.model.NewsArticle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NewsRepository @Inject constructor(
    private val parser: RssFeedParser,
    private val topicsDao: NewsTopicsDao
) {
    companion object {
        val DEFAULT_FEEDS = listOf(
            "https://feeds.bbci.co.uk/news/rss.xml",
            "https://feeds.reuters.com/reuters/topNews"
        )
    }

    // Expose topics so DashboardViewModel can react to topic changes
    fun getTopicsFlow(): Flow<List<NewsTopicEntity>> = topicsDao.getAll()

    fun getNewsFlow(): Flow<Result<List<NewsArticle>>> = flow {
        try {
            val topics = topicsDao.getAll().first()
            val articles = if (topics.isNotEmpty()) {
                topics.flatMap { topic ->
                    runCatching { parser.fetchFeed(parser.googleNewsUrl(topic.query)) }
                        .getOrDefault(emptyList())
                }
            } else {
                DEFAULT_FEEDS.flatMap { url ->
                    runCatching { parser.fetchFeed(url) }.getOrDefault(emptyList())
                }
            }
            emit(Result.success(articles.sortedByDescending { it.publishedAt }))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }
}
