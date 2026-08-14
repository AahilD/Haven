package com.haven.app.llm.tools

import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.entity.GhostMemoryEntity
import com.haven.app.llm.Tool
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

class GhostMemoryTools @Inject constructor(
    private val memoryDao: GhostMemoryDao
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "remember",
                description = "Save a fact, preference, or instruction about the user to remember in every future conversation " +
                    "(e.g. their name, how they want you to talk, things they told you about themselves). " +
                    "Call this whenever the user shares something worth remembering long-term or asks you to remember it.",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "fact" to mapOf("type" to "string", "description" to "The fact or instruction to remember, written concisely in your own words")
                    ),
                    "required" to listOf("fact")
                )
            ),
            Tool(
                name = "list_memories",
                description = "Get everything currently remembered about the user. Prefer search_memories if you're looking " +
                    "for something specific — use this when you need the full picture instead.",
                parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
            ),
            Tool(
                name = "search_memories",
                description = "Search remembered facts/preferences about the user for ones relevant to the current topic. " +
                    "Call this when personal context might change your answer, rather than assuming you know nothing about the user.",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "query" to mapOf("type" to "string", "description" to "Keyword or topic to search remembered facts for")
                    ),
                    "required" to listOf("query")
                )
            ),
            Tool(
                name = "forget",
                description = "Delete a previously remembered fact, e.g. when the user says it's no longer true or asks you to forget it",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "id" to mapOf("type" to "integer", "description" to "The id of the memory to delete, from list_memories")
                    ),
                    "required" to listOf("id")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "remember" -> {
            val args = JSONObject(argumentsJson)
            memoryDao.insert(GhostMemoryEntity(content = args.getString("fact"), createdAt = System.currentTimeMillis()))
            JSONObject().put("status", "remembered").toString()
        }
        "list_memories" -> {
            val memories = JSONArray()
            memoryDao.getAll().first().forEach { memory ->
                memories.put(JSONObject().put("id", memory.id).put("fact", memory.content))
            }
            JSONObject().put("memories", memories).toString()
        }
        "forget" -> {
            val args = JSONObject(argumentsJson)
            memoryDao.deleteById(args.getLong("id"))
            JSONObject().put("status", "forgotten").toString()
        }
        "search_memories" -> {
            val args = JSONObject(argumentsJson)
            val memories = JSONArray()
            memoryDao.search(args.getString("query")).forEach { memory ->
                memories.put(JSONObject().put("id", memory.id).put("fact", memory.content))
            }
            JSONObject().put("memories", memories).toString()
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }
}
