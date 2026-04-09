package com.haven.app.data.remote.weather

import com.haven.app.data.model.Weather
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WeatherRepository @Inject constructor(
    private val api: WeatherApi
) {
    suspend fun getWeather(lat: Double, lon: Double, apiKey: String): Weather {
        val response = api.getCurrentWeather(lat, lon, apiKey)
        return Weather(
            temperature = response.main.temp,
            feelsLike   = response.main.feels_like,
            tempMin     = response.main.temp_min,
            tempMax     = response.main.temp_max,
            description = response.weather.firstOrNull()?.description ?: "",
            iconCode    = response.weather.firstOrNull()?.icon ?: "",
            cityName    = response.name,
            humidity    = response.main.humidity,
            windSpeed   = response.wind.speed
        )
    }
}
