# Haven — Features & Roadmap

---

## Core Features (v1.0)

### Dashboard Board
- [ ] Weather card — current conditions, temperature, high/low
- [ ] Stocks card — user's saved tickers with price + daily change
- [ ] News card — headlines from user's followed topics
- [ ] Calendar card — today's events from Google Calendar
- [ ] Tasks card — pending tasks from Google Tasks

### Ghost / LLM Assistant
- [ ] Chat interface accessible from dashboard
- [ ] Tool use — read/write Google Calendar
- [ ] Tool use — read/write Google Tasks
- [ ] Tool use — add/remove stocks from Stocks card
- [ ] Tool use — follow/unfollow news topics
- [ ] Provider picker — Ghost (local), Gemini, Claude, GPT

### Settings
- [ ] Theme selector — Light / Dark / System / Material You
- [ ] LLM provider selector + API key input
- [ ] Ghost model download manager (E2B vs E4B)
- [ ] Default location for weather (or use GPS)

---

## v1.1 Ideas

- [ ] Widget support — weather + tasks on home screen
- [ ] Notification digest — morning summary from LLM
- [ ] Stock alerts — notify when ticker moves X%
- [ ] Calendar quick-add — add event directly from dashboard without opening chat
- [ ] News source filtering — exclude certain domains

## v1.2 Ideas

- [ ] Multiple Google accounts
- [ ] Tablet / foldable layout (two-column dashboard)
- [ ] Ghost model auto-update checker
- [ ] LLM conversation history

---

## Known Constraints

| Constraint | Detail |
|---|---|
| Ghost on older devices | E2B needs ~8GB RAM minimum — show compatibility warning |
| SerpAPI free tier | Only 100 calls/month free — cache news aggressively, refresh max once per hour |
| Google Tasks API | No subtasks support in v1 API |
| Background LLM inference | Android will throttle/kill background LLM — Ghost only runs on-demand |
| No Google Finance API | Using Finnhub instead |
