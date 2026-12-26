package ru.subtrack.app.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object SubscriptionStatusCalculator {

    fun snapshot(subscription: Subscription, today: LocalDate): SubscriptionSnapshot {
        val daysLeft = ChronoUnit.DAYS.between(today, subscription.paidUntil)
        val status = when {
            daysLeft < 0L -> PaymentStatus.OVERDUE
            daysLeft == 0L -> PaymentStatus.DUE_TODAY
            daysLeft <= 3L -> PaymentStatus.DUE_SOON
            else -> PaymentStatus.PAID
        }
        val progress = if (status == PaymentStatus.OVERDUE || status == PaymentStatus.DUE_TODAY) {
            1.0f
        } else {
            val totalDays = maxOf(
                1L,
                ChronoUnit.DAYS.between(subscription.cycleStartDate, subscription.paidUntil),
            )
            val elapsedDays = ChronoUnit.DAYS.between(subscription.cycleStartDate, today)
                .coerceIn(0L, totalDays)
            elapsedDays.toFloat() / totalDays.toFloat()
        }
        return SubscriptionSnapshot(
            daysLeft = daysLeft,
            status = status,
            progress = progress,
        )
    }

    fun monthlySummary(
        subscriptions: List<Subscription>,
        exchangeRates: ExchangeRates = ExchangeRates(),
    ): MonthlySummary {
        if (subscriptions.isEmpty()) {
            return MonthlySummary(
                totals = emptyList(),
                hasApproximateYearly = false,
                totalRubMinor = 0L,
                hasForeignCurrency = false,
            )
        }
        val totalsByCurrency = mutableMapOf<CurrencyCode, Long>()
        var hasYearly = false
        var hasForeign = false
        var totalRubMinor = 0L
        for (subscription in subscriptions) {
            val monthlyAmount = when (subscription.billingPeriod) {
                BillingPeriod.MONTHLY -> subscription.amountMinor
                BillingPeriod.YEARLY -> {
                    hasYearly = true
                    (subscription.amountMinor + 6L) / 12L
                }
            }
            if (subscription.currency != CurrencyCode.RUB) {
                hasForeign = true
            }
            totalRubMinor += exchangeRates.convertToRubMinor(monthlyAmount, subscription.currency)
            totalsByCurrency[subscription.currency] =
                (totalsByCurrency[subscription.currency] ?: 0L) + monthlyAmount
        }
        val totals = totalsByCurrency.entries
            .sortedBy { it.key.displayOrder }
            .map { CurrencyTotal(currency = it.key, monthlyAmountMinor = it.value) }
        return MonthlySummary(
            totals = totals,
            hasApproximateYearly = hasYearly,
            totalRubMinor = totalRubMinor,
            hasForeignCurrency = hasForeign,
        )
    }
}
