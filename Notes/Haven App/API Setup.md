# Haven — API Setup

All external services Haven depends on, how to get keys, and where they're used.

---

## Weather — OpenWeatherMap

**Used for:** Weather card  
**Free tier:** 1,000 calls/day (more than enough)

1. Sign up at [openweathermap.org](https://openweathermap.org/api)
2. Go to API Keys → generate a key
3. Use the **Current Weather Data** endpoint:
   ```
   GET https://api.openweathermap.org/data/2.5/weather
     ?lat={lat}&lon={lon}&appid={key}&units=metric
   ```
4. Location fetched via Android `FusedLocationProviderClient`

---

## Stocks — Massive (formerly Polygon.io)

**Used for:** Stocks card  
**Free tier:** Unlimited delayed data (15-min delay), real-time requires paid tier

1. Sign up at [massive.io](https://massive.io)
2. Copy API key from dashboard
3. Key endpoints:
   - Quote: `GET https://api.massive.io/v2/last/trade/{ticker}`
   - Search: `GET https://api.massive.io/v3/reference/tickers?search=apple&apiKey={key}`
   - Daily snapshot: `GET https://api.massive.io/v2/snapshot/locale/us/markets/stocks/tickers/{ticker}?apiKey={key}`

> **Note:** There is no official Google Finance API. Massive (formerly Polygon.io) is a reliable free alternative with generous limits. 15-min delayed quotes are fine for a daily board.

---

## News — RSS Feeds

**Used for:** News card  
**Cost:** Free, no API key, no rate limits

RSS feeds are parsed client-side using the **Rome** library for Android. No sign-up required.

### Topic-based news (user's followed topics)
Google News supports RSS search queries:
```
https://news.google.com/rss/search?q={topic}&hl=en-US&gl=US&ceid=US:en
```
Store followed topics in Room → fetch each topic's RSS on dashboard load.

### General / curated feeds
Hardcode a set of reliable RSS sources as defaults:
| Source | RSS URL |
|---|---|
| BBC News | `https://feeds.bbci.co.uk/news/rss.xml` |
| Reuters | `https://feeds.reuters.com/reuters/topNews` |
| AP News | `https://rsshub.app/apnews/topics/apf-topnews` |
| The Guardian | `https://www.theguardian.com/world/rss` |

### Parsing with Rome
```kotlin
// build.gradle.kts
implementation("com.rometools:rome:2.1.0")

// Usage
val input = URL("https://news.google.com/rss/search?q=technology").openStream()
val feed = SyndFeedInput().build(XmlReader(input))
val articles = feed.entries.map { entry ->
    NewsArticle(
        title       = entry.title,
        description = entry.description?.value,
        url         = entry.link,
        publishedAt = entry.publishedDate
    )
}
```

> User's followed topics stored locally in Room, RSS fetched on dashboard load. Cache results — refresh at most once per hour to avoid hammering feeds.

---

## Google Calendar

**Used for:** Calendar card, Ghost tool use  
**Cost:** Free (Google API quota)

1. Go to [Google Cloud Console](https://console.cloud.google.com)
2. Create a new project → **Haven**
3. Enable **Google Calendar API**
4. Create OAuth 2.0 credentials → Android app
   - Package name: `com.haven.app`
   - SHA-1 fingerprint: run `./gradlew signingReport`
5. OAuth scopes needed:
   - `https://www.googleapis.com/auth/calendar.readonly` — read events
   - `https://www.googleapis.com/auth/calendar.events` — create/delete events

---

## Google Tasks

**Used for:** Tasks card, Ghost tool use  
**Cost:** Free (Google API quota)

1. Same Google Cloud project as Calendar
2. Enable **Google Tasks API**
3. Same OAuth credentials — add scopes:
   - `https://www.googleapis.com/auth/tasks.readonly` — read tasks
   - `https://www.googleapis.com/auth/tasks` — create/complete tasks

---

## LLM — Cloud Providers (user-supplied keys)

Users enter their own API keys in Settings. Haven stores them in Android Keystore.

| Provider | Get Key | Recommended Model |
|---|---|---|
| Gemini | [aistudio.google.com](https://aistudio.google.com) | `gemini-2.0-flash` |
| Claude | [console.anthropic.com](https://console.anthropic.com) | `claude-haiku-4-5` |
| OpenAI | [platform.openai.com](https://platform.openai.com) | `gpt-4o-mini` |

> Recommend cheaper/faster models by default (Flash, Haiku, 4o-mini) — the agent runs frequent short calls. Let users switch to more powerful models in settings.

---

## LLM — Ghost (Local)

**No API key required.**

- Runtime: Google AI Edge SDK (`com.google.mediapipe:tasks-genai`)
- Model: Gemma 4 E2B or E4B (user picks on first launch)
- Model downloaded from Google's servers on first use (~7–9 GB)
- Stored in app's internal storage: `context.filesDir/ghost/`
- See: [[Gemma 4 Local Setup]] for hardware requirements

---

## API Key Storage

Never store keys in `SharedPreferences` as plain text.

```kotlin
// util/KeystoreHelper.kt

object KeystoreHelper {
    private const val KEYSTORE_ALIAS = "haven_keys"

    fun encrypt(context: Context, key: String, value: String) {
        // Use EncryptedSharedPreferences from Jetpack Security
        val prefs = EncryptedSharedPreferences.create(
            context,
            "haven_secure_prefs",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        prefs.edit().putString(key, value).apply()
    }

    fun decrypt(context: Context, key: String): String? {
        // same EncryptedSharedPreferences instance
    }
}
```

Dependency: `androidx.security:security-crypto`

---

## Summary

| Service | Key Source | Free Tier |
|---|---|---|
| OpenWeatherMap | Developer signs up | 1,000/day |
| Massive (formerly Polygon.io) | Developer signs up | Unlimited (15-min delay) |
| RSS Feeds | None required | Unlimited |
| Google Calendar | Google Cloud Console | Free (quota) |
| Google Tasks | Google Cloud Console | Free (quota) |
| Gemini | User supplies | User's quota |
| Claude | User supplies | User's quota |
| OpenAI | User supplies | User's quota |
| Ghost | None (local) | Unlimited |
