package ru.subtrack.app.model

import java.time.LocalDate

enum class ServicePreset(
    val defaultName: String,
    val defaultPlan: String,
    val defaultAmountMinor: Long?,
    val defaultCurrency: CurrencyCode,
) {
    CLAUDE(
        defaultName = "Claude",
        defaultPlan = "Pro",
        defaultAmountMinor = 220_000L,
        defaultCurrency = CurrencyCode.RUB,
    ),
    CHATGPT(
        defaultName = "ChatGPT",
        defaultPlan = "Plus",
        defaultAmountMinor = 220_000L,
        defaultCurrency = CurrencyCode.RUB,
    ),
    GEMINI(
        defaultName = "Gemini",
        defaultPlan = "AI Pro",
        defaultAmountMinor = 220_000L,
        defaultCurrency = CurrencyCode.RUB,
    ),
    CUSTOM(
        defaultName = "",
        defaultPlan = "",
        defaultAmountMinor = null,
        defaultCurrency = CurrencyCode.RUB,
    ),
}

enum class CurrencyCode(
    val symbol: String,
    val displayOrder: Int,
) {
    RUB(symbol = "₽", displayOrder = 0),
    USD(symbol = "$", displayOrder = 1),
    EUR(symbol = "€", displayOrder = 2),
}

enum class BillingPeriod(
    val rruleFreq: String,
) {
    MONTHLY(rruleFreq = "MONTHLY"),
    YEARLY(rruleFreq = "YEARLY"),
}

enum class PaymentStatus {
    OVERDUE,
    DUE_TODAY,
    DUE_SOON,
    PAID,
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reminderHour: Int = 10,
    val reminderMinute: Int = 0,
    val notificationPermissionRequested: Boolean = false,
)

data class Subscription(
    val id: String,
    val preset: ServicePreset,
    val name: String,
    val planName: String,
    val amountMinor: Long,
    val currency: CurrencyCode,
    val billingPeriod: BillingPeriod,
    val cycleStartDate: LocalDate,
    val paidUntil: LocalDate,
    val billingAnchorDay: Int,
    val recipientNote: String,
    val remind3Days: Boolean,
    val remind1Day: Boolean,
    val remindOnDueDate: Boolean,
    val createdAtEpochMillis: Long,
)

data class PaymentEvent(
    val id: String,
    val subscriptionId: String,
    val paidAtEpochMillis: Long,
    val amountMinor: Long,
    val currency: CurrencyCode,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
)

data class RenewalCalculation(
    val newCycleStart: LocalDate,
    val newPaidUntil: LocalDate,
    val periodsAdvanced: Int,
)

data class SubscriptionSnapshot(
    val daysLeft: Long,
    val status: PaymentStatus,
    val progress: Float,
)

data class CurrencyTotal(
    val currency: CurrencyCode,
    val monthlyAmountMinor: Long,
)

data class MonthlySummary(
    val totals: List<CurrencyTotal>,
    val hasApproximateYearly: Boolean,
)
