package com.haven.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.data.model.Weather
import com.haven.app.data.remote.weather.WeatherRepository
import com.haven.app.ui.cards.CardSize
import com.haven.app.ui.cards.CardType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val weather: Weather) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val prefs: HavenPreferences,
    private val weatherRepository: WeatherRepository
) : ViewModel() {

    // ── Weather ───────────────────────────────────────────────────────────────

    private val _weatherState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val weatherState: StateFlow<WeatherUiState> = _weatherState.asStateFlow()

    fun loadWeather() {
        viewModelScope.launch {
            _weatherState.value = WeatherUiState.Loading
            weatherRepository.getWeatherFlow().collect { result ->
                _weatherState.value = result.fold(
                    onSuccess = { WeatherUiState.Success(it) },
                    onFailure = { WeatherUiState.Error(it.message ?: "Failed to load weather") }
                )
            }
        }
    }

    // ── Card sizes ────────────────────────────────────────────────────────────

    val weatherCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.WEATHER, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val stocksCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.STOCKS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val newsCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.NEWS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val calendarCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.CALENDAR, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val tasksCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.TASKS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    fun setCardSize(type: CardType, size: CardSize) {
        viewModelScope.launch { prefs.saveCardSize(type, size) }
    }
}
