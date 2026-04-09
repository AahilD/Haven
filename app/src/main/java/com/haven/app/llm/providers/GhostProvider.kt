package com.haven.app.llm.providers

import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.LLMResponse
import com.haven.app.llm.Tool

// Local on-device LLM — Gemma 4 via Google AI Edge SDK (MediaPipe)
class GhostProvider : LLMProvider {
    override val name = "Ghost"
    override val isLocal = true
    override val supportsToolUse = true

    override suspend fun chat(messages: List<ChatMessage>, tools: List<Tool>): LLMResponse {
        TODO("Implement Gemma 4 inference via MediaPipe tasks-genai")
    }
}
