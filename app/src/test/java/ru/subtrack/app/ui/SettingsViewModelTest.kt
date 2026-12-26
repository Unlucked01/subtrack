package ru.subtrack.app.ui

import android.os.Build
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.settings.SettingsEffect
import ru.subtrack.app.ui.settings.SettingsEvent
import ru.subtrack.app.ui.settings.SettingsViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun changeReminderTime_persistsAndReschedulesAllSubscriptions() =
        runTest(mainDispatcherRule.testDispatcher) {
            val subs = listOf(
                sampleSubscription(id = "sub-1", name = "Claude"),
                sampleSubscription(id = "sub-2", name = "ChatGPT"),
            )
            val subRepo = FakeSubscriptionRepository(initialSubscriptions = subs)
            val settingsRepo = FakeSettingsRepository(AppSettings(reminderHour = 10, reminderMinute = 0))
            val scheduler = FakeReminderScheduler()
            val notifications = FakeNotificationDisplayer(permissionGranted = true)

            val viewModel = SettingsViewModel(
                settingsRepository = settingsRepo,
                subscriptionRepository = subRepo,
                reminderScheduler = scheduler,
                notificationDisplayer = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SettingsEvent.OnTimeClick)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showTimePicker)

            viewModel.onEvent(SettingsEvent.OnReminderTimeSelected(hour = 14, minute = 45))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.showTimePicker)
            assertEquals(14, viewModel.uiState.value.reminderHour)
            assertEquals(45, viewModel.uiState.value.reminderMinute)
            assertEquals(14, settingsRepo.getCurrent().reminderHour)
            assertEquals(45, settingsRepo.getCurrent().reminderMinute)

            assertEquals(1, scheduler.rescheduleAllCalls.size)
            assertEquals(subs.map { it.id }.toSet(), scheduler.rescheduleAllCalls[0].subscriptions.map { it.id }.toSet())
            assertEquals(14, scheduler.rescheduleAllCalls[0].hour)
            assertEquals(45, scheduler.rescheduleAllCalls[0].minute)

            job.cancel()
        }

    @Test
    fun changeTheme_persistsThemeMode() = runTest(mainDispatcherRule.testDispatcher) {
        val settingsRepo = FakeSettingsRepository(AppSettings(themeMode = ThemeMode.SYSTEM))
        val viewModel = SettingsViewModel(
            settingsRepository = settingsRepo,
            subscriptionRepository = FakeSubscriptionRepository(),
            reminderScheduler = FakeReminderScheduler(),
            notificationDisplayer = FakeNotificationDisplayer(permissionGranted = true),
            sdkInt = Build.VERSION_CODES.TIRAMISU,
        )

        val job = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onEvent(SettingsEvent.OnThemeSelected(ThemeMode.DARK))
        advanceUntilIdle()

        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.DARK, settingsRepo.getCurrent().themeMode)
        job.cancel()
    }

    @Test
    fun testNotificationClick_withPermission_sendsTestNotificationAndShowsMessage() =
        runTest(mainDispatcherRule.testDispatcher) {
            val notifications = FakeNotificationDisplayer(permissionGranted = true)
            val viewModel = SettingsViewModel(
                settingsRepository = FakeSettingsRepository(),
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SettingsEvent.OnTestNotificationClick)
            advanceUntilIdle()

            assertEquals(1, notifications.testNotificationCount)
            val effect = viewModel.effects.first()
            assertTrue("Expected ShowMessage, got $effect", effect is SettingsEffect.ShowMessage)
            job.cancel()
        }

    @Test
    fun testNotificationClick_withoutPermission_requestsFirstThenOpensSettings() =
        runTest(mainDispatcherRule.testDispatcher) {
            val settingsRepo = FakeSettingsRepository(
                AppSettings(notificationPermissionRequested = false),
            )
            val notifications = FakeNotificationDisplayer(permissionGranted = false)
            val viewModel = SettingsViewModel(
                settingsRepository = settingsRepo,
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.notificationsEnabled)

            // First click on API 33+ -> requests runtime permission
            viewModel.onEvent(SettingsEvent.OnTestNotificationClick)
            advanceUntilIdle()
            assertEquals(SettingsEffect.RequestNotificationPermission, viewModel.effects.first())
            assertTrue(settingsRepo.getCurrent().notificationPermissionRequested)
            assertEquals(0, notifications.testNotificationCount)

            // Second click when still denied -> opens system notification settings
            viewModel.onEvent(SettingsEvent.OnTestNotificationClick)
            advanceUntilIdle()
            assertEquals(SettingsEffect.OpenNotificationSettings, viewModel.effects.first())

            job.cancel()
        }

    @Test
    fun refreshNotificationStatusAndPermissionResult_updatesStateAndSendsTestOnGrant() =
        runTest(mainDispatcherRule.testDispatcher) {
            val notifications = FakeNotificationDisplayer(permissionGranted = false)
            val viewModel = SettingsViewModel(
                settingsRepository = FakeSettingsRepository(),
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.notificationsEnabled)

            notifications.permissionGranted = true
            viewModel.onEvent(SettingsEvent.RefreshNotificationStatus)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.notificationsEnabled)

            viewModel.onEvent(SettingsEvent.OnNotificationPermissionResult(granted = true))
            advanceUntilIdle()
            assertEquals(1, notifications.testNotificationCount)
            assertTrue(viewModel.effects.first() is SettingsEffect.ShowMessage)

            notifications.permissionGranted = false
            viewModel.onEvent(SettingsEvent.OnNotificationPermissionResult(granted = false))
            advanceUntilIdle()
            assertEquals(SettingsEffect.ShowMessage("Уведомления отключены"), viewModel.effects.first())

            job.cancel()
        }

    @Test
    fun testNotificationClick_belowTiramisuWithoutPermission_opensSystemSettingsDirectly() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = SettingsViewModel(
                settingsRepository = FakeSettingsRepository(
                    AppSettings(notificationPermissionRequested = false),
                ),
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = FakeNotificationDisplayer(permissionGranted = false),
                sdkInt = Build.VERSION_CODES.S_V2,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SettingsEvent.OnTestNotificationClick)
            advanceUntilIdle()
            assertEquals(SettingsEffect.OpenNotificationSettings, viewModel.effects.first())

            viewModel.onEvent(SettingsEvent.OnBackClick)
            assertEquals(SettingsEffect.NavigateBack, viewModel.effects.first())
            job.cancel()
        }

    @Test
    fun permissionResult_grantedButSystemNotificationsDisabled_opensNotificationSettings() =
        runTest(mainDispatcherRule.testDispatcher) {
            val notifications = FakeNotificationDisplayer(permissionGranted = false)
            val viewModel = SettingsViewModel(
                settingsRepository = FakeSettingsRepository(),
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            // Runtime permission callback returns granted=true, yet system-level notifications remain disabled
            viewModel.onEvent(SettingsEvent.OnNotificationPermissionResult(granted = true))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.notificationsEnabled)
            assertEquals(0, notifications.testNotificationCount)
            assertEquals(SettingsEffect.OpenNotificationSettings, viewModel.effects.first())

            job.cancel()
        }

    @Test
    fun exchangeRatesDialog_validatesAndPersistsUpdatedRates() =
        runTest(mainDispatcherRule.testDispatcher) {
            val settingsRepo = FakeSettingsRepository()
            val viewModel = SettingsViewModel(
                settingsRepository = settingsRepo,
                subscriptionRepository = FakeSubscriptionRepository(),
                reminderScheduler = FakeReminderScheduler(),
                notificationDisplayer = FakeNotificationDisplayer(permissionGranted = true),
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SettingsEvent.OnExchangeRatesClick)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.exchangeRatesDialog.visible)
            assertEquals("22", viewModel.uiState.value.exchangeRatesDialog.plnInput)
            assertEquals("110", viewModel.uiState.value.exchangeRatesDialog.usdInput)
            assertEquals("100", viewModel.uiState.value.exchangeRatesDialog.eurInput)

            // Invalid rate shows error and keeps dialog open
            viewModel.onEvent(SettingsEvent.OnPlnRateChange("0"))
            viewModel.onEvent(SettingsEvent.OnSaveExchangeRates)
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.exchangeRatesDialog.error)
            assertTrue(viewModel.uiState.value.exchangeRatesDialog.visible)

            // Valid rates persist and close dialog
            viewModel.onEvent(SettingsEvent.OnPlnRateChange("24,5"))
            viewModel.onEvent(SettingsEvent.OnUsdRateChange("105"))
            viewModel.onEvent(SettingsEvent.OnEurRateChange("112"))
            viewModel.onEvent(SettingsEvent.OnSaveExchangeRates)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.exchangeRatesDialog.visible)
            assertEquals(
                ExchangeRates(
                    plnToRubMinor = 2_450L,
                    usdToRubMinor = 10_500L,
                    eurToRubMinor = 11_200L,
                ),
                settingsRepo.getCurrent().exchangeRates,
            )
            assertEquals(SettingsEffect.ShowMessage("Курсы обновлены"), viewModel.effects.first())

            job.cancel()
        }
}
