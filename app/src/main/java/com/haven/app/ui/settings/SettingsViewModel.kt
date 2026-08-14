package com.haven.app.ui.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.entity.GhostMemoryEntity
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.GhostModelDownloader
import com.haven.app.llm.GhostModelState
import com.haven.app.llm.providers.GhostProvider
import com.haven.app.notification.GhostNotificationController
import com.haven.app.ui.theme.ThemeChoice
import com.haven.app.util.GoogleAuthManager
import com.haven.app.util.KeystoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: HavenPreferences,
    private val keystore: KeystoreHelper,
    private val newsTopicsDao: NewsTopicsDao,
    private val googleAuthManager: GoogleAuthManager,
    private val notificationController: GhostNotificationController,
    private val ghostModelDownloader: GhostModelDownloader,
    private val ghostMemoryDao: GhostMemoryDao,
    private val ghostProvider: GhostProvider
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

    // ── Google Auth ───────────────────────────────────────────────────────────

    private val _googleAccountEmail = MutableStateFlow<String?>(
        googleAuthManager.getSignedInAccount()?.email
    )
    val googleAccountEmail: StateFlow<String?> = _googleAccountEmail.asStateFlow()

    private val _signInError = MutableStateFlow<String?>(null)
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    fun getSignInIntent(): Intent = googleAuthManager.getSignInIntent()

    fun handleSignInResult(data: Intent?) {
        googleAuthManager.handleSignInResult(data)
            .onSuccess { account ->
                _signInError.value = null
                _googleAccountEmail.value = account.email
                viewModelScope.launch { prefs.saveGoogleAccountEmail(account.email) }
            }
            .onFailure { e ->
                _signInError.value = e.message ?: "Sign-in failed"
            }
    }

    fun dismissSignInError() {
        _signInError.value = null
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            googleAuthManager.signOut()
            _googleAccountEmail.value = null
            prefs.saveGoogleAccountEmail(null)
        }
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

    // ── Quick access (bubble + persistent notification) ─────────────────────────

    val quickAccessEnabled: StateFlow<Boolean> = prefs.quickAccessEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setQuickAccessEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.saveQuickAccessEnabled(enabled) }
        if (enabled) notificationController.show() else notificationController.dismiss()
    }

    // ── Ghost model download ─────────────────────────────────────────────────────

    val ghostModelState: StateFlow<GhostModelState> = ghostModelDownloader.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GhostModelState.NotDownloaded)

    fun isOnWifi(): Boolean = ghostModelDownloader.isOnWifi()

    fun startGhostModelDownload() {
        viewModelScope.launch { ghostModelDownloader.download() }
    }

    fun cancelGhostModelDownload() = ghostModelDownloader.cancelDownload()

    /** Frees the loaded engine before removing the file — otherwise Ghost keeps answering from a
     *  ~2.6GB in-memory engine whose backing model no longer exists. */
    fun deleteGhostModel() {
        viewModelScope.launch {
            ghostProvider.releaseEngine()
            ghostModelDownloader.deleteModel()
        }
    }

    // ── Ghost memory ──────────────────────────────────────────────────────────

    val ghostMemories: StateFlow<List<GhostMemoryEntity>> = ghostMemoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addGhostMemory(fact: String) {
        if (fact.isBlank()) return
        viewModelScope.launch {
            ghostMemoryDao.insert(GhostMemoryEntity(content = fact.trim(), createdAt = System.currentTimeMillis()))
        }
    }

    fun deleteGhostMemory(memory: GhostMemoryEntity) {
        viewModelScope.launch { ghostMemoryDao.delete(memory) }
    }
}
