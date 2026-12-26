package ru.subtrack.app.model

import java.math.BigInteger
import java.time.LocalDate

data class PlanTier(
    val id: String,
    val planName: String,
    val amountMinor: Long,
    val currency: CurrencyCode,
)

enum class ServicePreset(
    val defaultName: String,
    val tiers: List<PlanTier>,
    val defaultTierId: String?,
) {
    CLAUDE(
        defaultName = "Claude",
        tiers = listOf(
            PlanTier(
                id = "claude_pro",
                planName = "Pro",
                amountMinor = 2_214L,
                currency = CurrencyCode.EUR,
            ),
            PlanTier(
                id = "claude_max_5x",
                planName = "Max 5x",
                amountMinor = 11_070L,
                currency = CurrencyCode.EUR,
            ),
            PlanTier(
                id = "claude_max_20x",
                planName = "Max 20x",
                amountMinor = 22_140L,
                currency = CurrencyCode.EUR,
            ),
        ),
        defaultTierId = "claude_pro",
    ),
    CHATGPT(
        defaultName = "ChatGPT",
        tiers = listOf(
            PlanTier(
                id = "chatgpt_go",
                planName = "Go",
                amountMinor = 3_499L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "chatgpt_plus",
                planName = "Plus",
                amountMinor = 9_999L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "chatgpt_pro_100",
                planName = "Pro 100",
                amountMinor = 43_900L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "chatgpt_pro_200",
                planName = "Pro 200",
                amountMinor = 99_999L,
                currency = CurrencyCode.PLN,
            ),
        ),
        defaultTierId = "chatgpt_plus",
    ),
    GEMINI(
        defaultName = "Gemini",
        tiers = listOf(
            PlanTier(
                id = "gemini_ai_plus",
                planName = "AI Plus",
                amountMinor = 2_399L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "gemini_ai_pro",
                planName = "AI Pro",
                amountMinor = 9_799L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "gemini_ai_ultra_5x",
                planName = "AI Ultra 5x",
                amountMinor = 46_999L,
                currency = CurrencyCode.PLN,
            ),
            PlanTier(
                id = "gemini_ai_ultra_20x",
                planName = "AI Ultra 20x",
                amountMinor = 97_999L,
                currency = CurrencyCode.PLN,
            ),
        ),
        defaultTierId = "gemini_ai_pro",
    ),
    CUSTOM(
        defaultName = "",
        tiers = emptyList(),
        defaultTierId = null,
    ),
    ;

    val defaultTier: PlanTier?
        get() = defaultTierId?.let { id -> tiers.firstOrNull { it.id == id } }

    val defaultPlan: String
        get() = defaultTier?.planName.orEmpty()

    val defaultAmountMinor: Long?
        get() = defaultTier?.amountMinor

    val defaultCurrency: CurrencyCode
        get() = defaultTier?.currency ?: CurrencyCode.RUB

    fun tierById(tierId: String?): PlanTier? =
        tierId?.let { id -> tiers.firstOrNull { it.id == id } }

    fun findMatchingTier(
        planName: String,
        amountMinor: Long,
        currency: CurrencyCode,
    ): PlanTier? = tiers.firstOrNull { tier ->
        tier.planName.equals(planName.trim(), ignoreCase = true) &&
            tier.amountMinor == amountMinor &&
            tier.currency == currency
    }
}

enum class CurrencyCode(
    val symbol: String,
    val displayOrder: Int,
) {
    RUB(symbol = "₽", displayOrder = 0),
    PLN(symbol = "zł", displayOrder = 1),
    USD(symbol = "$", displayOrder = 2),
    EUR(symbol = "€", displayOrder = 3),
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

data class ExchangeRates(
    val plnToRubMinor: Long = DEFAULT_PLN_TO_RUB_MINOR,
    val usdToRubMinor: Long = DEFAULT_USD_TO_RUB_MINOR,
    val eurToRubMinor: Long = DEFAULT_EUR_TO_RUB_MINOR,
) {
    fun ratePerUnitMinor(currency: CurrencyCode): Long = when (currency) {
        CurrencyCode.RUB -> 100L
        CurrencyCode.PLN -> plnToRubMinor
        CurrencyCode.USD -> usdToRubMinor
        CurrencyCode.EUR -> eurToRubMinor
    }

    fun convertToRubMinor(amountMinor: Long, currency: CurrencyCode): Long {
        if (currency == CurrencyCode.RUB) return amountMinor
        val rate = BigInteger.valueOf(ratePerUnitMinor(currency))
        val product = BigInteger.valueOf(amountMinor).multiply(rate)
        val rounded = product.add(HALF_DIVISOR).divide(MINOR_DIVISOR)
        return rounded.min(MAX_LONG_BI).toLong()
    }

    companion object {
        const val DEFAULT_PLN_TO_RUB_MINOR = 2_200L
        const val DEFAULT_USD_TO_RUB_MINOR = 11_000L
        const val DEFAULT_EUR_TO_RUB_MINOR = 10_000L

        private val HALF_DIVISOR = BigInteger.valueOf(50L)
        private val MINOR_DIVISOR = BigInteger.valueOf(100L)
        private val MAX_LONG_BI = BigInteger.valueOf(Long.MAX_VALUE)
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reminderHour: Int = 10,
    val reminderMinute: Int = 0,
    val notificationPermissionRequested: Boolean = false,
    val exchangeRates: ExchangeRates = ExchangeRates(),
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
    val totalRubMinor: Long = 0L,
    val hasForeignCurrency: Boolean = false,
)
