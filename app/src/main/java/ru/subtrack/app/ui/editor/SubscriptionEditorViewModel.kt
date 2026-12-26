package ru.subtrack.app.ui.editor

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.BillingDateCalculator
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.notifications.ReminderPlanner
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer
import java.time.LocalDate
import java.util.UUID

data class SubscriptionEditorUiState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val preset: ServicePreset = ServicePreset.CLAUDE,
    val selectedTierId: String? = ServicePreset.CLAUDE.defaultTierId,
    val name: String = ServicePreset.CLAUDE.defaultName,
    val planName: String = ServicePreset.CLAUDE.defaultPlan,
    val amountInput: String = ServicePreset.CLAUDE.defaultAmountMinor
        ?.let(Formatting::formatAmountForInput).orEmpty(),
    val currency: CurrencyCode = ServicePreset.CLAUDE.defaultCurrency,
    val exchangeRates: ExchangeRates = ExchangeRates(),
    val paidUntil: LocalDate = LocalDate.now().plusMonths(1),
    val recipientNote: String = "",
    val remind3Days: Boolean = true,
    val remind1Day: Boolean = true,
    val remindOnDueDate: Boolean = true,
    val nameError: String? = null,
    val amountError: String? = null,
    val showDatePicker: Boolean = false,
    val showDeleteConfirm: Boolean = false,
) {
    val showNameAndPlanFields: Boolean
        get() = isEditing || preset == ServicePreset.CUSTOM

    val showCustomAmountFields: Boolean
        get() = preset == ServicePreset.CUSTOM || selectedTierId == null

    val rubEstimateText: String?
        get() {
            if (currency == CurrencyCode.RUB) return null
            val minor = Formatting.parseAmountToMinor(amountInput) ?: return null
            val rubMinor = exchangeRates.convertToRubMinor(minor, currency)
            return Formatting.formatRubEstimate(rubMinor)
        }
}

sealed interface SubscriptionEditorEvent {
    data object OnCancelClick : SubscriptionEditorEvent
    data class OnPresetSelected(val preset: ServicePreset) : SubscriptionEditorEvent
    data class OnPlanTierSelected(val tierId: String?) : SubscriptionEditorEvent
    data class OnNameChange(val value: String) : SubscriptionEditorEvent
    data class OnPlanNameChange(val value: String) : SubscriptionEditorEvent
    data class OnAmountChange(val value: String) : SubscriptionEditorEvent
    data class OnCurrencySelected(val currency: CurrencyCode) : SubscriptionEditorEvent
    data object OnOpenDatePicker : SubscriptionEditorEvent
    data object OnDismissDatePicker : SubscriptionEditorEvent
    data class OnPaidUntilSelected(val date: LocalDate) : SubscriptionEditorEvent
    data class OnRecipientNoteChange(val value: String) : SubscriptionEditorEvent
    data object OnToggleRemind3Days : SubscriptionEditorEvent
    data object OnToggleRemind1Day : SubscriptionEditorEvent
    data object OnToggleRemindOnDueDate : SubscriptionEditorEvent
    data object OnSaveClick : SubscriptionEditorEvent
    data object OnDeleteClick : SubscriptionEditorEvent
    data object OnDismissDeleteConfirm : SubscriptionEditorEvent
    data object OnConfirmDelete : SubscriptionEditorEvent
}

sealed interface SubscriptionEditorEffect {
    data object NavigateBack : SubscriptionEditorEffect
    data class Saved(
        val subscription: Subscription,
        val shouldRequestNotificationPermission: Boolean,
    ) : SubscriptionEditorEffect
    data object Deleted : SubscriptionEditorEffect
}

