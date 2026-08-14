package com.haven.app.llm.agent

import com.haven.app.llm.Tool
import com.haven.app.llm.ToolCall
import com.haven.app.llm.ToolResult
import com.haven.app.llm.tools.CalendarTools
import com.haven.app.llm.tools.DeviceTools
import com.haven.app.llm.tools.GhostMemoryTools
import com.haven.app.llm.tools.NewsTools
import com.haven.app.llm.tools.TaskTools
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ToolRegistry @Inject constructor(
    private val calendarTools: CalendarTools,
    private val taskTools: TaskTools,
    private val newsTools: NewsTools,
    private val deviceTools: DeviceTools,
    private val ghostMemoryTools: GhostMemoryTools
) {
    private val handlers: Map<String, suspend (String, String) -> String> = buildMap {
        CalendarTools.tools.forEach { put(it.name) { _, args -> calendarTools.handle(it.name, args) } }
        TaskTools.tools.forEach { put(it.name) { _, args -> taskTools.handle(it.name, args) } }
        NewsTools.tools.forEach { put(it.name) { _, args -> newsTools.handle(it.name, args) } }
        DeviceTools.tools.forEach { put(it.name) { _, args -> deviceTools.handle(it.name, args) } }
        GhostMemoryTools.tools.forEach { put(it.name) { _, args -> ghostMemoryTools.handle(it.name, args) } }
    }

    val allTools: List<Tool> get() = CalendarTools.tools + TaskTools.tools + NewsTools.tools + DeviceTools.tools + GhostMemoryTools.tools

    suspend fun execute(call: ToolCall): ToolResult {
        val handler = handlers[call.functionName]
        val result = if (handler != null) {
            handler(call.functionName, call.arguments)
        } else {
            """{"error":"unknown tool: ${call.functionName}"}"""
        }
        return ToolResult(toolCallId = call.id, result = result)
    }
}
