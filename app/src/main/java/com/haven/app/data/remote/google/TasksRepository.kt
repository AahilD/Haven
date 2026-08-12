package com.haven.app.data.remote.google

import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.util.DateTime
import com.google.api.services.tasks.Tasks
import com.google.api.services.tasks.model.Task
import com.haven.app.data.model.Task as HavenTask
import com.haven.app.util.GoogleAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasksRepository @Inject constructor(
    private val service: Tasks,
    private val credential: GoogleAccountCredential,
    private val authManager: GoogleAuthManager
) {
    private val rfc3339 = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private fun prepare(): Boolean {
        val account = authManager.getSignedInAccount() ?: return false
        credential.selectedAccount = account.account
        return true
    }

    suspend fun getTasks(): List<HavenTask> = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext emptyList()
        service.tasks().list("@default")
            .setShowCompleted(false)
            .execute()
            .items
            .orEmpty()
            .map { it.toHavenTask("@default") }
    }

    suspend fun createTask(task: HavenTask) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val gTask = Task()
        gTask.title = task.title
        gTask.notes = task.notes
        if (task.due != null) gTask.due = rfc3339.format(task.due)
        service.tasks().insert("@default", gTask).execute()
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
            try { rfc3339.parse(it) } catch (e: Exception) { null }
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
