package com.haven.app.data.remote.weather

import com.haven.app.data.model.Weather
import com.haven.app.util.LocationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WeatherRepository @Inject constructor(
    private val api: WeatherApi,
    private val location: LocationHelper
) {
    fun getWeatherFlow(): Flow<Result<Weather>> = flow {
        try {
            val (lat, lon) = location.getCurrentLocation()
            val response = api.getCurrentWeather(lat, lon)
            emit(Result.success(response.toWeather()))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    private fun WeatherResponse.toWeather() = Weather(
        temperature = main.temp,
        feelsLike   = main.feels_like,
        tempMin     = main.temp_min,
        tempMax     = main.temp_max,
        description = weather.firstOrNull()?.description ?: "",
        iconCode    = weather.firstOrNull()?.icon ?: "",
        cityName    = name,
        humidity    = main.humidity,
        windSpeed   = wind.speed
    )
}
