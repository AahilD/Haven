package com.haven.app.data.model

import java.util.Date

data class Weather(
    val temperature: Double,
    val feelsLike: Double,
    val tempMin: Double,
    val tempMax: Double,
    val description: String,
    val iconCode: String,
    val cityName: String,
    val humidity: Int,
    val windSpeed: Double,
    val units: String = "metric",  // "metric" = °C, "imperial" = °F
    val forecast: List<DailyForecast> = emptyList()
) {
    val tempUnit: String get() = if (units == "imperial") "°F" else "°C"
    val speedUnit: String get() = if (units == "imperial") "mph" else "m/s"
}

data class DailyForecast(
    val date: Date,
    val tempMin: Double,
    val tempMax: Double,
    val iconCode: String,
    val description: String
)
