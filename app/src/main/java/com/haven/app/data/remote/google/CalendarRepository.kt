package com.haven.app.data.remote.google

import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.util.DateTime
import com.google.api.services.calendar.Calendar
import com.google.api.services.calendar.model.Event
import com.google.api.services.calendar.model.EventDateTime
import com.haven.app.data.model.CalendarEvent
import com.haven.app.util.GoogleAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarRepository @Inject constructor(
    private val service: Calendar,
    private val credential: GoogleAccountCredential,
    private val authManager: GoogleAuthManager
) {
    private fun prepare(): Boolean {
        val account = authManager.getSignedInAccount() ?: return false
        credential.selectedAccount = account.account
        return true
    }

    suspend fun getTodayEvents(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext emptyList()
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val startOfDay = cal.timeInMillis
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        val endOfDay = cal.timeInMillis

        service.events().list("primary")
            .setTimeMin(DateTime(startOfDay))
            .setTimeMax(DateTime(endOfDay))
            .setOrderBy("startTime")
            .setSingleEvents(true)
            .execute()
            .items
            .orEmpty()
            .map { it.toCalendarEvent() }
    }

    suspend fun getMonthEvents(): List<CalendarEvent> = getEventsForMonth(0)

    suspend fun getEventsForMonth(monthOffset: Int): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext emptyList()
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.MONTH, monthOffset)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val monthStart = cal.timeInMillis
        cal.add(java.util.Calendar.MONTH, 1)
        val monthEnd = cal.timeInMillis

        service.events().list("primary")
            .setTimeMin(DateTime(monthStart))
            .setTimeMax(DateTime(monthEnd))
            .setOrderBy("startTime")
            .setSingleEvents(true)
            .execute()
            .items
            .orEmpty()
            .map { it.toCalendarEvent() }
    }

    suspend fun createEvent(event: CalendarEvent) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        val gEvent = Event().apply {
            summary = event.title
            description = event.description
            location = event.location
            start = EventDateTime().setDateTime(DateTime(event.startTime))
            end   = EventDateTime().setDateTime(DateTime(event.endTime))
        }
        service.events().insert("primary", gEvent).execute()
    }

    suspend fun updateEvent(event: CalendarEvent) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        // Patch the existing event rather than building a fresh one — a full insert-shaped object
        // would wipe fields Haven doesn't model (attendees, recurrence, reminders, conferencing).
        val existing = service.events().get("primary", event.id).execute()
        existing.summary = event.title
        existing.description = event.description
        existing.location = event.location
        existing.start = EventDateTime().setDateTime(DateTime(event.startTime))
        existing.end   = EventDateTime().setDateTime(DateTime(event.endTime))
        service.events().update("primary", event.id, existing).execute()
    }

    suspend fun deleteEvent(eventId: String) = withContext(Dispatchers.IO) {
        if (!prepare()) return@withContext
        service.events().delete("primary", eventId).execute()
    }

    private fun Event.toCalendarEvent() = CalendarEvent(
        id          = id ?: "",
        title       = summary ?: "(No title)",
        description = description,
        startTime   = Date(start?.dateTime?.value ?: start?.date?.value ?: 0L),
        endTime     = Date(end?.dateTime?.value   ?: end?.date?.value   ?: 0L),
        location    = location,
        calendarName = null
    )
}
