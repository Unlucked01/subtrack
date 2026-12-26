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
    fun createDefaults_selectsClaudePolandProAndHidesCustomAmountFields() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            val state = viewModel.uiState.value

            assertFalse(state.isEditing)
            assertEquals(ServicePreset.CLAUDE, state.preset)
            assertEquals("claude_pro", state.selectedTierId)
            assertEquals("Claude", state.name)
            assertEquals("Pro", state.planName)
            assertEquals("22,14", state.amountInput)
            assertEquals(CurrencyCode.EUR, state.currency)
            assertFalse(state.showCustomAmountFields)
            assertEquals("≈ 2\u00A0214 ₽", state.rubEstimateText)
            assertEquals(today.plusMonths(1), state.paidUntil)
            assertTrue(state.remind3Days)
            assertTrue(state.remind1Day)
            assertTrue(state.remindOnDueDate)
        }

    @Test
    fun presetAndTierSwitching_appliesPolandPricesAndSupportsCustomAmountToggle() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            // Claude Max 5x and Max 20x
            viewModel.onEvent(SubscriptionEditorEvent.OnPlanTierSelected("claude_max_5x"))
            assertEquals("Max 5x", viewModel.uiState.value.planName)
            assertEquals("110,70", viewModel.uiState.value.amountInput)
            assertEquals(CurrencyCode.EUR, viewModel.uiState.value.currency)

            viewModel.onEvent(SubscriptionEditorEvent.OnPlanTierSelected("claude_max_20x"))
            assertEquals("Max 20x", viewModel.uiState.value.planName)
            assertEquals("221,40", viewModel.uiState.value.amountInput)

            // Switch to ChatGPT -> Plus 99,99 PLN, then Pro 200 999,99 PLN
            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CHATGPT))
            assertEquals("chatgpt_plus", viewModel.uiState.value.selectedTierId)
            assertEquals("ChatGPT", viewModel.uiState.value.name)
            assertEquals("Plus", viewModel.uiState.value.planName)
            assertEquals("99,99", viewModel.uiState.value.amountInput)
            assertEquals(CurrencyCode.PLN, viewModel.uiState.value.currency)
            assertEquals("≈ 2\u00A0200 ₽", viewModel.uiState.value.rubEstimateText)

            viewModel.onEvent(SubscriptionEditorEvent.OnPlanTierSelected("chatgpt_pro_200"))
            assertEquals("Pro 200", viewModel.uiState.value.planName)
            assertEquals("999,99", viewModel.uiState.value.amountInput)

            // Switch to Gemini -> AI Pro 97,99 PLN, then AI Ultra 20x 979,99 PLN
            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.GEMINI))
            assertEquals("gemini_ai_pro", viewModel.uiState.value.selectedTierId)
            assertEquals("Gemini", viewModel.uiState.value.name)
            assertEquals("AI Pro", viewModel.uiState.value.planName)
            assertEquals("97,99", viewModel.uiState.value.amountInput)
            assertEquals(CurrencyCode.PLN, viewModel.uiState.value.currency)

            viewModel.onEvent(SubscriptionEditorEvent.OnPlanTierSelected("gemini_ai_ultra_20x"))
            assertEquals("AI Ultra 20x", viewModel.uiState.value.planName)
            assertEquals("979,99", viewModel.uiState.value.amountInput)

            // Tap custom tier chip -> opens custom amount input while preserving provider
            viewModel.onEvent(SubscriptionEditorEvent.OnPlanTierSelected(null))
            assertNull(viewModel.uiState.value.selectedTierId)
            assertTrue(viewModel.uiState.value.showCustomAmountFields)
            viewModel.onEvent(SubscriptionEditorEvent.OnCurrencySelected(CurrencyCode.RUB))
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("2500"))
            assertEquals("2500", viewModel.uiState.value.amountInput)
            assertNull(viewModel.uiState.value.rubEstimateText)

            // Switch to CUSTOM service -> clears name/plan/amount, defaults to RUB
            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CUSTOM))
            assertEquals("", viewModel.uiState.value.name)
            assertEquals("", viewModel.uiState.value.amountInput)
            assertEquals(CurrencyCode.RUB, viewModel.uiState.value.currency)
            assertTrue(viewModel.uiState.value.showCustomAmountFields)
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
    fun amountWithComma_savesExactMinorUnitsMonthlyAndRespectsFieldLengthLimits() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repo = FakeSubscriptionRepository(today = today)
            val viewModel = createViewModel(repo = repo)

            viewModel.onEvent(SubscriptionEditorEvent.OnPresetSelected(ServicePreset.CUSTOM))
            viewModel.onEvent(SubscriptionEditorEvent.OnNameChange("A".repeat(80)))
            viewModel.onEvent(SubscriptionEditorEvent.OnPlanNameChange("B".repeat(60)))
            viewModel.onEvent(SubscriptionEditorEvent.OnRecipientNoteChange("C".repeat(150)))
            viewModel.onEvent(SubscriptionEditorEvent.OnCurrencySelected(CurrencyCode.PLN))
            viewModel.onEvent(SubscriptionEditorEvent.OnAmountChange("99,99"))
            viewModel.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()

            val saved = repo.saveCalls.single()
            assertEquals(9_999L, saved.amountMinor)
            assertEquals(CurrencyCode.PLN, saved.currency)
            assertEquals(BillingPeriod.MONTHLY, saved.billingPeriod)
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
    fun editMode_matchesTier_preservesAnchorWhenDateUnchanged_updatesAnchorWhenChanged_andDeletes() =
        runTest(mainDispatcherRule.testDispatcher) {
            val existing = sampleSubscription(
                id = "sub-edit",
                preset = ServicePreset.CLAUDE,
                name = "Claude",
                planName = "Pro",
                amountMinor = 2_214L,
                currency = CurrencyCode.EUR,
                cycleStartDate = LocalDate.of(2026, 1, 31),
                paidUntil = LocalDate.of(2026, 2, 28),
                billingAnchorDay = 31,
            )
            val repo = FakeSubscriptionRepository(initialSubscriptions = listOf(existing), today = today)

            // 1. Edit without changing paidUntil -> recognizes claude_pro tier and preserves anchor == 31
            val vm1 = createViewModel(subscriptionId = existing.id, repo = repo)
            advanceUntilIdle()
            assertTrue(vm1.uiState.value.isEditing)
            assertEquals("claude_pro", vm1.uiState.value.selectedTierId)
            assertEquals("22,14", vm1.uiState.value.amountInput)

            vm1.onEvent(SubscriptionEditorEvent.OnPlanTierSelected("claude_max_5x"))
            vm1.onEvent(SubscriptionEditorEvent.OnSaveClick)
            advanceUntilIdle()
            assertEquals(31, repo.getById(existing.id)!!.billingAnchorDay)
            assertEquals("Max 5x", repo.getById(existing.id)!!.planName)
            assertEquals(11_070L, repo.getById(existing.id)!!.amountMinor)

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
