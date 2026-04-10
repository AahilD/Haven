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
    fun getWeatherFlow(units: String = "metric", locationMode: String = "gps", city: String = ""): Flow<Result<Weather>> = flow {
        try {
            val response = if (locationMode == "manual" && city.isNotBlank()) {
                api.getCurrentWeatherByCity(city.trim(), units)
            } else {
                val (lat, lon) = location.getCurrentLocation()
                api.getCurrentWeather(lat, lon, units)
            }
            emit(Result.success(response.toWeather(units)))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    private fun WeatherResponse.toWeather(units: String) = Weather(
        temperature = main.temp,
        feelsLike   = main.feels_like,
        tempMin     = main.temp_min,
        tempMax     = main.temp_max,
        description = weather.firstOrNull()?.description ?: "",
        iconCode    = weather.firstOrNull()?.icon ?: "",
        cityName    = name,
        humidity    = main.humidity,
        windSpeed   = wind.speed,
        units       = units
    )
}
