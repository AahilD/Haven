package com.haven.app.data.remote.news

import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.model.NewsArticle
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NewsRepository @Inject constructor(
    private val parser: RssFeedParser,
    private val topicsDao: NewsTopicsDao
) {
    suspend fun fetchAllTopics(): List<NewsArticle> {
        val topics = topicsDao.getAll().first()
        return topics.flatMap { topic ->
            parser.fetchFeed(parser.googleNewsUrl(topic.query))
        }
    }

    suspend fun fetchFeed(url: String): List<NewsArticle> = parser.fetchFeed(url)
}
