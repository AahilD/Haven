package com.haven.app.data.remote.google

import com.haven.app.data.model.Task
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasksRepository @Inject constructor() {
    // Google Tasks API via google-api-services-tasks
    // Requires OAuth 2.0 — scopes: tasks.readonly, tasks

    suspend fun getTasks(): List<Task> {
        TODO("Implement Google Tasks API call")
    }

    suspend fun createTask(task: Task) {
        TODO("Implement task creation")
    }

    suspend fun completeTask(taskId: String, taskListId: String) {
        TODO("Implement task completion")
    }
}
