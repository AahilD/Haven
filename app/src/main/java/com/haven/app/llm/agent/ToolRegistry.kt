package com.haven.app.llm.agent

import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import com.haven.app.llm.ToolResult
import com.haven.app.llm.tools.CalendarTools
import com.haven.app.llm.tools.DeviceTools
import com.haven.app.llm.tools.GhostMemoryTools
import com.haven.app.llm.tools.NewsTools
import com.haven.app.llm.tools.TaskTools
import com.haven.app.llm.tools.WebSearchTools
import com.haven.app.llm.tools.WikiTools
import com.haven.app.util.KeystoreHelper
import com.haven.app.util.Keys
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ToolRegistry @Inject constructor(
    private val keystore: KeystoreHelper,
    private val calendarTools: CalendarTools,
    private val taskTools: TaskTools,
    private val newsTools: NewsTools,
    private val deviceTools: DeviceTools,
    private val ghostMemoryTools: GhostMemoryTools,
    private val webSearchTools: WebSearchTools,
    private val wikiTools: WikiTools
) {
    private val handlers: Map<String, suspend (String, String) -> String> = buildMap {
        CalendarTools.tools.forEach { put(it.name) { _, args -> calendarTools.handle(it.name, args) } }
        TaskTools.tools.forEach { put(it.name) { _, args -> taskTools.handle(it.name, args) } }
        NewsTools.tools.forEach { put(it.name) { _, args -> newsTools.handle(it.name, args) } }
        DeviceTools.tools.forEach { put(it.name) { _, args -> deviceTools.handle(it.name, args) } }
        GhostMemoryTools.tools.forEach { put(it.name) { _, args -> ghostMemoryTools.handle(it.name, args) } }
        WebSearchTools.tools.forEach { put(it.name) { _, args -> webSearchTools.handle(it.name, args) } }
        WikiTools.tools.forEach { put(it.name) { _, args -> wikiTools.handle(it.name, args) } }
    }

    /**
     * Web search is only advertised when it's actually usable. Prompt wording alone didn't stop
     * Gemma reaching for it on things it plainly knows — "what is the capital of Canada" burned
     * 142s on a doomed search round-trip before falling back to "Ottawa", versus 26s for a direct
     * answer. A tool the model can't see is a tool it can't misuse, and there's no value in
     * offering one whose credentials are missing anyway.
     */
    private val webSearchConfigured: Boolean
        get() = !keystore.get(Keys.BRAVE_SEARCH_API_KEY).isNullOrBlank()

    val allTools: List<Tool> get() = CalendarTools.tools + TaskTools.tools + NewsTools.tools + DeviceTools.tools +
        GhostMemoryTools.tools + WikiTools.tools +
        (if (webSearchConfigured) WebSearchTools.tools else emptyList())

    suspend fun execute(call: ToolCall): ToolResult {
        val handler = handlers[call.functionName]
        val result = if (handler != null) {
            // A throwing tool must not kill the whole turn. Without this, one bad argument from the
            // model (a missing required key -> JSONException, an unparseable date -> ParseException)
            // or a transient Google API failure propagates all the way out to a generic
            // "Sorry, something went wrong" and the user loses the turn. Handing the error back as
            // the tool's result instead lets the model see what went wrong and retry or explain.
            try {
                handler(call.functionName, call.arguments)
            } catch (cancellation: CancellationException) {
                // Cancellation is not a tool failure. Caught as an Exception below it would be
                // handed back to the model as a tool result, and the agent loop would carry on
                // making inference calls for a turn the user already stopped.
                throw cancellation
            } catch (e: Exception) {
                JSONObject().put("error", "${call.functionName} failed: ${e.message ?: e::class.java.simpleName}").toString()
            }
        } else {
            """{"error":"unknown tool: ${call.functionName}"}"""
        }
        return ToolResult(toolCallId = call.id, result = result)
    }
}
