package com.haven.app.util

object ApiConstants {
    const val WEATHER_BASE_URL = "https://api.openweathermap.org/data/2.5/"
    const val STOCKS_BASE_URL  = "https://api.polygon.io/"
    const val CLAUDE_BASE_URL  = "https://api.anthropic.com/"
    const val GEMINI_BASE_URL  = "https://generativelanguage.googleapis.com/"
    const val BRAVE_SEARCH_BASE_URL = "https://api.search.brave.com/"
    const val WIKIPEDIA_BASE_URL    = "https://en.wikipedia.org/"

    // Public, unauthenticated — Google's official litert-community org. ~2.6GB.
    const val GHOST_MODEL_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
}

object Keys {
    const val GEMINI  = "gemini_api_key"
    const val CLAUDE  = "claude_api_key"
    const val OPENAI  = "openai_api_key"
    const val BRAVE_SEARCH_API_KEY = "brave_search_api_key"
}
