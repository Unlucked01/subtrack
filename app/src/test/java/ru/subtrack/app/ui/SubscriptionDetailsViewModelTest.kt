package ru.subtrack.app.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.ui.details.SubscriptionDetailsEffect
import ru.subtrack.app.ui.details.SubscriptionDetailsEvent
import ru.subtrack.app.ui.details.SubscriptionDetailsUiState
import ru.subtrack.app.ui.details.SubscriptionDetailsViewModel
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 26)

    @Test
    fun unknownSubscriptionId_emitsNotFound() = runTest(mainDispatcherRule.testDispatcher) {
        val repo = FakeSubscriptionRepository(emptyList(), today = today)
        val settingsRepo = FakeSettingsRepository()
        val viewModel = SubscriptionDetailsViewModel(
            subscriptionId = "missing-id",
            subscriptionRepository = repo,
            settingsRepository = settingsRepo,
            today = { today },
        )

        val job = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(SubscriptionDetailsUiState.NotFound, viewModel.uiState.value)
        job.cancel()
    }

    @Test
    fun existingSubscription_exposesFormattedContentAndHistoryToggle() =
        runTest(mainDispatcherRule.testDispatcher) {
            val sub = sampleSubscription(
                id = "sub-claude",
                cycleStartDate = LocalDate.of(2026, 11, 28),
                paidUntil = LocalDate.of(2026, 12, 28),
                billingAnchorDay = 28,
            )
            val existingPayment = PaymentEvent(
                id = "p-1",
                subscriptionId = sub.id,
                paidAtEpochMillis = 1_795_800_000_000L,
                amountMinor = sub.amountMinor,
                currency = sub.currency,
                periodStart = LocalDate.of(2026, 11, 28),
                periodEnd = LocalDate.of(2026, 12, 28),
            )
            val repo = FakeSubscriptionRepository(
                initialSubscriptions = listOf(sub),
                initialPayments = listOf(existingPayment),
                today = today,
            )
            val viewModel = SubscriptionDetailsViewModel(
                subscriptionId = sub.id,
                subscriptionRepository = repo,
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            val state = viewModel.uiState.value as SubscriptionDetailsUiState.Content
            assertEquals("2 дня", state.headline)
            assertEquals("Оплачено до 28 декабря", state.statusText)
            assertEquals(PaymentStatus.DUE_SOON, state.status)
            assertEquals("Оплатил · продлить до 28 янв", state.renewButtonLabel)
            assertEquals("Егор · СБП", state.recipientNote)
            assertEquals("За 3 дня, за 1 день, в день оплаты", state.reminderSummary)
            assertEquals(1, state.paymentsCount)
            assertEquals(listOf(existingPayment), state.payments)
            assertFalse(state.isHistorySheetOpen)

            viewModel.onEvent(SubscriptionDetailsEvent.OnOpenHistoryClick)
            advanceUntilIdle()
            assertTrue((viewModel.uiState.value as SubscriptionDetailsUiState.Content).isHistorySheetOpen)

            viewModel.onEvent(SubscriptionDetailsEvent.OnDismissHistory)
            advanceUntilIdle()
            assertFalse((viewModel.uiState.value as SubscriptionDetailsUiState.Content).isHistorySheetOpen)

            job.cancel()
        }

    @Test
    fun renewAndUndo_updatesRepositoryAndEmitsShowRenewalUndoEffect() =
        runTest(mainDispatcherRule.testDispatcher) {
            val sub = sampleSubscription(
                id = "sub-claude",
                cycleStartDate = LocalDate.of(2026, 11, 28),
                paidUntil = LocalDate.of(2026, 12, 28),
                billingAnchorDay = 28,
            )
            val repo = FakeSubscriptionRepository(initialSubscriptions = listOf(sub), today = today)
            val viewModel = SubscriptionDetailsViewModel(
                subscriptionId = sub.id,
                subscriptionRepository = repo,
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SubscriptionDetailsEvent.OnRenewClick)
            advanceUntilIdle()

            val effect = viewModel.effects.first()
            assertTrue("Expected ShowRenewalUndo, got $effect", effect is SubscriptionDetailsEffect.ShowRenewalUndo)
            effect as SubscriptionDetailsEffect.ShowRenewalUndo
            assertEquals(LocalDate.of(2027, 1, 28), effect.receipt.newPaidUntil)
            assertEquals(LocalDate.of(2027, 1, 28), repo.getById(sub.id)!!.paidUntil)
            assertEquals(1, repo.observePayments(sub.id).first().size)

            viewModel.onEvent(SubscriptionDetailsEvent.UndoRenewal(effect.receipt))
            advanceUntilIdle()

            assertEquals(LocalDate.of(2026, 12, 28), repo.getById(sub.id)!!.paidUntil)
            assertTrue(repo.observePayments(sub.id).first().isEmpty())
            assertEquals(listOf(effect.receipt), repo.undoCalls)

            job.cancel()
        }

    @Test
    fun renew_preventsDuplicateRenewalOnDoubleTap() = runTest(mainDispatcherRule.testDispatcher) {
        val sub = sampleSubscription(
            id = "sub-claude",
            cycleStartDate = LocalDate.of(2026, 11, 28),
            paidUntil = LocalDate.of(2026, 12, 28),
            billingAnchorDay = 28,
        )
        val gate = CompletableDeferred<Unit>()
        val repo = FakeSubscriptionRepository(initialSubscriptions = listOf(sub), today = today).apply {
            onBeforeRenew = { gate.await() }
        }
        val viewModel = SubscriptionDetailsViewModel(
            subscriptionId = sub.id,
            subscriptionRepository = repo,
            settingsRepository = FakeSettingsRepository(),
            today = { today },
        )

        val job = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onEvent(SubscriptionDetailsEvent.OnRenewClick)
        viewModel.onEvent(SubscriptionDetailsEvent.OnRenewClick)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repo.renewCalls.size)
        assertEquals(LocalDate.of(2027, 1, 28), repo.getById(sub.id)!!.paidUntil)
        job.cancel()
    }

    @Test
    fun onAddToCalendarClick_emitsOpenCalendarWithConfiguredReminderTime() =
        runTest(mainDispatcherRule.testDispatcher) {
            val sub = sampleSubscription(id = "sub-cal")
            val repo = FakeSubscriptionRepository(initialSubscriptions = listOf(sub), today = today)
            val settingsRepo = FakeSettingsRepository(
                AppSettings(reminderHour = 11, reminderMinute = 30),
            )
            val viewModel = SubscriptionDetailsViewModel(
                subscriptionId = sub.id,
                subscriptionRepository = repo,
                settingsRepository = settingsRepo,
                today = { today },
            )

            val job = backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            viewModel.onEvent(SubscriptionDetailsEvent.OnAddToCalendarClick)
            advanceUntilIdle()

            val effect = viewModel.effects.first()
            assertEquals(
                SubscriptionDetailsEffect.OpenCalendar(sub, hour = 11, minute = 30),
                effect,
            )

            viewModel.onEvent(SubscriptionDetailsEvent.OnCalendarLaunchFailed)
            assertEquals(
                SubscriptionDetailsEffect.ShowMessage("Не найдено приложение календаря"),
                viewModel.effects.first(),
            )

            viewModel.onEvent(SubscriptionDetailsEvent.OnEditClick)
            assertEquals(
                SubscriptionDetailsEffect.NavigateToEdit(sub.id),
                viewModel.effects.first(),
            )

            viewModel.onEvent(SubscriptionDetailsEvent.OnBackClick)
            assertEquals(
                SubscriptionDetailsEffect.NavigateBack,
                viewModel.effects.first(),
            )
            job.cancel()
        }

    @Test
    fun overdueAndDueToday_formatSpecStatusTextsAndFullProgress() =
        runTest(mainDispatcherRule.testDispatcher) {
            val overdue = sampleSubscription(
                id = "sub-overdue",
                cycleStartDate = LocalDate.of(2026, 11, 23),
                paidUntil = LocalDate.of(2026, 12, 23),
            )
            val dueToday = sampleSubscription(
                id = "sub-today",
                cycleStartDate = LocalDate.of(2026, 11, 26),
                paidUntil = LocalDate.of(2026, 12, 26),
            )
            val repo = FakeSubscriptionRepository(
                initialSubscriptions = listOf(overdue, dueToday),
                today = today,
            )

            val overdueVm = SubscriptionDetailsViewModel(
                subscriptionId = overdue.id,
                subscriptionRepository = repo,
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )
            val job1 = backgroundScope.launch { overdueVm.uiState.collect {} }
            advanceUntilIdle()
            val overdueState = overdueVm.uiState.value as SubscriptionDetailsUiState.Content
            assertEquals("−3 дн.", overdueState.headline)
            assertEquals("Просрочено на 3 дн.", overdueState.statusText)
            assertEquals(PaymentStatus.OVERDUE, overdueState.status)
            assertEquals(1.0f, overdueState.progress, 0.0001f)
            job1.cancel()

            val todayVm = SubscriptionDetailsViewModel(
                subscriptionId = dueToday.id,
                subscriptionRepository = repo,
                settingsRepository = FakeSettingsRepository(),
                today = { today },
            )
            val job2 = backgroundScope.launch { todayVm.uiState.collect {} }
            advanceUntilIdle()
            val todayState = todayVm.uiState.value as SubscriptionDetailsUiState.Content
            assertEquals("Сегодня", todayState.headline)
            assertEquals("Срок оплаты сегодня", todayState.statusText)
            assertEquals(PaymentStatus.DUE_TODAY, todayState.status)
            assertEquals(1.0f, todayState.progress, 0.0001f)
            job2.cancel()
        }
}
