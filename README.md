# Haven

My phone's home screen. Weather, news, stocks, my calendar and to-do list in one place, plus an assistant called Ghost that runs entirely on the phone.

<p align="center">
  <img src="docs/screenshots/dashboard.png" width="240" alt="Haven dashboard: weather, this week's calendar and tasks">
  <img src="docs/screenshots/dashboard-more.png" width="240" alt="Further down the dashboard: news and stocks">
  <img src="docs/screenshots/chat.png" width="240" alt="Chatting with Ghost">
</p>

<p align="center">
  <img src="docs/demo.gif" width="300" alt="Asking Ghost a question and watching the answer stream in">
</p>

*Screenshots use a demo mode with made-up data.*

## What it does

- **Dashboard**: weather, this week's calendar, Google Tasks, news from the topics I follow, and stocks. Cards can be resized and dragged around.
- **Ghost**: an assistant that runs on the phone, with no server in between. It uses Google's Gemma 4 (the small E2B model) through LiteRT-LM. It can read and add calendar events and tasks, search the web and Wikipedia, follow news topics, open apps, set alarms and timers, control music, and remember things you tell it. Answers stream in and show where they came from. Gemini and Claude can be switched in with your own API keys.
- **Themes**: light, dark, follow the system, or Material You.

It's a personal project and still a work in progress. It's built for my Pixel 8 and hasn't been tested much elsewhere.

## How Ghost works

The model is a few gigabytes and gets downloaded inside the app on first use (Wi-Fi only). After that, everything runs on the phone.

Small models get worse the more tools they're shown, so Ghost doesn't see all 23 at once. The tools are grouped (calendar, tasks, news and so on), each message is matched against the groups with BM25, and only the closest groups are passed to the model. Starting a message with `/calendar`, `/task`, `/search`, `/wiki`, `/news`, `/device`, `/remember` or `/model` picks the tools directly.

The agent loop is plain Kotlin (`llm/agent/HavenAgent.kt`): send the conversation, run any tool the model asks for, send the result back, repeat until it answers. Gemini and Claude use the same loop.

## Built with

Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, Retrofit and OkHttp, LiteRT-LM, Google Calendar and Tasks APIs, OpenWeatherMap, Massive (formerly Polygon) for stocks, Brave Search, Wikipedia, and Rome for RSS.

## Running it

Needs Android Studio and a phone on Android 12 or newer (arm64).

1. Add your keys to `local.properties` (it's gitignored):
   ```
   WEATHER_API_KEY=your-openweathermap-key
   STOCKS_API_KEY=your-massive-key
   ```
2. For calendar and tasks, make a Google Cloud project, turn on the Calendar API and Tasks API, and add an Android OAuth client for `com.haven.app` with the SHA-1 from `./gradlew signingReport`. Haven asks for these scopes:
   ```
   https://www.googleapis.com/auth/calendar.readonly
   https://www.googleapis.com/auth/calendar.events
   https://www.googleapis.com/auth/tasks
   ```
3. Build and run. Ghost's model downloads from Settings.

Web search (Brave), Gemini and Claude keys go in Settings and are stored encrypted on the phone.

### Demo mode

Debug builds have a demo mode with made-up data, used for the screenshots above. It doesn't call any service or change your saved settings:

```bash
adb shell am start -n com.haven.app/.MainActivity --ez demo true --es demo_theme dark
```

## Licence

MIT
