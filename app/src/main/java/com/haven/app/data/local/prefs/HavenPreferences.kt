package com.haven.app.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.haven.app.ui.cards.CardSize
import com.haven.app.ui.cards.CardType
import com.haven.app.ui.theme.ThemeChoice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "haven_prefs")

@Singleton
class HavenPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val THEME_KEY = stringPreferencesKey("theme_choice")
    private val LLM_PROVIDER_KEY = stringPreferencesKey("llm_provider")

    val themeFlow: Flow<ThemeChoice> = context.dataStore.data.map {
        ThemeChoice.valueOf(it[THEME_KEY] ?: ThemeChoice.MATERIAL_YOU.name)
    }

    suspend fun saveTheme(choice: ThemeChoice) {
        context.dataStore.edit { it[THEME_KEY] = choice.name }
    }

    val llmProviderFlow: Flow<String> = context.dataStore.data.map {
        it[LLM_PROVIDER_KEY] ?: "Ghost"
    }

    suspend fun saveLlmProvider(providerName: String) {
        context.dataStore.edit { it[LLM_PROVIDER_KEY] = providerName }
    }

    // Card sizes — keyed by CardType name
    private fun cardSizeKey(type: CardType) = stringPreferencesKey("card_size_${type.name}")

    fun cardSizeFlow(type: CardType, default: CardSize = CardSize.SMALL): Flow<CardSize> =
        context.dataStore.data.map {
            CardSize.valueOf(it[cardSizeKey(type)] ?: default.name)
        }

    suspend fun saveCardSize(type: CardType, size: CardSize) {
        context.dataStore.edit { it[cardSizeKey(type)] = size.name }
    }
}