class SubscriptionEditorViewModel(
    private val subscriptionId: String?,
    private val subscriptionRepository: SubscriptionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationDisplayer: SubscriptionNotificationDisplayer,
    private val today: () -> LocalDate = LocalDate::now,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private var originalSubscription: Subscription? = null

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<SubscriptionEditorUiState> = _uiState.asStateFlow()

    private val _effects = Channel<SubscriptionEditorEffect>(Channel.BUFFERED)
    val effects: Flow<SubscriptionEditorEffect> = _effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(exchangeRates = settings.exchangeRates) }
            }
        }
        if (subscriptionId != null) {
            loadSubscription(subscriptionId)
        }
    }

    fun onEvent(event: SubscriptionEditorEvent) {
        when (event) {
            SubscriptionEditorEvent.OnCancelClick -> {
                viewModelScope.launch { _effects.send(SubscriptionEditorEffect.NavigateBack) }
            }
            is SubscriptionEditorEvent.OnPresetSelected -> handlePresetSelected(event.preset)
            is SubscriptionEditorEvent.OnPlanTierSelected -> handlePlanTierSelected(event.tierId)
            is SubscriptionEditorEvent.OnNameChange -> {
                _uiState.update {
                    it.copy(
                        name = event.value.take(MAX_NAME_LENGTH),
                        nameError = null,
                    )
                }
            }
            is SubscriptionEditorEvent.OnPlanNameChange -> {
                _uiState.update {
                    it.copy(
                        planName = event.value.take(MAX_PLAN_NAME_LENGTH),
                        selectedTierId = null,
                    )
                }
            }
            is SubscriptionEditorEvent.OnAmountChange -> {
                _uiState.update {
                    it.copy(
                        amountInput = event.value,
                        selectedTierId = null,
                        amountError = null,
                    )
                }
            }
            is SubscriptionEditorEvent.OnCurrencySelected -> {
                _uiState.update {
                    it.copy(
                        currency = event.currency,
                        selectedTierId = null,
                    )
                }
            }
            SubscriptionEditorEvent.OnOpenDatePicker -> {
                _uiState.update { it.copy(showDatePicker = true) }
            }
            SubscriptionEditorEvent.OnDismissDatePicker -> {
                _uiState.update { it.copy(showDatePicker = false) }
            }
            is SubscriptionEditorEvent.OnPaidUntilSelected -> {
                _uiState.update { it.copy(paidUntil = event.date, showDatePicker = false) }
            }
            is SubscriptionEditorEvent.OnRecipientNoteChange -> {
                _uiState.update {
                    it.copy(recipientNote = event.value.take(MAX_RECIPIENT_NOTE_LENGTH))
                }
            }
            SubscriptionEditorEvent.OnToggleRemind3Days -> {
                _uiState.update { it.copy(remind3Days = !it.remind3Days) }
            }
            SubscriptionEditorEvent.OnToggleRemind1Day -> {
                _uiState.update { it.copy(remind1Day = !it.remind1Day) }
            }
            SubscriptionEditorEvent.OnToggleRemindOnDueDate -> {
                _uiState.update { it.copy(remindOnDueDate = !it.remindOnDueDate) }
            }
            SubscriptionEditorEvent.OnSaveClick -> handleSave()
            SubscriptionEditorEvent.OnDeleteClick -> {
                if (_uiState.value.isEditing) {
                    _uiState.update { it.copy(showDeleteConfirm = true) }
                }
            }
            SubscriptionEditorEvent.OnDismissDeleteConfirm -> {
                _uiState.update { it.copy(showDeleteConfirm = false) }
            }
            SubscriptionEditorEvent.OnConfirmDelete -> handleConfirmDelete()
        }
    }

    private fun initialState(): SubscriptionEditorUiState {
        val currentDate = today()
        val defaultPreset = ServicePreset.CLAUDE
        val defaultTier = defaultPreset.defaultTier
        return SubscriptionEditorUiState(
            isEditing = subscriptionId != null,
            isLoading = subscriptionId != null,
            preset = defaultPreset,
            selectedTierId = defaultTier?.id,
            name = defaultPreset.defaultName,
            planName = defaultTier?.planName.orEmpty(),
            amountInput = defaultTier?.amountMinor?.let(Formatting::formatAmountForInput).orEmpty(),
            currency = defaultTier?.currency ?: CurrencyCode.RUB,
            paidUntil = currentDate.plusMonths(1),
            recipientNote = "",
            remind3Days = true,
            remind1Day = true,
            remindOnDueDate = true,
        )
    }

    private fun loadSubscription(id: String) {
        viewModelScope.launch {
            val existing = subscriptionRepository.getById(id)
            if (existing == null) {
                _uiState.update { it.copy(isLoading = false) }
                _effects.send(SubscriptionEditorEffect.NavigateBack)
                return@launch
            }
            originalSubscription = existing
            val matchedTier = existing.preset.findMatchingTier(
                planName = existing.planName,
                amountMinor = existing.amountMinor,
                currency = existing.currency,
            )
            _uiState.update {
                it.copy(
                    isEditing = true,
                    isLoading = false,
                    preset = existing.preset,
                    selectedTierId = matchedTier?.id,
                    name = existing.name,
                    planName = existing.planName,
                    amountInput = Formatting.formatAmountForInput(existing.amountMinor),
                    currency = existing.currency,
                    paidUntil = existing.paidUntil,
                    recipientNote = existing.recipientNote,
                    remind3Days = existing.remind3Days,
                    remind1Day = existing.remind1Day,
                    remindOnDueDate = existing.remindOnDueDate,
                )
            }
        }
    }

    private fun handlePresetSelected(newPreset: ServicePreset) {
        _uiState.update { state ->
            if (state.preset == newPreset) return@update state
            val defaultTier = newPreset.defaultTier
            if (state.isEditing) {
                state.copy(
                    preset = newPreset,
                    selectedTierId = null,
                )
            } else if (defaultTier != null) {
                state.copy(
                    preset = newPreset,
                    selectedTierId = defaultTier.id,
                    name = newPreset.defaultName,
                    planName = defaultTier.planName,
                    amountInput = Formatting.formatAmountForInput(defaultTier.amountMinor),
                    currency = defaultTier.currency,
                    nameError = null,
                    amountError = null,
                )
            } else {
                state.copy(
                    preset = newPreset,
                    selectedTierId = null,
                    name = "",
                    planName = "",
                    amountInput = "",
                    currency = CurrencyCode.RUB,
                    nameError = null,
                    amountError = null,
                )
            }
        }
    }

    private fun handlePlanTierSelected(tierId: String?) {
        _uiState.update { state ->
            val tier = state.preset.tierById(tierId)
            if (tier != null) {
                state.copy(
                    selectedTierId = tier.id,
                    planName = tier.planName,
                    amountInput = Formatting.formatAmountForInput(tier.amountMinor),
                    currency = tier.currency,
                    amountError = null,
                )
            } else {
                state.copy(
                    selectedTierId = null,
                    amountError = null,
                )
            }
        }
    }

    private fun handleSave() {
        val state = _uiState.value
        if (state.isLoading || state.isSaving) return
        if (state.isEditing && originalSubscription == null) return

        val trimmedName = state.name.trim()
        val trimmedPlan = state.planName.trim()
        val trimmedRecipient = state.recipientNote.trim()

        val nameError = when {
            trimmedName.isEmpty() -> "Введите название"
            trimmedName.length > MAX_NAME_LENGTH -> "Не больше $MAX_NAME_LENGTH символов"
            else -> null
        }
        val parsedAmountMinor = Formatting.parseAmountToMinor(state.amountInput)
        val amountError = if (parsedAmountMinor == null) {
            "Введите сумму больше 0"
        } else {
            null
        }

        if (nameError != null || amountError != null) {
            _uiState.update {
                it.copy(
                    nameError = nameError,
                    amountError = amountError,
                )
            }
            return
        }

        val amountMinor = parsedAmountMinor!!
        val currentDate = today()
        val existing = originalSubscription
        val subscription = if (existing != null) {
            val paidUntilChanged = existing.paidUntil != state.paidUntil
            val anchorDay = if (paidUntilChanged) {
                state.paidUntil.dayOfMonth
            } else {
                existing.billingAnchorDay
            }
            val cycleStart = if (paidUntilChanged || existing.billingPeriod != BillingPeriod.MONTHLY) {
                BillingDateCalculator.initialCycleStart(
                    paidUntil = state.paidUntil,
                    period = BillingPeriod.MONTHLY,
                    today = currentDate,
                )
            } else {
                existing.cycleStartDate
            }
            existing.copy(
                preset = state.preset,
                name = trimmedName,
                planName = trimmedPlan.take(MAX_PLAN_NAME_LENGTH),
                amountMinor = amountMinor,
                currency = state.currency,
                billingPeriod = BillingPeriod.MONTHLY,
                cycleStartDate = cycleStart,
                paidUntil = state.paidUntil,
                billingAnchorDay = anchorDay,
                recipientNote = trimmedRecipient.take(MAX_RECIPIENT_NOTE_LENGTH),
                remind3Days = state.remind3Days,
                remind1Day = state.remind1Day,
                remindOnDueDate = state.remindOnDueDate,
            )
        } else {
            Subscription(
                id = idGenerator(),
                preset = state.preset,
                name = trimmedName,
                planName = trimmedPlan.take(MAX_PLAN_NAME_LENGTH),
                amountMinor = amountMinor,
                currency = state.currency,
                billingPeriod = BillingPeriod.MONTHLY,
                cycleStartDate = BillingDateCalculator.initialCycleStart(
                    paidUntil = state.paidUntil,
                    period = BillingPeriod.MONTHLY,
                    today = currentDate,
                ),
                paidUntil = state.paidUntil,
                billingAnchorDay = state.paidUntil.dayOfMonth,
                recipientNote = trimmedRecipient.take(MAX_RECIPIENT_NOTE_LENGTH),
                remind3Days = state.remind3Days,
                remind1Day = state.remind1Day,
                remindOnDueDate = state.remindOnDueDate,
                createdAtEpochMillis = nowMillis(),
            )
        }

        _uiState.update { it.copy(isSaving = true, nameError = null, amountError = null) }
        viewModelScope.launch {
            try {
                val saveResult = subscriptionRepository.save(subscription)
                val hasAnyReminder = subscription.remind3Days ||
                    subscription.remind1Day ||
                    subscription.remindOnDueDate
                val settings = settingsRepository.getCurrent()
                val shouldRequestPermission = ReminderPlanner.shouldRequestNotificationPermission(
                    isFirstSubscription = saveResult.isFirstSubscription,
                    hasAnyReminderEnabled = hasAnyReminder,
                    alreadyRequested = settings.notificationPermissionRequested,
                    alreadyGranted = notificationDisplayer.hasPermission(),
                    sdkInt = sdkInt,
                )

                if (shouldRequestPermission) {
                    settingsRepository.markNotificationPermissionRequested()
                }

                _effects.send(
                    SubscriptionEditorEffect.Saved(
                        subscription = saveResult.subscription,
                        shouldRequestNotificationPermission = shouldRequestPermission,
                    ),
                )
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun handleConfirmDelete() {
        val id = subscriptionId ?: return
        val state = _uiState.value
        if (!state.isEditing || state.isLoading || state.isSaving || originalSubscription == null) return

        _uiState.update { it.copy(isSaving = true, showDeleteConfirm = false) }
        viewModelScope.launch {
            try {
                subscriptionRepository.delete(id)
                _effects.send(SubscriptionEditorEffect.Deleted)
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 60
        const val MAX_PLAN_NAME_LENGTH = 40
        const val MAX_RECIPIENT_NOTE_LENGTH = 120
    }
}
