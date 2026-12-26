package ru.subtrack.app.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.RenewalReceipt
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.BillingDateCalculator
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.SubscriptionStatusCalculator
import ru.subtrack.app.ui.dashboard.formatCompactDate
import java.time.LocalDate
import kotlin.math.abs

sealed interface SubscriptionDetailsUiState {
    data object Loading : SubscriptionDetailsUiState
    data object NotFound : SubscriptionDetailsUiState
    data class Content(
        val subscription: Subscription,
        val subtitle: String,
        val headline: String,
        val statusText: String,
        val status: PaymentStatus,
        val progress: Float,
        val renewButtonLabel: String,
        val recipientNote: String,
        val reminderSummary: String,
        val paymentsCount: Int,
        val payments: List<PaymentEvent>,
        val isRenewing: Boolean = false,
        val isHistorySheetOpen: Boolean = false,
    ) : SubscriptionDetailsUiState
}

sealed interface SubscriptionDetailsEvent {
    data object OnBackClick : SubscriptionDetailsEvent
    data object OnEditClick : SubscriptionDetailsEvent
    data object OnRenewClick : SubscriptionDetailsEvent
    data class UndoRenewal(val receipt: RenewalReceipt) : SubscriptionDetailsEvent
    data object OnAddToCalendarClick : SubscriptionDetailsEvent
    data object OnCalendarLaunchFailed : SubscriptionDetailsEvent
    data object OnOpenHistoryClick : SubscriptionDetailsEvent
    data object OnDismissHistory : SubscriptionDetailsEvent
}

sealed interface SubscriptionDetailsEffect {
    data object NavigateBack : SubscriptionDetailsEffect
    data class NavigateToEdit(val subscriptionId: String) : SubscriptionDetailsEffect
    data class OpenCalendar(
        val subscription: Subscription,
        val hour: Int,
        val minute: Int,
    ) : SubscriptionDetailsEffect
    data class ShowRenewalUndo(
        val message: String,
        val receipt: RenewalReceipt,
    ) : SubscriptionDetailsEffect
    data class ShowMessage(val text: String) : SubscriptionDetailsEffect
}

