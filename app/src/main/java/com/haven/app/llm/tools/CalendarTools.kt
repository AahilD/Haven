package com.haven.app.llm.tools

import com.haven.app.data.local.RefreshBus
import com.haven.app.data.local.RefreshTarget
import com.haven.app.data.model.CalendarEvent
import com.haven.app.data.remote.google.CalendarRepository
import com.haven.app.llm.Tool
import org.json.JSONArray
import org.json.JSONObject
import com.haven.app.util.fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

// ThreadLocal — SimpleDateFormat isn't thread-safe and this app's coroutine dispatchers can
// invoke tool handlers concurrently from different conversations (e.g. two conversations running at once).
private val isoFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US) }

class CalendarTools @Inject constructor(
    private val repository: CalendarRepository,
    private val refreshBus: RefreshBus
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "get_today_events",
                description = "Get the user's calendar events for today",
                parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
            ),
            Tool(
                name = "get_month_events",
                description = "Get the user's calendar events for the current month",
                parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
            ),
            Tool(
                name = "create_event",
                description = "Create a new calendar event",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "title" to mapOf("type" to "string", "description" to "Event title"),
                        "start_time" to mapOf("type" to "string", "description" to "ISO 8601 start time, e.g. 2026-08-12T14:00:00"),
                        "end_time" to mapOf("type" to "string", "description" to "ISO 8601 end time, e.g. 2026-08-12T15:00:00"),
                        "description" to mapOf("type" to "string", "description" to "Optional event description"),
                        "location" to mapOf("type" to "string", "description" to "Optional event location")
                    ),
                    "required" to listOf("title", "start_time", "end_time")
                )
            ),
            Tool(
                name = "delete_event",
                description = "Delete a calendar event by its id",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf("event_id" to mapOf("type" to "string", "description" to "The id of the event to delete")),
                    "required" to listOf("event_id")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String = when (functionName) {
        "get_today_events" -> repository.getTodayEvents().toResultJson()
        "get_month_events" -> repository.getMonthEvents().toResultJson()
        "create_event" -> {
            val args = JSONObject(argumentsJson)
            val start = parseDate(args.getString("start_time"))
            val end = parseDate(args.getString("end_time"))
            when {
                start == null || end == null -> JSONObject().put(
                    "error",
                    "Could not parse start_time/end_time. Use ISO 8601 with no timezone suffix, e.g. 2026-08-14T14:00:00"
                ).toString()
                else -> {
                    repository.createEvent(
                        CalendarEvent(
                            id = "",
                            title = args.getString("title"),
                            description = args.optString("description", "").ifBlank { null },
                            startTime = start,
                            endTime = end,
                            location = args.optString("location", "").ifBlank { null },
                            calendarName = null
                        )
                    )
                    refreshBus.notify(RefreshTarget.CALENDAR)
                    JSONObject().put("status", "created").toString()
                }
            }
        }
        "delete_event" -> {
            val args = JSONObject(argumentsJson)
            repository.deleteEvent(args.getString("event_id"))
            refreshBus.notify(RefreshTarget.CALENDAR)
            JSONObject().put("status", "deleted").toString()
        }
        else -> JSONObject().put("error", "unknown tool: $functionName").toString()
    }

    /**
     * Returns null rather than defaulting to "now" on unparseable input. Silently substituting the
     * current time would create a real event in the user's actual calendar at the wrong time —
     * handing the error back to the model instead lets it retry with a corrected format.
     */
    private fun parseDate(iso: String): Date? =
        try { isoFormat.fmt.parse(iso) } catch (e: java.text.ParseException) { null }

    private fun List<CalendarEvent>.toResultJson(): String {
        val events = JSONArray()
        forEach { e ->
            events.put(
                JSONObject()
                    .put("id", e.id)
                    .put("title", e.title)
                    .put("start", isoFormat.fmt.format(e.startTime))
                    .put("end", isoFormat.fmt.format(e.endTime))
                    .put("location", e.location ?: JSONObject.NULL)
            )
        }
        return JSONObject().put("events", events).toString()
    }
}
