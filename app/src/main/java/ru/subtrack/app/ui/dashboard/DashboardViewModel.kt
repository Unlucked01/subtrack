package ru.subtrack.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.SubscriptionStatusCalculator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class DashboardItem(
    val id: String,
    val name: String,
    val planName: String,
    val amountText: String,
    val rubEquivalentText: String?,
    val status: PaymentStatus,
    val statusText: String,
    val dueDateText: String,
    val daysLeft: Long,
)

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data object Empty : DashboardUiState
    data class Content(
        val items: List<DashboardItem>,
        val monthlySummaryText: String,
        val monthlyOriginalSummaryText: String?,
        val activeCountText: String,
        val nearestLabel: String,
    ) : DashboardUiState
}

sealed interface DashboardEvent {
    data class OnSubscriptionClick(val subscriptionId: String) : DashboardEvent
    data object OnAddClick : DashboardEvent
    data object OnSettingsClick : DashboardEvent
}

sealed interface DashboardEffect {
    data class NavigateToDetails(val subscriptionId: String) : DashboardEffect
    data object NavigateToCreate : DashboardEffect
    data object NavigateToSettings : DashboardEffect
}

class DashboardViewModel(
    subscriptionRepository: SubscriptionRepository,
    settingsRepository: SettingsRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _effects = Channel<DashboardEffect>(Channel.BUFFERED)
    val effects: Flow<DashboardEffect> = _effects.receiveAsFlow()

    val uiState: StateFlow<DashboardUiState> = combine(
        subscriptionRepository.observeAll(),
        settingsRepository.settings,
    ) { subscriptions, settings ->
        mapToUiState(
            subscriptions = subscriptions,
            exchangeRates = settings.exchangeRates,
            currentDate = today(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState.Loading,
    )

    fun onEvent(event: DashboardEvent) {
        viewModelScope.launch {
            when (event) {
                is DashboardEvent.OnSubscriptionClick -> {
                    _effects.send(DashboardEffect.NavigateToDetails(event.subscriptionId))
                }
                DashboardEvent.OnAddClick -> {
                    _effects.send(DashboardEffect.NavigateToCreate)
                }
                DashboardEvent.OnSettingsClick -> {
                    _effects.send(DashboardEffect.NavigateToSettings)
                }
            }
        }
    }

    private fun mapToUiState(
        subscriptions: List<Subscription>,
        exchangeRates: ExchangeRates,
        currentDate: LocalDate,
    ): DashboardUiState {
        if (subscriptions.isEmpty()) return DashboardUiState.Empty

        val sorted = subscriptions.sortedWith(
            compareBy<Subscription> { it.paidUntil }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )

        val items = sorted.map { subscription ->
            val snapshot = SubscriptionStatusCalculator.snapshot(subscription, currentDate)
            val rubEquivalentText = if (subscription.currency == CurrencyCode.RUB) {
                null
            } else {
                val rubMinor = exchangeRates.convertToRubMinor(
                    amountMinor = subscription.amountMinor,
                    currency = subscription.currency,
                )
                Formatting.formatRubEstimate(rubMinor)
            }
            DashboardItem(
                id = subscription.id,
                name = subscription.name,
                planName = subscription.planName,
                amountText = Formatting.formatMoney(subscription.amountMinor, subscription.currency),
                rubEquivalentText = rubEquivalentText,
                status = snapshot.status,
                statusText = Formatting.formatStatusRow(snapshot.daysLeft, snapshot.status),
                dueDateText = "до ${formatCompactDate(subscription.paidUntil, currentDate)}",
                daysLeft = snapshot.daysLeft,
            )
        }

        val summary = SubscriptionStatusCalculator.monthlySummary(sorted, exchangeRates)
        val nearest = sorted.first()
        val nearestLabel = "${nearest.name} · ${formatCompactDate(nearest.paidUntil, currentDate)}"

        return DashboardUiState.Content(
            items = items,
            monthlySummaryText = Formatting.formatMonthlyRubSummary(summary),
            monthlyOriginalSummaryText = Formatting.formatOriginalCurrenciesBreakdown(summary),
            activeCountText = formatActiveCount(sorted.size),
            nearestLabel = nearestLabel,
        )
    }

    private fun formatActiveCount(count: Int): String {
        val mod100 = count % 100
        val mod10 = count % 10
        val word = if (mod10 == 1 && mod100 != 11) "активная" else "активных"
        return "$count $word"
    }
}

private val COMPACT_RUSSIAN_MONTHS = arrayOf(
    "янв",
    "фев",
    "мар",
    "апр",
    "мая",
    "июн",
    "июл",
    "авг",
    "сен",
    "окт",
    "ноя",
    "дек",
)

internal fun formatCompactDate(date: LocalDate, referenceDate: LocalDate): String {
    val month = COMPACT_RUSSIAN_MONTHS[date.monthValue - 1]
    val daysDiff = abs(ChronoUnit.DAYS.between(referenceDate, date))
    return if (date.year == referenceDate.year || daysDiff < 300L) {
        "${date.dayOfMonth} $month"
    } else {
        "${date.dayOfMonth} $month ${date.year}"
    }
}
