package com.haven.app.data.remote.google

import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.util.DateTime
import com.google.api.services.tasks.Tasks
import com.google.api.services.tasks.model.Task
import com.haven.app.data.model.Task as HavenTask
import com.haven.app.util.GoogleAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.haven.app.util.fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

// ThreadLocal — SimpleDateFormat isn't thread-safe, and this repository is a @Singleton whose
// methods all run on the Dispatchers.IO pool from several places at once (dashboard card refresh,
// chat tool handlers, the notification quick-reply receiver). Sharing one instance across those
// corrupts parsed/formatted dates or throws. Same fix already applied in CalendarTools.
private val rfc3339 = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}

const val DEFAULT_LIST = "@default"

data class TaskListInfo(val id: String, val title: String)

@Singleton
class TasksRepository @Inject constructor(
    private val service: Tasks,
    private val credential: GoogleAccountCredential,
    private val authManager: GoogleAuthManager
) {

    private fun prepare(): Boolean {
        val account = authManager.getSignedInAccount() ?: return false
        credential.selectedAccount = account.account
        return true
    }

    /** The user's task lists ("groups" in the Tasks UI), id to title. */
    suspend fun getTaskLists(): List<TaskListInfo> = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext emptyList()
        service.tasklists().list().execute().items.orEmpty().map {
            TaskListInfo(id = it.id.orEmpty(), title = it.title ?: "(Untitled)")
        }
    }

    suspend fun getTasks(listId: String = DEFAULT_LIST): List<HavenTask> = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext emptyList()
        service.tasks().list(listId)
            .setShowCompleted(false)
            .execute()
            .items
            .orEmpty()
            .map { it.toHavenTask(listId) }
    }

    suspend fun createTask(task: HavenTask) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val gTask = Task()
        gTask.title = task.title
        gTask.notes = task.notes
        if (task.due != null) gTask.due = rfc3339.fmt.format(task.due)
        service.tasks().insert(task.taskListId.ifBlank { DEFAULT_LIST }, gTask).execute()
    }

    suspend fun updateTask(task: HavenTask) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val listId = task.taskListId.ifBlank { DEFAULT_LIST }
        val existing = service.tasks().get(listId, task.id).execute()
        existing.title = task.title
        existing.notes = task.notes
        existing.due = task.due?.let { rfc3339.fmt.format(it) }
        existing.status = if (task.completed) "completed" else "needsAction"
        // Google keeps a stale completion timestamp otherwise, which makes a re-opened task
        // immediately look completed again on the next fetch.
        if (!task.completed) existing.completed = null
        service.tasks().update(listId, task.id, existing).execute()
    }

    /** Re-opens a completed task — the inverse of [completeTask], needed for an undoable checkbox. */
    suspend fun uncompleteTask(taskId: String, taskListId: String) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val listId = taskListId.ifBlank { DEFAULT_LIST }
        val existing = service.tasks().get(listId, taskId).execute()
        existing.status = "needsAction"
        existing.completed = null
        service.tasks().update(listId, taskId, existing).execute()
    }

    suspend fun completeTask(taskId: String, taskListId: String) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val patch = Task()
        patch.status = "completed"
        service.tasks().patch(taskListId, taskId, patch).execute()
    }

    suspend fun deleteTask(taskId: String, taskListId: String) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        service.tasks().delete(taskListId, taskId).execute()
    }

    private fun Task.toHavenTask(listId: String): HavenTask {
        val dueDate = due?.let {
            try { rfc3339.fmt.parse(it) } catch (e: Exception) { null }
        }
        return HavenTask(
            id         = id.orEmpty(),
            title      = title ?: "(No title)",
            notes      = notes,
            due        = dueDate,
            completed  = status == "completed",
            taskListId = listId
        )
    }
}