class SubscriptionDetailsViewModel(
    private val subscriptionId: String,
    private val subscriptionRepository: SubscriptionRepository,
    private val settingsRepository: SettingsRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val isRenewing = MutableStateFlow(false)
    private val isHistorySheetOpen = MutableStateFlow(false)

    private val _effects = Channel<SubscriptionDetailsEffect>(Channel.BUFFERED)
    val effects: Flow<SubscriptionDetailsEffect> = _effects.receiveAsFlow()

    val uiState: StateFlow<SubscriptionDetailsUiState> = combine(
        subscriptionRepository.observeById(subscriptionId),
        subscriptionRepository.observePayments(subscriptionId),
        settingsRepository.settings,
        isRenewing,
        isHistorySheetOpen,
    ) { subscription, payments, settings, renewing, historyOpen ->
        if (subscription == null) {
            SubscriptionDetailsUiState.NotFound
        } else {
            buildContentState(
                subscription = subscription,
                payments = payments,
                exchangeRates = settings.exchangeRates,
                isRenewing = renewing,
                isHistorySheetOpen = historyOpen,
                currentDate = today(),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SubscriptionDetailsUiState.Loading,
    )

    fun onEvent(event: SubscriptionDetailsEvent) {
        when (event) {
            SubscriptionDetailsEvent.OnBackClick -> {
                viewModelScope.launch { _effects.send(SubscriptionDetailsEffect.NavigateBack) }
            }
            SubscriptionDetailsEvent.OnEditClick -> {
                viewModelScope.launch {
                    _effects.send(SubscriptionDetailsEffect.NavigateToEdit(subscriptionId))
                }
            }
            SubscriptionDetailsEvent.OnRenewClick -> handleRenew()
            is SubscriptionDetailsEvent.UndoRenewal -> handleUndoRenewal(event.receipt)
            SubscriptionDetailsEvent.OnAddToCalendarClick -> handleAddToCalendar()
            SubscriptionDetailsEvent.OnCalendarLaunchFailed -> {
                viewModelScope.launch {
                    _effects.send(
                        SubscriptionDetailsEffect.ShowMessage("Не найдено приложение календаря"),
                    )
                }
            }
            SubscriptionDetailsEvent.OnOpenHistoryClick -> {
                isHistorySheetOpen.value = true
            }
            SubscriptionDetailsEvent.OnDismissHistory -> {
                isHistorySheetOpen.value = false
            }
        }
    }

    private fun handleRenew() {
        if (isRenewing.value) return
        isRenewing.value = true
        viewModelScope.launch {
            try {
                val receipt = subscriptionRepository.renew(subscriptionId)
                if (receipt != null) {
                    val formattedDate = Formatting.formatShortDate(
                        date = receipt.newPaidUntil,
                        currentYear = today().year,
                    )
                    _effects.send(
                        SubscriptionDetailsEffect.ShowRenewalUndo(
                            message = "Оплачено до $formattedDate",
                            receipt = receipt,
                        ),
                    )
                } else {
                    _effects.send(
                        SubscriptionDetailsEffect.ShowMessage("Подписка не найдена"),
                    )
                }
            } finally {
                isRenewing.value = false
            }
        }
    }

    private fun handleUndoRenewal(receipt: RenewalReceipt) {
        viewModelScope.launch {
            val reverted = subscriptionRepository.undoRenewal(receipt)
            if (!reverted) {
                _effects.send(
                    SubscriptionDetailsEffect.ShowMessage("Не удалось отменить продление"),
                )
            }
        }
    }

    private fun handleAddToCalendar() {
        viewModelScope.launch {
            val subscription = (uiState.value as? SubscriptionDetailsUiState.Content)?.subscription
                ?: subscriptionRepository.getById(subscriptionId)
                ?: return@launch
            val settings = settingsRepository.getCurrent()
            _effects.send(
                SubscriptionDetailsEffect.OpenCalendar(
                    subscription = subscription,
                    hour = settings.reminderHour,
                    minute = settings.reminderMinute,
                ),
            )
        }
    }

    private fun buildContentState(
        subscription: Subscription,
        payments: List<PaymentEvent>,
        exchangeRates: ExchangeRates,
        isRenewing: Boolean,
        isHistorySheetOpen: Boolean,
        currentDate: LocalDate,
    ): SubscriptionDetailsUiState.Content {
        val snapshot = SubscriptionStatusCalculator.snapshot(subscription, currentDate)
        val nextRenewal = BillingDateCalculator.calculateRenewal(
            paidUntil = subscription.paidUntil,
            period = subscription.billingPeriod,
            anchorDay = subscription.billingAnchorDay,
            today = currentDate,
        )
        val periodText = when (subscription.billingPeriod) {
            BillingPeriod.MONTHLY -> "раз в месяц"
            BillingPeriod.YEARLY -> "раз в год"
        }
        val priceText = Formatting.formatMoney(subscription.amountMinor, subscription.currency)
        val rubPart = if (subscription.currency == CurrencyCode.RUB) {
            ""
        } else {
            val rubMinor = exchangeRates.convertToRubMinor(
                amountMinor = subscription.amountMinor,
                currency = subscription.currency,
            )
            " (${Formatting.formatRubEstimate(rubMinor)})"
        }
        val subtitle = "$priceText$rubPart · $periodText"
        val statusText = when (snapshot.status) {
            PaymentStatus.OVERDUE -> "Просрочено на ${abs(snapshot.daysLeft)} дн."
            PaymentStatus.DUE_TODAY -> "Срок оплаты сегодня"
            PaymentStatus.DUE_SOON,
            PaymentStatus.PAID,
            -> "Оплачено до ${Formatting.formatShortDate(subscription.paidUntil, currentDate.year)}"
        }
        val renewDateLabel = formatCompactDate(nextRenewal.newPaidUntil, currentDate)

        return SubscriptionDetailsUiState.Content(
            subscription = subscription,
            subtitle = subtitle,
            headline = Formatting.formatCountdownHeadline(snapshot.daysLeft, snapshot.status),
            statusText = statusText,
            status = snapshot.status,
            progress = snapshot.progress,
            renewButtonLabel = "Оплатил · продлить до $renewDateLabel",
            recipientNote = subscription.recipientNote,
            reminderSummary = Formatting.formatReminderSummary(
                remind3Days = subscription.remind3Days,
                remind1Day = subscription.remind1Day,
                remindOnDueDate = subscription.remindOnDueDate,
            ),
            paymentsCount = payments.size,
            payments = payments,
            isRenewing = isRenewing,
            isHistorySheetOpen = isHistorySheetOpen,
        )
    }
}
