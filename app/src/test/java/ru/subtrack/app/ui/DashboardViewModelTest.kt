package ru.subtrack.app.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.subtrack.app.MainUiState
import ru.subtrack.app.MainViewModel
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.dashboard.DashboardEffect
import ru.subtrack.app.ui.dashboard.DashboardEvent
import ru.subtrack.app.ui.dashboard.DashboardUiState
import ru.subtrack.app.ui.dashboard.DashboardViewModel
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 26)

    @Test
    fun emptyList_emitsEmptyState() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeSubscriptionRepository(initialSubscriptions = emptyList(), today = today)
        val viewModel = DashboardViewModel(
            subscriptionRepository = repository,
            settingsRepository = FakeSettingsRepository(),
            today = { today },
        )

        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(DashboardUiState.Empty, viewModel.uiState.value)
        collectJob.cancel()
    }

    @Test
    fun threeRubSubscriptions_sortsByUrgencyAndComputesExactRubSummaryWithoutDuplicateRubTag() =
        runTest(mainDispatcherRule.testDispatcher) {
            val chatGpt = sampleSubscription(
                id = "sub-chatgpt",
                preset = ServicePreset.CHATGPT,
                name = "ChatGPT",
                planName = "Plus",
                amountMinor = 220_000L,
                currency = CurrencyCode.RUB,
                cycleStartDate = LocalDate.of(2026, 12, 11),
                paidUntil = LocalDate.of(2027, 1, 11),
            )
            val claude = sampleSubscription(
                id = "sub-claude",
                preset = ServicePreset.CLAUDE,
                name = "Claude",
                planName = "Pro",
                amountMinor = 220_000L,
                currency = CurrencyCode.RUB,
                cycleStartDate = LocalDate.of(2026, 11, 28),
                paidUntil = LocalDate.of(2026, 12, 28),
            )
            val gemini = sampleSubscription(
                id = "sub-gemini",
                preset = ServicePreset.GEMINI,
                name = "Gemini",
                planName = "AI Pro",
                amountMinor = 220_000L,
                currency = CurrencyCode.RUB,
                cycleStartDate = LocalDate.of(2026, 11, 25),
                paidUntil = LocalDate.of(2026, 12, 25),
            )
            val repository = FakeSubscriptionRepository(
                initialSubscriptions = listOf(chatGpt, claude, gemini),
                today = today,
            )
            val viewModel = DashboardViewModel(
                subscriptionRepository = repository,
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )

            val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue("Expected Content state, got $state", state is DashboardUiState.Content)
            state as DashboardUiState.Content

            assertEquals(listOf("sub-gemini", "sub-claude", "sub-chatgpt"), state.items.map { it.id })
            assertEquals("6\u00A0600 ₽ / мес", state.monthlySummaryText)
            assertNull(state.monthlyOriginalSummaryText)
            assertEquals("3 активных", state.activeCountText)
            assertEquals("Gemini · 25 дек", state.nearestLabel)

            state.items.forEach { item -> assertNull(item.rubEquivalentText) }
            assertEquals(PaymentStatus.OVERDUE, state.items[0].status)
            assertEquals(PaymentStatus.DUE_SOON, state.items[1].status)
            assertEquals(PaymentStatus.PAID, state.items[2].status)

            collectJob.cancel()
        }

    @Test
    fun polandForeignCurrencySubscriptions_displayRubEquivalentsNextToOriginalCurrencyAndTotalInRub() =
        runTest(mainDispatcherRule.testDispatcher) {
            val gemini = sampleSubscription(
                id = "sub-gemini",
                preset = ServicePreset.GEMINI,
                name = "Gemini",
                planName = "AI Pro",
                amountMinor = 9_799L,
                currency = CurrencyCode.PLN,
                paidUntil = LocalDate.of(2026, 12, 25),
            )
            val claude = sampleSubscription(
                id = "sub-claude",
                preset = ServicePreset.CLAUDE,
                name = "Claude",
                planName = "Pro",
                amountMinor = 2_214L,
                currency = CurrencyCode.EUR,
                paidUntil = LocalDate.of(2026, 12, 28),
            )
            val chatGpt = sampleSubscription(
                id = "sub-chatgpt",
                preset = ServicePreset.CHATGPT,
                name = "ChatGPT",
                planName = "Plus",
                amountMinor = 9_999L,
                currency = CurrencyCode.PLN,
                paidUntil = LocalDate.of(2027, 1, 11),
            )
            val settingsRepo = FakeSettingsRepository(
                AppSettings(
                    exchangeRates = ExchangeRates(
                        plnToRubMinor = 2_200L,
                        usdToRubMinor = 11_000L,
                        eurToRubMinor = 10_000L,
                    ),
                ),
            )
            val viewModel = DashboardViewModel(
                subscriptionRepository = FakeSubscriptionRepository(
                    initialSubscriptions = listOf(chatGpt, claude, gemini),
                    today = today,
                ),
                settingsRepository = settingsRepo,
                today = { today },
            )

            val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            val state = viewModel.uiState.value as DashboardUiState.Content
            assertEquals("97,99 zł", state.items[0].amountText)
            assertEquals("≈ 2\u00A0156 ₽", state.items[0].rubEquivalentText)
            assertEquals("22,14 €", state.items[1].amountText)
            assertEquals("≈ 2\u00A0214 ₽", state.items[1].rubEquivalentText)
            assertEquals("99,99 zł", state.items[2].amountText)
            assertEquals("≈ 2\u00A0200 ₽", state.items[2].rubEquivalentText)

            assertEquals("≈ 6\u00A0570 ₽ / мес", state.monthlySummaryText)
            assertEquals("197,98 zł + 22,14 €", state.monthlyOriginalSummaryText)

            // Updating exchange rates live recalculates RUB estimates immediately
            settingsRepo.setExchangeRates(
                ExchangeRates(
                    plnToRubMinor = 2_500L,
                    usdToRubMinor = 11_000L,
                    eurToRubMinor = 11_000L,
                ),
            )
            advanceUntilIdle()

            val updated = viewModel.uiState.value as DashboardUiState.Content
            assertEquals("≈ 2\u00A0500 ₽", updated.items[2].rubEquivalentText)
            assertEquals("≈ 2\u00A0435 ₽", updated.items[1].rubEquivalentText)

            collectJob.cancel()
        }

    @Test
    fun singleLegacyYearlySubscription_convertsMonthlyEquivalentToRub() =
        runTest(mainDispatcherRule.testDispatcher) {
            val yearly = sampleSubscription(
                id = "sub-yearly",
                name = "JetBrains",
                planName = "All Products",
                amountMinor = 12_000L,
                currency = CurrencyCode.USD,
                billingPeriod = BillingPeriod.YEARLY,
                cycleStartDate = LocalDate.of(2026, 1, 1),
                paidUntil = LocalDate.of(2027, 1, 1),
            )
            val viewModel = DashboardViewModel(
                subscriptionRepository = FakeSubscriptionRepository(
                    initialSubscriptions = listOf(yearly),
                    today = today,
                ),
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )

            val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            val state = viewModel.uiState.value as DashboardUiState.Content
            assertEquals("≈ 1\u00A0100 ₽ / мес", state.monthlySummaryText)
            assertEquals("10 $", state.monthlyOriginalSummaryText)
            assertEquals("1 активная", state.activeCountText)
            collectJob.cancel()
        }

    @Test
    fun navigationEvents_emitExpectedEffects() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = DashboardViewModel(
            subscriptionRepository = FakeSubscriptionRepository(today = today),
            settingsRepository = FakeSettingsRepository(),
            today = { today },
        )

        viewModel.onEvent(DashboardEvent.OnSubscriptionClick("sub-42"))
        assertEquals(
            DashboardEffect.NavigateToDetails("sub-42"),
            viewModel.effects.first(),
        )

        viewModel.onEvent(DashboardEvent.OnAddClick)
        assertEquals(DashboardEffect.NavigateToCreate, viewModel.effects.first())

        viewModel.onEvent(DashboardEvent.OnSettingsClick)
        assertEquals(DashboardEffect.NavigateToSettings, viewModel.effects.first())
    }

    @Test
    fun mainViewModel_exposesThemeModeFromSettings() = runTest(mainDispatcherRule.testDispatcher) {
        val settingsRepo = FakeSettingsRepository(AppSettings(themeMode = ThemeMode.DARK))
        val viewModel = MainViewModel(settingsRepository = settingsRepo)

        assertEquals(MainUiState.Loading, viewModel.uiState.value)

        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(MainUiState.Ready(ThemeMode.DARK), viewModel.uiState.value)

        settingsRepo.setThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(MainUiState.Ready(ThemeMode.LIGHT), viewModel.uiState.value)

        collectJob.cancel()
    }
}
