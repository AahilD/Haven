package com.haven.app.data.model

import java.util.Date

data class CalendarEvent(
    val id: String,
    val title: String,
    val description: String?,
    val startTime: Date,
    val endTime: Date,
    val location: String?,
    val calendarName: String?
)
