package com.haven.app.data.model

import androidx.compose.runtime.Immutable
import java.util.Date

/**
 * Marked immutable because [forecast] is a `List`, which the Compose compiler must assume could be
 * a mutable implementation. Every Weather here is built once by WeatherRepository from a network
 * response and never touched again, so promising immutability is accurate — and it lets composables
 * taking a Weather compare by value instead of by identity.
 */
@Immutable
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
