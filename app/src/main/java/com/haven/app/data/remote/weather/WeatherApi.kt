package com.haven.app.data.remote.weather

import retrofit2.http.GET
import retrofit2.http.Query

interface WeatherApi {
    @GET("weather")
    suspend fun getCurrentWeather(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("units") units: String = "metric"
    ): WeatherResponse

    @GET("weather")
    suspend fun getCurrentWeatherByCity(
        @Query("q") city: String,
        @Query("units") units: String = "metric"
    ): WeatherResponse

    // 5 day / 3 hour forecast — the free-tier forecast endpoint. Returns 3-hourly slots which the
    // repository groups into days; there is no free daily endpoint on this plan.
    @GET("forecast")
    suspend fun getForecast(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("units") units: String = "metric"
    ): ForecastResponse

    @GET("forecast")
    suspend fun getForecastByCity(
        @Query("q") city: String,
        @Query("units") units: String = "metric"
    ): ForecastResponse
}

data class ForecastResponse(
    val list: List<Slot>
) {
    data class Slot(
        val dt: Long,                        // unix seconds, UTC
        val main: Main,
        val weather: List<WeatherResponse.WeatherCondition>
    ) {
        data class Main(val temp: Double, val temp_min: Double, val temp_max: Double)
    }
}

data class WeatherResponse(
    val name: String,
    val main: Main,
    val weather: List<WeatherCondition>,
    val wind: Wind
) {
    data class Main(
        val temp: Double,
        val feels_like: Double,
        val temp_min: Double,
        val temp_max: Double,
        val humidity: Int
    )
    data class WeatherCondition(val description: String, val icon: String)
    data class Wind(val speed: Double)
}
