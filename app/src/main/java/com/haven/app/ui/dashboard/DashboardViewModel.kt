package com.haven.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.BuildConfig
import com.haven.app.DemoMode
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
import com.haven.app.data.remote.google.DEFAULT_LIST
import com.haven.app.data.remote.google.TaskListInfo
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
import kotlinx.coroutines.flow.combine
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
        if (DemoMode.enabled) { _weatherState.value = WeatherUiState.Success(DemoMode.weather()); return }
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
                if (email != null || DemoMode.enabled) {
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
        if (DemoMode.enabled) { _newsState.value = NewsUiState.Success(DemoMode.news()); return }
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
        if (DemoMode.enabled) { _calendarState.value = CalendarUiState.Success(DemoMode.events()); return }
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
        if (DemoMode.enabled) return if (monthOffset == 0) DemoMode.events() else emptyList()
        if (!googleAuthManager.isSignedIn()) return emptyList()
        return calendarRepository.getEventsForMonth(monthOffset)
    }

    // ── Calendar mutations ────────────────────────────────────────────────────

    fun addEvent(event: CalendarEvent) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching { calendarRepository.createEvent(event) }
            loadCalendar()
        }
    }

    fun updateEvent(event: CalendarEvent) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching { calendarRepository.updateEvent(event) }
            loadCalendar()
        }
    }

    fun deleteEvent(eventId: String) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching { calendarRepository.deleteEvent(eventId) }
            loadCalendar()
        }
    }

    // ── Tasks ─────────────────────────────────────────────────────────────────

    private val _tasksState = MutableStateFlow<TasksUiState>(TasksUiState.NotConnected)
    val tasksState: StateFlow<TasksUiState> = _tasksState.asStateFlow()

    // Which task list ("group") the card is showing. Null = the account default.
    private val _taskLists = MutableStateFlow<List<TaskListInfo>>(emptyList())
    val taskLists: StateFlow<List<TaskListInfo>> = _taskLists.asStateFlow()

    private val _selectedTaskList = MutableStateFlow(DEFAULT_LIST)
    val selectedTaskList: StateFlow<String> = _selectedTaskList.asStateFlow()

    fun loadTasks() {
        if (DemoMode.enabled) {
            _taskLists.value = DemoMode.taskLists
            _tasksState.value = TasksUiState.Success(DemoMode.tasks(_selectedTaskList.value))
            return
        }
        if (!googleAuthManager.isSignedIn()) {
            _tasksState.value = TasksUiState.NotConnected
            return
        }
        viewModelScope.launch {
            _tasksState.value = TasksUiState.Loading
            try {
                if (_taskLists.value.isEmpty()) {
                    _taskLists.value = tasksRepository.getTaskLists()
                }
                val tasks = tasksRepository.getTasks(_selectedTaskList.value)
                _tasksState.value = TasksUiState.Success(tasks)
            } catch (e: Exception) {
                _tasksState.value = TasksUiState.Error(e.message ?: "Failed to load tasks")
            }
        }
    }

    fun selectTaskList(listId: String) {
        _selectedTaskList.value = listId
        loadTasks()
    }

    // ── Task mutations ────────────────────────────────────────────────────────

    /** Optimistically drops the task from the visible list, then reconciles with the server. */
    fun setTaskCompleted(task: Task, completed: Boolean) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching {
                if (completed) tasksRepository.completeTask(task.id, task.taskListId)
                else tasksRepository.uncompleteTask(task.id, task.taskListId)
            }
            loadTasks()
        }
    }

    fun addTask(title: String, notes: String?, due: java.util.Date?) {
        if (title.isBlank() || DemoMode.enabled) return
        viewModelScope.launch {
            runCatching {
                tasksRepository.createTask(
                    Task(
                        id = "",
                        title = title.trim(),
                        notes = notes?.trim()?.ifBlank { null },
                        due = due,
                        completed = false,
                        taskListId = _selectedTaskList.value
                    )
                )
            }
            loadTasks()
        }
    }

    fun updateTask(task: Task) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching { tasksRepository.updateTask(task) }
            loadTasks()
        }
    }

    fun deleteTask(task: Task) {
        if (DemoMode.enabled) return
        viewModelScope.launch {
            runCatching { tasksRepository.deleteTask(task.id, task.taskListId) }
            loadTasks()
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
        if (DemoMode.enabled) { _stocksState.value = StocksUiState.Success(DemoMode.stocks); return }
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

    // ── Card order ────────────────────────────────────────────────────────────

    // Live order during a drag. Null means "no drag in progress, use the persisted order" — a drag
    // reorders this in memory on every frame and only writes to DataStore once on drop, since
    // persisting per-frame meant dozens of serialized disk writes during a single gesture.
    private val _draggingOrder = MutableStateFlow<List<CardType>?>(null)

    val cardOrder: StateFlow<List<CardType>> = combine(
        prefs.cardOrderFlow,
        _draggingOrder
    ) { persisted, dragging -> dragging ?: persisted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CardType.entries.toList())

    fun moveCard(from: Int, to: Int) {
        val current = (_draggingOrder.value ?: cardOrder.value).toMutableList()
        if (from !in current.indices || to !in current.indices) return
        current.add(to, current.removeAt(from))
        _draggingOrder.value = current
    }

    fun commitCardOrder() {
        val order = _draggingOrder.value ?: return
        viewModelScope.launch {
            prefs.saveCardOrder(order)
            _draggingOrder.value = null
        }
    }

    // ── Chat overlay visibility (persisted across process death) ──────────────

    val chatOpen: StateFlow<Boolean> = prefs.chatOpenFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setChatOpen(open: Boolean) {
        viewModelScope.launch { prefs.saveChatOpen(open) }
    }
}
