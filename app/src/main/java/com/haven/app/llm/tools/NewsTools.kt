package com.haven.app.llm.tools

import com.haven.app.data.local.RefreshBus
import com.haven.app.data.local.RefreshTarget
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.llm.Tool
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

class NewsTools @Inject constructor(
    private val topicsDao: NewsTopicsDao,
    private val refreshBus: RefreshBus
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "follow_topic",
                description = "Follow a news topic so it shows up in the News card",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "query" to mapOf("type" to "string", "description" to "Search query for the topic, e.g. 'artificial intelligence'"),
                        "label" to mapOf("type" to "string", "description" to "Short display name for the topic, e.g. 'AI'")
                    ),
                    "required" to listOf("query", "label")
                )
            ),
            Tool(
                name = "unfollow_topic",
                description = "Stop following a news topic",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "query" to mapOf("type" to "string", "description" to "The topic's search query to unfollow")
                    ),
                    "required" to listOf("query")
                )
            ),
            Tool(
                name = "list_followed_topics",
                description = "Get the list of news topics the user currently follows",
                parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "follow_topic" -> {
            val args = JSONObject(argumentsJson)
            topicsDao.insert(NewsTopicEntity(query = args.getString("query"), label = args.getString("label")))
            refreshBus.notify(RefreshTarget.NEWS)
            JSONObject().put("status", "followed").toString()
        }
        "unfollow_topic" -> {
            val args = JSONObject(argumentsJson)
            topicsDao.deleteByQuery(args.getString("query"))
            refreshBus.notify(RefreshTarget.NEWS)
            JSONObject().put("status", "unfollowed").toString()
        }
        "list_followed_topics" -> {
            val topics = JSONArray()
            topicsDao.getAll().first().forEach { topic ->
                topics.put(JSONObject().put("query", topic.query).put("label", topic.label))
            }
            JSONObject().put("topics", topics).toString()
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }
}
