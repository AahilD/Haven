package com.haven.app

import com.haven.app.data.model.CalendarEvent
import com.haven.app.data.model.DailyForecast
import com.haven.app.data.model.NewsArticle
import com.haven.app.data.model.Stock
import com.haven.app.data.model.Task
import com.haven.app.data.model.Weather
import com.haven.app.data.remote.google.TaskListInfo
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.Citation
import com.haven.app.ui.theme.ThemeChoice
import java.util.Calendar
import java.util.Date

/**
 * Made-up data for README screenshots and screen recordings, so nothing personal ends up in them.
 *
 * Debug builds only. Turn it on from adb:
 *   adb shell am start -n com.haven.app/.MainActivity --ez demo true [--es demo_theme light|dark]
 *
 * While it's on, the dashboard shows the data below instead of calling any service, edits to tasks
 * and events do nothing, Ghost doesn't load its model, and a question in the chat gets a scripted
 * answer streamed in like a real one. Nothing is written to Google, and the theme override doesn't
 * touch the saved setting. It lasts until the app process ends.
 */
object DemoMode {
    @Volatile var enabled = false
        private set
    @Volatile var theme: ThemeChoice? = null
        private set

    fun start(demo: Boolean, themeName: String?) {
        if (!BuildConfig.DEBUG || !demo) return
        enabled = true
        theme = when (themeName) {
            "light" -> ThemeChoice.LIGHT
            "dark" -> ThemeChoice.DARK
            else -> null
        }
    }

    private fun day(offset: Int, hour: Int = 0, minute: Int = 0): Date =
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, offset)
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time

    /** Days until the coming Saturday (0 if today is Saturday). */
    private fun untilSaturday(): Int =
        (Calendar.SATURDAY - Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 7) % 7

    fun weather() = Weather(
        temperature = -4.0, feelsLike = -9.0, tempMin = -8.0, tempMax = -1.0,
        description = "light snow", iconCode = "13d", cityName = "Calgary",
        humidity = 78, windSpeed = 4.2,
        forecast = listOf(
            Triple(-8.0, -1.0, "13d"), Triple(-6.0, 2.0, "02d"), Triple(-3.0, 4.0, "01d"),
            Triple(-5.0, 1.0, "03d"), Triple(-9.0, -3.0, "13d"), Triple(-7.0, 0.0, "04d"),
            Triple(-4.0, 3.0, "01d"),
        ).mapIndexed { i, (lo, hi, icon) -> DailyForecast(day(i), lo, hi, icon, "") }
    )

    fun events(): List<CalendarEvent> {
        val sat = untilSaturday()
        fun ev(id: String, title: String, d: Int, h: Int, m: Int, hours: Int, where: String? = null) =
            CalendarEvent(id, title, null, day(d, h, m), day(d, h + hours, m), where, "Personal")
        return listOf(
            ev("d1", "Climbing gym", 0, 18, 30, 2, "Bouldering gym"),
            ev("d2", "Swim (masters)", 1, 6, 30, 1, "Leisure centre"),
            ev("d3", "Coffee with Sam", 2, 10, 0, 1),
            ev("d4", "Snowboarding: Sunshine", sat, 8, 0, 8, "Sunshine Village"),
            ev("d5", "Long run, Bow River", sat + 1, 9, 0, 2),
            ev("d6", "Dentist", sat + 3, 14, 0, 1),
        )
    }

    val taskLists = listOf(
        TaskListInfo("@default", "My Tasks"),
        TaskListInfo("demo-trips", "Trips"),
        TaskListInfo("demo-groceries", "Groceries"),
    )

    fun tasks(listId: String): List<Task> = when (listId) {
        "demo-trips" -> listOf("Book Lake O'Hara bus", "Check the avalanche forecast", "Pack the stove")
        "demo-groceries" -> listOf("Oats", "Coffee beans", "Bananas", "Trail mix")
        else -> listOf("Wax snowboard", "Renew the park pass", "Order bike tubes", "Back up photos")
    }.mapIndexed { i, title ->
        Task("demo-$listId-$i", title, null, if (i == 0) day(1) else null, false, listId)
    }

    val stocks = listOf(
        Stock("AAPL", "Apple", 238.41, 2.15, 0.91),
        Stock("NVDA", "NVIDIA", 182.07, -1.64, -0.89),
        Stock("SHOP", "Shopify", 151.30, 3.92, 2.66),
        Stock("MSFT", "Microsoft", 497.88, 0.73, 0.15),
    )

    /** Invented headlines from invented sources, so none of it reads as real news. */
    fun news(): List<NewsArticle> = listOf(
        "Fresh snow sets up a strong start to the season" to "Mountain Weekly",
        "How small on-device AI models are getting good enough to use" to "Tech Digest",
        "Five winter hikes that stay open after the first snowfall" to "Trail Notes",
        "A beginner's guide to triathlon training through the winter" to "Endurance Daily",
    ).mapIndexed { i, (title, source) ->
        NewsArticle(title, null, "https://example.com/haven-demo/$i", source, day(0, 9 - i))
    }

    /** The conversation the chat opens on. */
    fun conversation(): List<ChatMessage> = listOf(
        ChatMessage(role = "user", content = "What's on this weekend?"),
        ChatMessage(
            role = "assistant",
            content = "Saturday you're **snowboarding at Sunshine** from 8 AM, and Sunday morning is a " +
                "**long run along the Bow River** at 9. Nothing else is booked.",
            providerName = "Ghost", durationMs = 4_200, source = "Calendar"
        ),
        ChatMessage(role = "user", content = "Remind me to wax my board"),
        ChatMessage(
            role = "assistant",
            content = "Done, **Wax snowboard** is on My Tasks for tomorrow.",
            providerName = "Ghost", durationMs = 3_100, source = "Tasks"
        ),
    )

    /** What Ghost "answers" to any question asked in demo mode. */
    val scriptedReply = ChatMessage(
        role = "assistant",
        content = "Lake O'Hara is in Yoho National Park, about 11 km up a road closed to private " +
            "cars. Most people take the Parks Canada bus, which you book ahead, or walk the road. " +
            "The lake sits at about 2,000 m, with trails up to Lake Oesa and the Opabin Plateau.",
        providerName = "Ghost", durationMs = 6_800, source = "Wiki",
        citations = listOf(
            Citation("Lake O'Hara", "https://en.wikipedia.org/wiki/Lake_O%27Hara", null, Citation.Kind.WIKI)
        )
    )
}
