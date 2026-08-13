package com.haven.app.llm.tools

import com.haven.app.data.local.RefreshBus
import com.haven.app.data.local.RefreshTarget
import com.haven.app.data.model.Task
import com.haven.app.data.remote.google.TasksRepository
import com.haven.app.llm.Tool
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject

// ThreadLocal — see CalendarTools.kt for why (SimpleDateFormat isn't thread-safe).
private val dateFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

class TaskTools @Inject constructor(
    private val repository: TasksRepository,
    private val refreshBus: RefreshBus
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "list_tasks",
                description = "Get the user's Google Tasks (pending and completed)",
                parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
            ),
            Tool(
                name = "create_task",
                description = "Create a new task",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "title" to mapOf("type" to "string", "description" to "Task title"),
                        "notes" to mapOf("type" to "string", "description" to "Optional notes"),
                        "due" to mapOf("type" to "string", "description" to "Optional due date, format yyyy-MM-dd")
                    ),
                    "required" to listOf("title")
                )
            ),
            Tool(
                name = "complete_task",
                description = "Mark a task as completed",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "task_id" to mapOf("type" to "string", "description" to "The id of the task"),
                        "task_list_id" to mapOf("type" to "string", "description" to "The id of the task's list")
                    ),
                    "required" to listOf("task_id", "task_list_id")
                )
            ),
            Tool(
                name = "delete_task",
                description = "Delete a task",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "task_id" to mapOf("type" to "string", "description" to "The id of the task"),
                        "task_list_id" to mapOf("type" to "string", "description" to "The id of the task's list")
                    ),
                    "required" to listOf("task_id", "task_list_id")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "list_tasks" -> repository.getTasks().toResultJson()
        "create_task" -> {
            val args = JSONObject(argumentsJson)
            repository.createTask(
                Task(
                    id = "",
                    title = args.getString("title"),
                    notes = args.optString("notes", "").ifBlank { null },
                    due = args.optString("due", "").ifBlank { null }?.let { dateFormat.get().parse(it) },
                    completed = false,
                    taskListId = "@default"
                )
            )
            refreshBus.notify(RefreshTarget.TASKS)
            JSONObject().put("status", "created").toString()
        }
        "complete_task" -> {
            val args = JSONObject(argumentsJson)
            repository.completeTask(args.getString("task_id"), args.getString("task_list_id"))
            refreshBus.notify(RefreshTarget.TASKS)
            JSONObject().put("status", "completed").toString()
        }
        "delete_task" -> {
            val args = JSONObject(argumentsJson)
            repository.deleteTask(args.getString("task_id"), args.getString("task_list_id"))
            refreshBus.notify(RefreshTarget.TASKS)
            JSONObject().put("status", "deleted").toString()
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }

    private fun List<Task>.toResultJson(): String {
        val tasks = JSONArray()
        forEach { t ->
            tasks.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("notes", t.notes ?: JSONObject.NULL)
                    .put("due", t.due?.let { dateFormat.get().format(it) } ?: JSONObject.NULL)
                    .put("completed", t.completed)
                    .put("task_list_id", t.taskListId)
            )
        }
        return JSONObject().put("tasks", tasks).toString()
    }
}
