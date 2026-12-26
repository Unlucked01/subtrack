package ru.subtrack.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.subtrack.app.data.repository.DataStoreSettingsRepository
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.ThemeMode

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaults_matchExpectedValues() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { tempFolder.newFile("defaults.preferences_pb") },
            )
            val repository = DataStoreSettingsRepository(dataStore)

            val expected = AppSettings(
                themeMode = ThemeMode.SYSTEM,
                reminderHour = 10,
                reminderMinute = 0,
                notificationPermissionRequested = false,
            )
            assertEquals(expected, repository.getCurrent())
            assertEquals(expected, repository.settings.first())
            assertFalse(repository.getCurrent().notificationPermissionRequested)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun updates_persistThemeReminderTimeAndPermissionFlag() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { tempFolder.newFile("updates.preferences_pb") },
            )
            val repository = DataStoreSettingsRepository(dataStore)

            repository.setThemeMode(ThemeMode.DARK)
            repository.setReminderTime(hour = 8, minute = 45)
            repository.setExchangeRates(
                ExchangeRates(
                    plnToRubMinor = 2_350L,
                    usdToRubMinor = 10_800L,
                    eurToRubMinor = 11_400L,
                ),
            )
            repository.markNotificationPermissionRequested()

            val current = repository.getCurrent()
            assertEquals(ThemeMode.DARK, current.themeMode)
            assertEquals(8, current.reminderHour)
            assertEquals(45, current.reminderMinute)
            assertEquals(
                ExchangeRates(
                    plnToRubMinor = 2_350L,
                    usdToRubMinor = 10_800L,
                    eurToRubMinor = 11_400L,
                ),
                current.exchangeRates,
            )
            assertTrue(current.notificationPermissionRequested)
            assertEquals(current, repository.settings.first())
        } finally {
            scope.cancel()
        }
    }
}
