package com.haven.app.llm.tools

import com.haven.app.data.local.RefreshBus
import com.haven.app.data.local.RefreshTarget
import com.haven.app.data.model.Task
import com.haven.app.data.remote.google.TasksRepository
import com.haven.app.llm.Tool
import org.json.JSONArray
import org.json.JSONObject
import com.haven.app.util.fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

// ThreadLocal — see CalendarTools.kt for why (SimpleDateFormat isn't thread-safe).
//
// UTC is deliberate, not copy-paste. Google Tasks' `due` is date-only — the API discards the time
// portion and hands the date back as midnight UTC. TasksRepository already parses it as UTC, so
// formatting it here in the device's local zone shifted every due date a day earlier for anyone
// west of UTC (a task due Aug 17 came back to the model as Aug 16 in Calgary). Both ends of the
// round-trip have to agree on UTC for the date to survive it.
private val dateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
}

class TaskTools @Inject constructor(
    private val repository: TasksRepository,
    private val refreshBus: RefreshBus
) {
    companion object {
        private const val DEFAULT_LIST = "@default"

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
                        "task_id" to mapOf("type" to "string", "description" to "The id of the task, from list_tasks"),
                        "task_list_id" to mapOf("type" to "string", "description" to "Optional — defaults to the user's default list")
                    ),
                    "required" to listOf("task_id")
                )
            ),
            Tool(
                name = "delete_task",
                description = "Delete a task",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "task_id" to mapOf("type" to "string", "description" to "The id of the task, from list_tasks"),
                        "task_list_id" to mapOf("type" to "string", "description" to "Optional — defaults to the user's default list")
                    ),
                    "required" to listOf("task_id")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "list_tasks" -> repository.getTasks().toResultJson()
        "create_task" -> {
            val args = JSONObject(argumentsJson)
            val dueRaw = args.optString("due", "").ifBlank { null }
            val due = dueRaw?.let { parseDue(it) }
            if (dueRaw != null && due == null) {
                JSONObject().put("error", "Could not parse due date '$dueRaw'. Use yyyy-MM-dd, e.g. 2026-08-17.").toString()
            } else {
                repository.createTask(
                    Task(
                        id = "",
                        title = args.getString("title"),
                        notes = args.optString("notes", "").ifBlank { null },
                        due = due,
                        completed = false,
                        taskListId = DEFAULT_LIST
                    )
                )
                refreshBus.notify(RefreshTarget.TASKS)
                JSONObject().put("status", "created").toString()
            }
        }
        "complete_task" -> {
            val args = JSONObject(argumentsJson)
            repository.completeTask(args.getString("task_id"), args.optListId())
            refreshBus.notify(RefreshTarget.TASKS)
            JSONObject().put("status", "completed").toString()
        }
        "delete_task" -> {
            val args = JSONObject(argumentsJson)
            repository.deleteTask(args.getString("task_id"), args.optListId())
            refreshBus.notify(RefreshTarget.TASKS)
            JSONObject().put("status", "deleted").toString()
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }

    /** Null instead of throwing, so a bad date from the model becomes a retryable tool error. */
    private fun parseDue(raw: String): Date? =
        try { dateFormat.fmt.parse(raw) } catch (e: java.text.ParseException) { null }

    /**
     * Every read/write in [TasksRepository] is hardcoded to the default list, so requiring the model
     * to echo a `task_list_id` back only created a way for it to omit or invent one and blow up the
     * turn. Treated as optional with the real default.
     */
    private fun JSONObject.optListId(): String =
        optString("task_list_id", "").ifBlank { DEFAULT_LIST }

    private fun List<Task>.toResultJson(): String {
        val tasks = JSONArray()
        forEach { t ->
            tasks.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("notes", t.notes ?: JSONObject.NULL)
                    .put("due", t.due?.let { dateFormat.fmt.format(it) } ?: JSONObject.NULL)
                    .put("completed", t.completed)
                    .put("task_list_id", t.taskListId)
            )
        }
        return JSONObject().put("tasks", tasks).toString()
    }
}
