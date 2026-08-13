package com.haven.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.BuildConfig
import com.haven.app.data.local.RefreshBus
import com.haven.app.data.local.RefreshTarget
import com.haven.app.data.local.db.dao.StocksDao
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.data.model.CalendarEvent
import com.haven.app.data.model.NewsArticle
import com.haven.app.data.model.Stock
import com.haven.app.data.model.Task
import com.haven.app.data.model.Weather
import com.haven.app.data.remote.google.CalendarRepository
import com.haven.app.data.remote.google.TasksRepository
import com.haven.app.data.remote.news.NewsRepository
import com.haven.app.data.remote.stocks.StocksRepository
import com.haven.app.data.remote.weather.WeatherRepository
import com.haven.app.ui.cards.CardSize
import com.haven.app.ui.cards.CardType
import com.haven.app.util.GoogleAuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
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

sealed interface CalendarUiState {
    data object NotConnected : CalendarUiState
    data object Loading : CalendarUiState
    data class Success(val events: List<CalendarEvent>) : CalendarUiState
    data class Error(val message: String) : CalendarUiState
}

sealed interface StocksUiState {
    data object Loading : StocksUiState
    data class Success(val stocks: List<Stock>) : StocksUiState
    data class Error(val message: String) : StocksUiState
}

sealed interface TasksUiState {
    data object NotConnected : TasksUiState
    data object Loading : TasksUiState
    data class Success(val tasks: List<Task>) : TasksUiState
    data class Error(val message: String) : TasksUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val prefs: HavenPreferences,
    private val weatherRepository: WeatherRepository,
    private val newsRepository: NewsRepository,
    private val calendarRepository: CalendarRepository,
    private val tasksRepository: TasksRepository,
    private val stocksRepository: StocksRepository,
    private val stocksDao: StocksDao,
    private val googleAuthManager: GoogleAuthManager,
    private val refreshBus: RefreshBus
) : ViewModel() {

    init {
        viewModelScope.launch {
            refreshBus.events.collect { target ->
                when (target) {
                    RefreshTarget.CALENDAR -> loadCalendar()
                    RefreshTarget.TASKS -> loadTasks()
                    RefreshTarget.NEWS -> loadNews()
                }
            }
        }
    }

    // ── Weather ───────────────────────────────────────────────────────────────

    private val _weatherState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val weatherState: StateFlow<WeatherUiState> = _weatherState.asStateFlow()

    fun loadWeather() {
        viewModelScope.launch {
            _weatherState.value = WeatherUiState.Loading
            val units        = prefs.weatherUnitsFlow.first()
            val locationMode = prefs.weatherLocationModeFlow.first()
            val city         = prefs.weatherCityFlow.first()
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

        // React to Google sign-in/sign-out
        viewModelScope.launch {
            prefs.googleAccountEmailFlow.collect { email ->
                if (email != null) {
                    loadCalendar()
                    loadTasks()
                } else {
                    _calendarState.value = CalendarUiState.NotConnected
                    _tasksState.value = TasksUiState.NotConnected
                }
            }
        }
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

    // ── Calendar ──────────────────────────────────────────────────────────────

    private val _calendarState = MutableStateFlow<CalendarUiState>(CalendarUiState.NotConnected)
    val calendarState: StateFlow<CalendarUiState> = _calendarState.asStateFlow()

    fun loadCalendar() {
        if (!googleAuthManager.isSignedIn()) {
            _calendarState.value = CalendarUiState.NotConnected
            return
        }
        viewModelScope.launch {
            _calendarState.value = CalendarUiState.Loading
            try {
                val events = calendarRepository.getMonthEvents()
                _calendarState.value = CalendarUiState.Success(events)
            } catch (e: Exception) {
                _calendarState.value = CalendarUiState.Error(e.message ?: "Failed to load calendar")
            }
        }
    }

    suspend fun getEventsForMonth(monthOffset: Int): List<CalendarEvent> {
        if (!googleAuthManager.isSignedIn()) return emptyList()
        return calendarRepository.getEventsForMonth(monthOffset)
    }

    // ── Tasks ─────────────────────────────────────────────────────────────────

    private val _tasksState = MutableStateFlow<TasksUiState>(TasksUiState.NotConnected)
    val tasksState: StateFlow<TasksUiState> = _tasksState.asStateFlow()

    fun loadTasks() {
        if (!googleAuthManager.isSignedIn()) {
            _tasksState.value = TasksUiState.NotConnected
            return
        }
        viewModelScope.launch {
            _tasksState.value = TasksUiState.Loading
            try {
                val tasks = tasksRepository.getTasks()
                _tasksState.value = TasksUiState.Success(tasks)
            } catch (e: Exception) {
                _tasksState.value = TasksUiState.Error(e.message ?: "Failed to load tasks")
            }
        }
    }

    // ── Stocks ────────────────────────────────────────────────────────────────

    private val _stocksState = MutableStateFlow<StocksUiState>(StocksUiState.Loading)
    val stocksState: StateFlow<StocksUiState> = _stocksState.asStateFlow()

    init {
        viewModelScope.launch {
            stocksDao.getAll().drop(1).collect { loadStocks() }
        }
        loadStocks()
    }

    fun loadStocks() {
        viewModelScope.launch {
            _stocksState.value = StocksUiState.Loading
            try {
                val tickers = stocksDao.getAll().first()
                if (tickers.isEmpty()) {
                    _stocksState.value = StocksUiState.Success(emptyList())
                    return@launch
                }
                val apiKey = BuildConfig.STOCKS_API_KEY
                val stocks = tickers.map { entity ->
                    async {
                        runCatching { stocksRepository.getQuote(entity.ticker, apiKey) }
                            .getOrElse { Stock(ticker = entity.ticker, name = entity.name, price = null, change = null, changePercent = null) }
                    }
                }.awaitAll()
                _stocksState.value = StocksUiState.Success(stocks)
            } catch (e: Exception) {
                _stocksState.value = StocksUiState.Error(e.message ?: "Failed to load stocks")
            }
        }
    }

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

    val newsCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.NEWS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val calendarCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.CALENDAR, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val tasksCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.TASKS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    val stocksCardSize: StateFlow<CardSize> = prefs
        .cardSizeFlow(CardType.STOCKS, CardSize.SMALL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardSize.SMALL)

    fun setCardSize(type: CardType, size: CardSize) {
        viewModelScope.launch { prefs.saveCardSize(type, size) }
    }
}
