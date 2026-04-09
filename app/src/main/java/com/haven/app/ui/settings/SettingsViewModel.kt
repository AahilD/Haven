package com.haven.app.ui.settings

import androidx.lifecycle.ViewModel
import com.haven.app.data.local.prefs.HavenPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: HavenPreferences
) : ViewModel() {
    val theme = prefs.themeFlow
    val llmProvider = prefs.llmProviderFlow
}
