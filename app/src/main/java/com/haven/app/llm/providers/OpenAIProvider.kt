package com.haven.app.llm.providers

import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.LLMResponse
import com.haven.app.llm.Tool

class OpenAIProvider(private val apiKey: String) : LLMProvider {
    override val name = "GPT-4o"
    override val isLocal = false
    override val supportsToolUse = true

    override suspend fun chat(messages: List<ChatMessage>, tools: List<Tool>): LLMResponse {
        TODO("Implement via Retrofit against OpenAI API")
    }
}
