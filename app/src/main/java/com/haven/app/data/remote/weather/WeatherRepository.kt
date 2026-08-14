package com.haven.app.data.remote.weather

import com.haven.app.data.model.DailyForecast
import com.haven.app.data.model.Weather
import com.haven.app.util.LocationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WeatherRepository @Inject constructor(
    private val api: WeatherApi,
    private val location: LocationHelper
) {
    fun getWeatherFlow(units: String = "metric", locationMode: String = "gps", city: String = ""): Flow<Result<Weather>> = flow {
        try {
            val manual = locationMode == "manual" && city.isNotBlank()
            val coords = if (manual) null else location.getCurrentLocation()

            val response = if (manual) {
                api.getCurrentWeatherByCity(city.trim(), units)
            } else {
                api.getCurrentWeather(coords!!.first, coords.second, units)
            }

            // Forecast is best-effort: a failure here shouldn't blank out current conditions, which
            // are the card's primary content at every size.
            val forecast = runCatching {
                val raw = if (manual) {
                    api.getForecastByCity(city.trim(), units)
                } else {
                    api.getForecast(coords!!.first, coords.second, units)
                }
                raw.toDailyForecast()
            }.getOrDefault(emptyList())

            emit(Result.success(response.toWeather(units).copy(forecast = forecast)))
        } catch (e: Exception) {
            emit(Result.failure(e))
        }
    }

    /**
     * Collapses the 3-hourly slots into one entry per calendar day (device-local, since that's the
     * day boundary the user actually experiences), taking the true min/max across each day and the
     * icon from the slot nearest midday so the summary reflects daytime rather than 3am.
     */
    private fun ForecastResponse.toDailyForecast(): List<DailyForecast> {
        val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return list
            .groupBy { dayFormat.format(Date(it.dt * 1000)) }
            .entries
            .sortedBy { it.key }
            .mapNotNull { (_, slots) ->
                if (slots.isEmpty()) return@mapNotNull null
                val midday = slots.minByOrNull { slot ->
                    val cal = java.util.Calendar.getInstance().apply { time = Date(slot.dt * 1000) }
                    kotlin.math.abs(cal.get(java.util.Calendar.HOUR_OF_DAY) - 12)
                } ?: slots.first()
                DailyForecast(
                    date = Date(slots.first().dt * 1000),
                    tempMin = slots.minOf { it.main.temp_min },
                    tempMax = slots.maxOf { it.main.temp_max },
                    iconCode = midday.weather.firstOrNull()?.icon ?: "",
                    description = midday.weather.firstOrNull()?.description ?: ""
                )
            }
            .take(5)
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
