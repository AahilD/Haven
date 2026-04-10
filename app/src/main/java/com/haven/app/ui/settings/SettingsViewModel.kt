package com.haven.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.dao.StocksDao
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.data.local.db.entity.StockEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.ui.theme.ThemeChoice
import com.haven.app.util.KeystoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: HavenPreferences,
    private val keystore: KeystoreHelper,
    private val stocksDao: StocksDao,
    private val newsTopicsDao: NewsTopicsDao
) : ViewModel() {

    // ── Appearance ────────────────────────────────────────────────────────────

    val theme: StateFlow<ThemeChoice> = prefs.themeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeChoice.MATERIAL_YOU)

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { prefs.saveTheme(choice) }
    }

    // ── Weather ───────────────────────────────────────────────────────────────

    val weatherUnits: StateFlow<String> = prefs.weatherUnitsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "metric")

    val weatherLocationMode: StateFlow<String> = prefs.weatherLocationModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "gps")

    val weatherCity: StateFlow<String> = prefs.weatherCityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun setWeatherUnits(units: String) {
        viewModelScope.launch { prefs.saveWeatherUnits(units) }
    }

    fun setWeatherLocationMode(mode: String) {
        viewModelScope.launch { prefs.saveWeatherLocationMode(mode) }
    }

    fun setWeatherCity(city: String) {
        viewModelScope.launch { prefs.saveWeatherCity(city) }
    }

    // ── Stocks ────────────────────────────────────────────────────────────────

    val stocks: StateFlow<List<StockEntity>> = stocksDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addStock(ticker: String, name: String) {
        if (ticker.isBlank()) return
        viewModelScope.launch {
            stocksDao.insert(
                StockEntity(
                    ticker = ticker.uppercase().trim(),
                    name = name.trim().ifBlank { ticker.uppercase().trim() },
                    position = stocks.value.size
                )
            )
        }
    }

    fun removeStock(stock: StockEntity) {
        viewModelScope.launch { stocksDao.delete(stock) }
    }

    // ── News ──────────────────────────────────────────────────────────────────

    val newsTopics: StateFlow<List<NewsTopicEntity>> = newsTopicsDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addNewsTopic(query: String, label: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            newsTopicsDao.insert(
                NewsTopicEntity(
                    query = query.trim().lowercase(),
                    label = label.trim().ifBlank { query.trim() }
                )
            )
        }
    }

    fun removeNewsTopic(topic: NewsTopicEntity) {
        viewModelScope.launch { newsTopicsDao.delete(topic) }
    }

    // ── Assistant ─────────────────────────────────────────────────────────────

    val llmProvider: StateFlow<String> = prefs.llmProviderFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Ghost")

    fun setLlmProvider(provider: String) {
        viewModelScope.launch { prefs.saveLlmProvider(provider) }
    }

    fun getApiKey(keyName: String): String = keystore.get(keyName) ?: ""

    fun saveApiKey(keyName: String, value: String) {
        if (value.isBlank()) keystore.delete(keyName)
        else keystore.save(keyName, value)
    }
}
