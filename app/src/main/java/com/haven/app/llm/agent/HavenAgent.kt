package com.haven.app.llm.agent

import com.haven.app.llm.LLMProvider

// Agentic loop — sends messages to the active LLMProvider,
// detects tool calls in responses, routes them to ToolRegistry,
// and feeds results back until the model returns a final text response.
class HavenAgent(private val provider: LLMProvider)
