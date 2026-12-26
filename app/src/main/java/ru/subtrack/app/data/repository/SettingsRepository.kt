package ru.subtrack.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.ThemeMode
import java.io.IOException

val Context.subTrackSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "subtrack_settings",
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun getCurrent(): AppSettings
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setReminderTime(hour: Int, minute: Int)
    suspend fun setExchangeRates(rates: ExchangeRates)
    suspend fun markNotificationPermissionRequested()
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) {
                emit(emptyPreferences())
            } else {
                throw cause
            }
        }
        .map { prefs ->
            val themeMode = prefs[KEY_THEME_MODE]
                ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
                ?: ThemeMode.SYSTEM
            val plnRate = prefs[KEY_PLN_TO_RUB_MINOR]?.takeIf { it > 0L }
                ?: ExchangeRates.DEFAULT_PLN_TO_RUB_MINOR
            val usdRate = prefs[KEY_USD_TO_RUB_MINOR]?.takeIf { it > 0L }
                ?: ExchangeRates.DEFAULT_USD_TO_RUB_MINOR
            val eurRate = prefs[KEY_EUR_TO_RUB_MINOR]?.takeIf { it > 0L }
                ?: ExchangeRates.DEFAULT_EUR_TO_RUB_MINOR
            AppSettings(
                themeMode = themeMode,
                reminderHour = prefs[KEY_REMINDER_HOUR] ?: DEFAULT_REMINDER_HOUR,
                reminderMinute = prefs[KEY_REMINDER_MINUTE] ?: DEFAULT_REMINDER_MINUTE,
                notificationPermissionRequested = prefs[KEY_NOTIFICATION_PERMISSION_REQUESTED] ?: false,
                exchangeRates = ExchangeRates(
                    plnToRubMinor = plnRate,
                    usdToRubMinor = usdRate,
                    eurToRubMinor = eurRate,
                ),
            )
        }

    override suspend fun getCurrent(): AppSettings = settings.first()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    override suspend fun setReminderTime(hour: Int, minute: Int) {
        require(hour in 0..23) { "hour must be in 0..23, got $hour" }
        require(minute in 0..59) { "minute must be in 0..59, got $minute" }
        dataStore.edit { prefs ->
            prefs[KEY_REMINDER_HOUR] = hour
            prefs[KEY_REMINDER_MINUTE] = minute
        }
    }

    override suspend fun setExchangeRates(rates: ExchangeRates) {
        require(rates.plnToRubMinor > 0L) { "plnToRubMinor must be > 0" }
        require(rates.usdToRubMinor > 0L) { "usdToRubMinor must be > 0" }
        require(rates.eurToRubMinor > 0L) { "eurToRubMinor must be > 0" }
        dataStore.edit { prefs ->
            prefs[KEY_PLN_TO_RUB_MINOR] = rates.plnToRubMinor
            prefs[KEY_USD_TO_RUB_MINOR] = rates.usdToRubMinor
            prefs[KEY_EUR_TO_RUB_MINOR] = rates.eurToRubMinor
        }
    }

    override suspend fun markNotificationPermissionRequested() {
        dataStore.edit { prefs ->
            prefs[KEY_NOTIFICATION_PERMISSION_REQUESTED] = true
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val KEY_REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val KEY_NOTIFICATION_PERMISSION_REQUESTED =
            booleanPreferencesKey("notification_permission_requested")
        val KEY_PLN_TO_RUB_MINOR = longPreferencesKey("pln_to_rub_minor")
        val KEY_USD_TO_RUB_MINOR = longPreferencesKey("usd_to_rub_minor")
        val KEY_EUR_TO_RUB_MINOR = longPreferencesKey("eur_to_rub_minor")

        const val DEFAULT_REMINDER_HOUR = 10
        const val DEFAULT_REMINDER_MINUTE = 0
    }
}
