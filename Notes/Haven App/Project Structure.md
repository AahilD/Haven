# Haven — Project Structure

**App name:** Haven  
**Local LLM:** Ghost (Gemma 4 via Google AI Edge SDK)  
**Language:** Kotlin  
**UI:** Jetpack Compose  
**Min SDK:** 31 (Android 12)  
**Target SDK:** 35

---

## Package Structure

```
com.haven.app
│
├── data/
│   ├── local/
│   │   ├── db/                        # Room database
│   │   │   ├── HavenDatabase.kt
│   │   │   ├── dao/
│   │   │   │   ├── StocksDao.kt       # User's saved stocks
│   │   │   │   └── NewsTopicsDao.kt   # User's followed topics
│   │   │   └── entity/
│   │   │       ├── StockEntity.kt
│   │   │       └── NewsTopicEntity.kt
│   │   └── prefs/
│   │       └── HavenPreferences.kt    # Settings (theme, LLM choice, API keys)
│   │
│   ├── remote/
│   │   ├── weather/
│   │   │   ├── WeatherApi.kt          # OpenWeatherMap
│   │   │   └── WeatherRepository.kt
│   │   ├── stocks/
│   │   │   ├── StocksApi.kt           # Massive (formerly Polygon.io)
│   │   │   └── StocksRepository.kt
│   │   ├── news/
│   │   │   ├── RssFeedParser.kt       # RSS feeds via Rome library
│   │   │   └── NewsRepository.kt
│   │   └── google/
│   │       ├── CalendarRepository.kt  # Google Calendar API
│   │       └── TasksRepository.kt     # Google Tasks API
│   │
│   └── model/
│       ├── Weather.kt
│       ├── Stock.kt
│       ├── NewsArticle.kt
│       ├── CalendarEvent.kt
│       └── Task.kt
│
├── llm/
│   ├── LLMProvider.kt                 # Common interface
│   ├── LLMResponse.kt                 # Unified response model
│   ├── Tool.kt                        # Internal tool/function definition
│   ├── ToolResult.kt
│   │
│   ├── providers/
│   │   ├── GhostProvider.kt           # Local — Gemma 4 via AI Edge SDK
│   │   ├── GeminiProvider.kt          # Cloud — Google Gemini
│   │   ├── ClaudeProvider.kt          # Cloud — Anthropic Claude
│   │   └── OpenAIProvider.kt          # Cloud — OpenAI GPT
│   │
│   ├── tools/                         # Tool definitions + handlers
│   │   ├── CalendarTools.kt           # read_events, create_event, delete_event
│   │   ├── TaskTools.kt               # list_tasks, create_task, complete_task
│   │   ├── StocksTools.kt             # add_stock, remove_stock
│   │   └── NewsTools.kt               # follow_topic, unfollow_topic
│   │
│   └── agent/
│       ├── HavenAgent.kt              # Agentic loop — routes tool calls
│       └── ToolRegistry.kt            # Registers all available tools
│
├── ui/
│   ├── MainActivity.kt
│   ├── theme/
│   │   ├── Theme.kt
│   │   ├── Color.kt
│   │   └── Type.kt
│   │
│   ├── dashboard/
│   │   ├── DashboardScreen.kt         # Main board — composes all cards
│   │   └── DashboardViewModel.kt
│   │
│   ├── cards/                         # Each board section as a Compose card
│   │   ├── WeatherCard.kt
│   │   ├── StocksCard.kt
│   │   ├── NewsCard.kt
│   │   ├── CalendarCard.kt
│   │   └── TasksCard.kt
│   │
│   ├── chat/
│   │   ├── ChatScreen.kt              # Ghost / LLM chat interface
│   │   └── ChatViewModel.kt
│   │
│   └── settings/
│       ├── SettingsScreen.kt
│       └── SettingsViewModel.kt       # LLM picker, API keys, preferences
│
├── di/
│   ├── AppModule.kt                   # Hilt dependency injection
│   ├── LLMModule.kt                   # Provides active LLMProvider
│   ├── NetworkModule.kt               # Retrofit, OkHttp
│   └── DatabaseModule.kt
│
└── util/
    ├── LocationHelper.kt              # For local weather
    └── KeystoreHelper.kt              # Secure API key storage
```

---

## Key Dependencies

```kotlin
// build.gradle.kts (app)

// UI
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.material3:material3")
implementation("androidx.navigation:navigation-compose")

// Architecture
implementation("androidx.lifecycle:lifecycle-viewmodel-compose")
implementation("com.google.dagger:hilt-android")

// Local DB
implementation("androidx.room:room-runtime")
implementation("androidx.room:room-ktx")

// Networking
implementation("com.squareup.retrofit2:retrofit")
implementation("com.squareup.okhttp3:okhttp")
implementation("com.squareup.moshi:moshi-kotlin")

// RSS parsing (News card)
implementation("com.rometools:rome:2.1.0")

// Local LLM (Ghost)
implementation("com.google.mediapipe:tasks-genai")

// Cloud LLM
implementation("com.google.ai.client.generativeai:generativeai") // Gemini
// Claude + OpenAI via Retrofit (no official Android SDK)

// Google APIs
implementation("com.google.api-client:google-api-client-android")
implementation("com.google.apis:google-api-services-calendar")
implementation("com.google.apis:google-api-services-tasks")
implementation("com.google.android.gms:play-services-auth")     // OAuth
```

---

## LLM Provider Interface

```kotlin
interface LLMProvider {
    val name: String                   // "Ghost", "Gemini", "Claude", "GPT-4o"
    val isLocal: Boolean
    val supportsToolUse: Boolean

    suspend fun chat(
        messages: List<Message>,
        tools: List<Tool> = emptyList()
    ): LLMResponse
}
```

---

## Settings — LLM Options

| Option | Provider class | Requires |
|---|---|---|
| Ghost (on-device) | `GhostProvider` | 8GB+ RAM, ~7GB storage |
| Gemini Flash / Pro | `GeminiProvider` | Gemini API key |
| Claude Haiku / Sonnet | `ClaudeProvider` | Anthropic API key |
| GPT-4o / GPT-4o mini | `OpenAIProvider` | OpenAI API key |

---

## Notes

- API keys stored in Android Keystore via `KeystoreHelper`, never in SharedPreferences plain text
- Ghost model downloaded on first launch with a progress screen, not bundled in APK
- All LLM tool calls route through `HavenAgent` — provider-agnostic
- Google OAuth scopes needed: `calendar.readonly`, `calendar.events`, `tasks`
