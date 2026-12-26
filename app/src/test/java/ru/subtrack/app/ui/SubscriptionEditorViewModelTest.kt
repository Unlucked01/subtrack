package ru.subtrack.app.ui

import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.ui.editor.SubscriptionEditorEffect
import ru.subtrack.app.ui.editor.SubscriptionEditorEvent
import ru.subtrack.app.ui.editor.SubscriptionEditorViewModel
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 26)
    private val nowMillis = 1_798_272_000_000L

    @Test
    fun createDefaults_selectsClaudeWith2200RubMonthlyAndAllRemindersOn() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            val state = viewModel.uiState.value

            assertFalse(state.isEditing)
            assertEquals(ServicePreset.CLAUDE, state.preset)
            assertEquals("Claude", state.name)
            assertEquals("Pro", state.planName)
            assertEquals("2200", state.amountInput)
            assertEquals(CurrencyCode.RUB, state.currency)
            assertEquals(BillingPeriod.MONTHLY, state.billingPeriod)
            assertEquals(today.plusMonths(1), state.paidUntil)
            assertTrue(state.remind3Days)
            assertTrue(state.remind1Day)
            assertTrue(state.remindOnDueDate)
        }

    @Test
    fun presetSwitching_updatesDefaultsUnlessUserManuallyEditedAmount() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CHATGPT))
            assertEquals(ServicePreset.CHATGPT, viewModel.uiState.value.preset)
            assertEquals("ChatGPT", viewModel.uiState.value.name)
            assertEquals("Plus", viewModel.uiState.value.planName)
            assertEquals("2200", viewModel.uiState.value.amountInput)
            assertEquals(CurrencyCode.RUB, viewModel.uiState.value.currency)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.GEMINI))
            assertEquals("Gemini", viewModel.uiState.value.name)
            assertEquals("AI Pro", viewModel.uiState.value.planName)
            assertEquals("2200", viewModel.uiState.value.amountInput)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CUSTOM))
            assertEquals("", viewModel.uiState.value.name)
            assertEquals("", viewModel.uiState.value.amountInput)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CLAUDE))
            assertEquals("2200", viewModel.uiState.value.amountInput)

            // User edits amount manually -> switching presets preserves the entered amount
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("2500"))
            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CHATGPT))
            assertEquals("ChatGPT", viewModel.uiState.value.name)
            assertEquals("2500", viewModel.uiState.value.amountInput)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.GEMINI))
            assertEquals("Gemini", viewModel.uiState.value.name)
            assertEquals("2500", viewModel.uiState.value.amountInput)
        }

    @Test
    fun customWithEmptyNameOrInvalidAmount_showsValidationErrorsAndDoesNotSave() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo = FakeSubscriptionRepository(today = today)
            val viewModel = createViewModel(repo = repo)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CUSTOM))
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("0"))
            viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            assertNotNull(viewModel.uiState.value.nameError)
            assertNotNull(viewModel.uiState.value.amountError)
            assertTrue(repo.saveCalls.isEmpty())

            viewModel.onEvent(SubscriptionEditorEvent.OnNameChange("VPN"))
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("-5"))
            viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.nameError)
            assertNotNull(viewModel.uiState.value.amountError)
            assertTrue(repo.saveCalls.isEmpty())
        }

    @Test
    fun amountWithComma_savesExactMinorUnitsAndRespectsFieldLengthLimits() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo = FakeSubscriptionRepository(today = today)
            val viewModel = createViewModel(repo = repo)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CUSTOM))
            viewModel.onEvent(SubscriptionEditorEvent.OnNameChange("A".repeat(80)))
            viewModel.onEvent(SubscriptionEditorEvent.OnPlanNameChange("B".repeat(60)))
            viewModel.onEvent(SubscriptionEditorEvent.OnRecipientNoteChange("C".repeat(150)))
            viewModel.onEvent(SubscriptionEditorEvent.OnCurrencySelected(CurrencyCode.USD))
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("19,99"))
            viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            val saved = repo.saveCalls.single()
            assertEquals(1999L, saved.amountMinor)
            assertEquals(CurrencyCode.USD, saved.currency)
            assertEquals(60, saved.name.length)
            assertEquals(40, saved.planName.length)
            assertEquals(120, saved.recipientNote.length)
        }

    @Test
    fun firstSubscriptionWithReminders_requestsNotificationPermission_secondDoesNot() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo = FakeSubscriptionRepository(today = today)
            val settingsRepo = FakeSettingsRepository(
                AppSettings(notificationPermissionRequested = false),
            )
            val notifications = FakeNotificationDisplayer(permissionGranted = false)

            val firstVm = createViewModel(
                repo = repo,
                settingsRepo = settingsRepo,
                notifications = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )
            firstVm.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            val firstEffect = firstVm.effects.first() as SubscriptionEditorEffect.Saved
            assertTrue(firstEffect.shouldRequestNotificationPermission)
            assertTrue(settingsRepo.getCurrent().notificationPermissionRequested)

            val secondVm = createViewModel(
                repo = repo,
                settingsRepo = settingsRepo,
                notifications = notifications,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )
            secondVm.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CHATGPT))
            secondVm.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            val secondEffect = secondVm.effects.first() as SubscriptionEditorEffect.Saved
            assertFalse(secondEffect.shouldRequestNotificationPermission)
        }

    @Test
    fun editMode_preservesAnchorWhenDateUnchanged_updatesAnchorWhenChanged_andDeletes() =
        runTest(mainDispatcherRule.testDispatcher) {
            val existing = sampleSubscription(
                id = "sub-edit",
                name = "Claude",
                cycleStartDate = LocalDate.of(2026, 1, 31),
                paidUntil = LocalDate.of(2026, 2, 28),
                billingAnchorDay = 31,
            )
            val repo = FakeSubscriptionRepository(initialSubscriptions = listOf(existing), today = today)

            // 1. Edit without changing paidUntil -> preserves billingAnchorDay == 31
            val vm1 = createViewModel(subscriptionId = existing.id, repo = repo)
            advanceUntilIdle()
            assertTrue(vm1.uiState.value.isEditing)
            assertEquals("2200", vm1.uiState.value.amountInput)

            vm1.onEvent(SubscriptionEditorEvent.OnPlanNameChange("Max"))
            vm1.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()
            assertEquals(31, repo.getById(existing.id)!!.billingAnchorDay)
            assertEquals("Max", repo.getById(existing.id)!!.planName)

            // 2. Edit with changed paidUntil -> updates billingAnchorDay to new dayOfMonth
            val vm2 = createViewModel(subscriptionId = existing.id, repo = repo)
            advanceUntilIdle()
            vm2.onEvent(SubscriptionEditorEvent.OnPaidUntilSelected(LocalDate.of(2026, 3, 15)))
            vm2.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()
            assertEquals(15, repo.getById(existing.id)!!.billingAnchorDay)
            assertEquals(LocalDate.of(2026, 3, 15), repo.getById(existing.id)!!.paidUntil)

            // 3. Delete emits Deleted and removes from repository
            val vm3 = createViewModel(subscriptionId = existing.id, repo = repo)
            advanceUntilIdle()
            vm3.onEvent(SubscriptionEditorEvent.OnDeleteClick)
            assertTrue(vm3.uiState.value.showDeleteConfirm)
            vm3.onEvent(SubscriptionEditorEvent.OnConfirmDelete)
            advanceUntilIdle()

            assertEquals(SubscriptionEditorEffect.Deleted, vm3.effects.first())
            assertNull(repo.getById(existing.id))
        }

    @Test
    fun save_preventsDoubleSubmitWhileSaving() = runTest(mainDispatcherRule.testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeSubscriptionRepository(today = today).apply {
            onBeforeSave = { gate.await() }
        }
        val viewModel = createViewModel(repo = repo)

        viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
        viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repo.saveCalls.size)
    }

    @Test
    fun firstSubscription_skipsNotificationPermissionWhenRemindersDisabledOrBelowApi33() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo1 = FakeSubscriptionRepository(today = today)
            val vmNoReminders = createViewModel(
                repo = repo1,
                settingsRepo = FakeSettingsRepository(AppSettings(notificationPermissionRequested = false)),
                notifications = FakeNotificationDisplayer(permissionGranted = false),
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            )
            vmNoReminders.onEvent(SubscriptionEditorEvent.OnToggleRemind3Days)
            vmNoReminders.onEvent(SubscriptionEditorEvent.OnToggleRemind1Day)
            vmNoReminders.onEvent(SubscriptionEditorEvent.OnToggleRemindOnDueDate)
            vmNoReminders.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()
            val effect1 = vmNoReminders.effects.first() as SubscriptionEditorEffect.Saved
            assertFalse(effect1.shouldRequestNotificationPermission)

            val repo2 = FakeSubscriptionRepository(today = today)
            val vmApi32 = createViewModel(
                repo = repo2,
                settingsRepo = FakeSettingsRepository(AppSettings(notificationPermissionRequested = false)),
                notifications = FakeNotificationDisplayer(permissionGranted = false),
                sdkInt = Build.VERSION_CODES.S_V2,
            )
            vmApi32.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()
            val effect2 = vmApi32.effects.first() as SubscriptionEditorEffect.Saved
            assertFalse(effect2.shouldRequestNotificationPermission)
        }

    @Test
    fun editMode_missingSubscriptionNavigatesBack() = runTest(mainDispatcherRule.testDispatcher) {
        val viewModel = createViewModel(subscriptionId = "nonexistent")
        advanceUntilIdle()

        assertEquals(SubscriptionEditorEffect.NavigateBack, viewModel.effects.first())
    }

    @Test
    fun editMode_missingSubscriptionSaveAndDeleteAreIgnored() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo = FakeSubscriptionRepository(today = today)
            val viewModel = createViewModel(subscriptionId = "nonexistent", repo = repo)
            advanceUntilIdle()

            assertEquals(SubscriptionEditorEffect.NavigateBack, viewModel.effects.first())

            viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
            viewModel.onEvent(SubscriptionEditorEvent.OnConfirmDelete)
            advanceUntilIdle()

            assertTrue(repo.saveCalls.isEmpty())
            assertTrue(repo.deletedIds.isEmpty())
            assertTrue(repo.getAll().isEmpty())
        }

    private fun createViewModel(
        subscriptionId: String? = null,
        repo: FakeSubscriptionRepository = FakeSubscriptionRepository(today = today),
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
        notifications: FakeNotificationDisplayer = FakeNotificationDisplayer(permissionGranted = true),
        sdkInt: Int = Build.VERSION_CODES.TIRAMISU,
    ): SubscriptionEditorViewModel = SubscriptionEditorViewModel(
        subscriptionId = subscriptionId,
        subscriptionRepository = repo,
        settingsRepository = settingsRepo,
        notificationDisplayer = notifications,
        today = { today },
        nowMillis = { nowMillis },
        sdkInt = sdkInt,
    )
}
