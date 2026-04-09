package com.haven.app.data.remote.google

import com.haven.app.data.model.CalendarEvent
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarRepository @Inject constructor() {
    // Google Calendar API via google-api-services-calendar
    // Requires OAuth 2.0 — scopes: calendar.readonly, calendar.events

    suspend fun getTodayEvents(): List<CalendarEvent> {
        TODO("Implement Google Calendar API call")
    }

    suspend fun createEvent(event: CalendarEvent) {
        TODO("Implement event creation")
    }

    suspend fun deleteEvent(eventId: String) {
        TODO("Implement event deletion")
    }
}
