package com.haven.app.data.model

import java.util.Date

data class Task(
    val id: String,
    val title: String,
    val notes: String?,
    val due: Date?,
    val completed: Boolean,
    val taskListId: String
)
