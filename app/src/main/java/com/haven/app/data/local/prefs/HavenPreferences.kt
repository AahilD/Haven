package com.haven.app.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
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

    private val WEATHER_UNITS_KEY    = stringPreferencesKey("weather_units")
    private val WEATHER_LOCATION_KEY = stringPreferencesKey("weather_location_mode") // "gps" | "manual"
    private val WEATHER_CITY_KEY     = stringPreferencesKey("weather_city")

    val weatherUnitsFlow: Flow<String> = context.dataStore.data.map {
        it[WEATHER_UNITS_KEY] ?: "metric"
    }

    suspend fun saveWeatherUnits(units: String) {
        context.dataStore.edit { it[WEATHER_UNITS_KEY] = units }
    }

    val weatherLocationModeFlow: Flow<String> = context.dataStore.data.map {
        it[WEATHER_LOCATION_KEY] ?: "gps"
    }

    suspend fun saveWeatherLocationMode(mode: String) {
        context.dataStore.edit { it[WEATHER_LOCATION_KEY] = mode }
    }

    val weatherCityFlow: Flow<String> = context.dataStore.data.map {
        it[WEATHER_CITY_KEY] ?: ""
    }

    suspend fun saveWeatherCity(city: String) {
        context.dataStore.edit { it[WEATHER_CITY_KEY] = city }
    }

    // Google account
    private val GOOGLE_ACCOUNT_KEY = stringPreferencesKey("google_account_email")

    val googleAccountEmailFlow: Flow<String?> = context.dataStore.data.map {
        it[GOOGLE_ACCOUNT_KEY]
    }

    suspend fun saveGoogleAccountEmail(email: String?) {
        context.dataStore.edit {
            if (email != null) it[GOOGLE_ACCOUNT_KEY] = email
            else it.remove(GOOGLE_ACCOUNT_KEY)
        }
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

    // Dashboard card order — stored as a comma-joined list of CardType names. Unknown names are
    // dropped and any CardType missing from the stored value is appended, so adding or removing a
    // card type in code doesn't strand users on a stale order.
    private val CARD_ORDER_KEY = stringPreferencesKey("card_order")

    val cardOrderFlow: Flow<List<CardType>> = context.dataStore.data.map { prefs ->
        val stored = prefs[CARD_ORDER_KEY]
            ?.split(",")
            ?.mapNotNull { name -> CardType.entries.firstOrNull { it.name == name } }
            .orEmpty()
        stored + CardType.entries.filterNot { it in stored }
    }

    suspend fun saveCardOrder(order: List<CardType>) {
        context.dataStore.edit { it[CARD_ORDER_KEY] = order.joinToString(",") { type -> type.name } }
    }

    // Quick access (bubble + persistent notification)
    private val QUICK_ACCESS_ENABLED_KEY = booleanPreferencesKey("quick_access_enabled")
    private val QUICK_ACCESS_CONVERSATION_ID_KEY = longPreferencesKey("quick_access_conversation_id")

    val quickAccessEnabledFlow: Flow<Boolean> = context.dataStore.data.map {
        it[QUICK_ACCESS_ENABLED_KEY] ?: false
    }

    suspend fun saveQuickAccessEnabled(enabled: Boolean) {
        context.dataStore.edit { it[QUICK_ACCESS_ENABLED_KEY] = enabled }
    }

    val quickAccessConversationIdFlow: Flow<Long?> = context.dataStore.data.map {
        it[QUICK_ACCESS_CONVERSATION_ID_KEY]
    }

    suspend fun saveQuickAccessConversationId(id: Long) {
        context.dataStore.edit { it[QUICK_ACCESS_CONVERSATION_ID_KEY] = id }
    }

    // Chat session restore. Haven can hold ~2.8GB with the Ghost model loaded, which makes it a
    // prime target for the OS to kill while backgrounded — so the in-memory chat state has to be
    // reconstructible from disk, otherwise every app switch drops the user back to a blank thread.
    private val ACTIVE_CONVERSATION_ID_KEY = longPreferencesKey("active_conversation_id")
    private val CHAT_OPEN_KEY = booleanPreferencesKey("chat_open")

    val activeConversationIdFlow: Flow<Long?> = context.dataStore.data.map {
        it[ACTIVE_CONVERSATION_ID_KEY]
    }

    suspend fun saveActiveConversationId(id: Long?) {
        context.dataStore.edit {
            if (id != null) it[ACTIVE_CONVERSATION_ID_KEY] = id
            else it.remove(ACTIVE_CONVERSATION_ID_KEY)
        }
    }

    val chatOpenFlow: Flow<Boolean> = context.dataStore.data.map {
        it[CHAT_OPEN_KEY] ?: false
    }

    suspend fun saveChatOpen(open: Boolean) {
        context.dataStore.edit { it[CHAT_OPEN_KEY] = open }
    }
}
