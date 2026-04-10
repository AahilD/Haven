package com.haven.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.StocksDao
import com.haven.app.data.local.db.entity.StockEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.data.model.NewsArticle
import com.haven.app.data.model.Weather
import com.haven.app.data.remote.news.NewsRepository
import com.haven.app.data.remote.weather.WeatherRepository
import com.haven.app.ui.cards.CardSize
import com.haven.app.ui.cards.CardType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val weather: Weather) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

sealed interface NewsUiState {
    data object Loading : NewsUiState
    data class Success(val articles: List<NewsArticle>) : NewsUiState
    data class Error(val message: String) : NewsUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val prefs: HavenPreferences,
    private val weatherRepository: WeatherRepository,
    private val newsRepository: NewsRepository,
    private val stocksDao: StocksDao
) : ViewModel() {

    // ── Weather ───────────────────────────────────────────────────────────────

    private val _weatherState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val weatherState: StateFlow<WeatherUiState> = _weatherState.asStateFlow()

    fun loadWeather() {
        viewModelScope.launch {
            _weatherState.value = WeatherUiState.Loading
            val units        = prefs.weatherUnitsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "metric").value
            val locationMode = prefs.weatherLocationModeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "gps").value
            val city         = prefs.weatherCityFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "").value
            weatherRepository.getWeatherFlow(units, locationMode, city).collect { result ->
                _weatherState.value = result.fold(
                    onSuccess = { WeatherUiState.Success(it) },
                    onFailure = { WeatherUiState.Error(it.message ?: "Failed to load weather") }
                )
            }
        }
    }

    // ── News — reloads when topics change, single fetch on startup ───────────────

    private val _newsState = MutableStateFlow<NewsUiState>(NewsUiState.Loading)
    val newsState: StateFlow<NewsUiState> = _newsState.asStateFlow()

    init {
        // Watch topics — skip the first emission to avoid double-fetch,
        // then reload whenever the list actually changes
        viewModelScope.launch {
            newsRepository.getTopicsFlow()
                .drop(1)
                .collect { loadNews() }
        }
        loadNews()
    }

    fun loadNews() {
        viewModelScope.launch {
            _newsState.value = NewsUiState.Loading
            newsRepository.getNewsFlow().collect { result ->
                _newsState.value = result.fold(
                    onSuccess = { NewsUiState.Success(it) },
                    onFailure = { NewsUiState.Error(it.message ?: "Failed to load news") }
                )
            }
        }
    }

    // ── Stocks ────────────────────────────────────────────────────────────────

    val stocks: StateFlow<List<StockEntity>> = stocksDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ── Weather prefs (exposed so DashboardScreen can react to changes) ──────

    val weatherUnits: StateFlow<String> = prefs.weatherUnitsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "metric")

    val weatherLocationMode: StateFlow<String> = prefs.weatherLocationModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "gps")

    val weatherCity: StateFlow<String> = prefs.weatherCityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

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
