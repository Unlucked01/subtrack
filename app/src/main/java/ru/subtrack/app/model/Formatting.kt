package ru.subtrack.app.model

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Formatting {

    private const val NBSP = '\u00A0'
    private const val MINUS = '−'
    private const val MAX_AMOUNT_MINOR = 100_000_000_00L

    private val MAX_AMOUNT_MINOR_BD = BigDecimal.valueOf(MAX_AMOUNT_MINOR)
    private val RU_LOCALE: Locale = Locale.forLanguageTag("ru")
    private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", RU_LOCALE)
    private val FULL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", RU_LOCALE)
    private val WHITESPACE_REGEX = Regex("[\\s\\u00A0\\u202F]+")
    private val AMOUNT_REGEX = Regex("^[0-9]+([.,][0-9]{1,2})?$")

    fun formatMoney(amountMinor: Long, currency: CurrencyCode): String {
        val isWhole = amountMinor % 100L == 0L
        val pattern = if (isWhole) "#,##0" else "#,##0.00"
        val symbols = DecimalFormatSymbols(RU_LOCALE).apply {
            groupingSeparator = NBSP
            decimalSeparator = ','
        }
        val formatter = DecimalFormat(pattern, symbols).apply {
            groupingSize = 3
            isGroupingUsed = true
        }
        val formattedNumber = if (isWhole) {
            formatter.format(amountMinor / 100L)
        } else {
            formatter.format(BigDecimal.valueOf(amountMinor, 2))
        }
        return "$formattedNumber ${currency.symbol}"
    }

    fun formatRubEstimate(rubMinor: Long): String {
        val roundedWholeMinor = ((rubMinor + 50L) / 100L) * 100L
        return "≈ ${formatMoney(roundedWholeMinor, CurrencyCode.RUB)}"
    }

    fun formatAmountForInput(amountMinor: Long): String {
        val whole = amountMinor / 100L
        val frac = abs(amountMinor % 100L)
        return if (frac == 0L) {
            whole.toString()
        } else {
            "$whole,${frac.toString().padStart(2, '0')}"
        }
    }

    fun parseAmountToMinor(input: String): Long? {
        val cleaned = input.replace(WHITESPACE_REGEX, "")
        if (!AMOUNT_REGEX.matches(cleaned)) return null
        val normalized = cleaned.replace(',', '.')
        val minor = normalized.toBigDecimalOrNull()?.movePointRight(2) ?: return null
        if (minor.compareTo(BigDecimal.ZERO) <= 0 || minor.compareTo(MAX_AMOUNT_MINOR_BD) > 0) {
            return null
        }
        return minor.longValueExact()
    }

    fun formatMonthlySummary(summary: MonthlySummary): String {
        if (summary.totals.isEmpty()) {
            return "${formatMoney(0L, CurrencyCode.RUB)} / мес"
        }
        val prefix = if (summary.hasApproximateYearly) "≈ " else ""
        val joined = summary.totals.joinToString(separator = " + ") { total ->
            formatMoney(total.monthlyAmountMinor, total.currency)
        }
        return "$prefix$joined / мес"
    }

    fun formatMonthlyRubSummary(summary: MonthlySummary): String {
        if (summary.totals.isEmpty()) {
            return "${formatMoney(0L, CurrencyCode.RUB)} / мес"
        }
        return if (summary.hasForeignCurrency || summary.hasApproximateYearly) {
            "${formatRubEstimate(summary.totalRubMinor)} / мес"
        } else {
            "${formatMoney(summary.totalRubMinor, CurrencyCode.RUB)} / мес"
        }
    }

    fun formatOriginalCurrenciesBreakdown(summary: MonthlySummary): String? {
        if (!summary.hasForeignCurrency || summary.totals.isEmpty()) return null
        return summary.totals.joinToString(separator = " + ") { total ->
            formatMoney(total.monthlyAmountMinor, total.currency)
        }
    }

    fun formatExchangeRatesSummary(rates: ExchangeRates): String =
        "1 zł = ${formatMoney(rates.plnToRubMinor, CurrencyCode.RUB)} · " +
            "1 $ = ${formatMoney(rates.usdToRubMinor, CurrencyCode.RUB)} · " +
            "1 € = ${formatMoney(rates.eurToRubMinor, CurrencyCode.RUB)}"

    fun formatDaysPlural(days: Long): String {
        val count = abs(days)
        val mod100 = count % 100L
        val mod10 = count % 10L
        val word = when {
            mod100 in 11L..14L -> "дней"
            mod10 == 1L -> "день"
            mod10 in 2L..4L -> "дня"
            else -> "дней"
        }
        return "$count $word"
    }

    fun formatShortDate(date: LocalDate, currentYear: Int): String {
        val formatter = if (date.year == currentYear) SHORT_DATE_FORMATTER else FULL_DATE_FORMATTER
        return date.format(formatter)
    }

    fun formatFullDate(date: LocalDate): String = date.format(FULL_DATE_FORMATTER)

    fun formatStatusRow(daysLeft: Long, status: PaymentStatus): String = when (status) {
        PaymentStatus.OVERDUE -> "Пора оплатить"
        PaymentStatus.DUE_TODAY -> "Оплатить сегодня"
        PaymentStatus.DUE_SOON -> "Осталось ${formatDaysPlural(daysLeft)}"
        PaymentStatus.PAID -> "Оплачено · $daysLeft дн."
    }

    fun formatCountdownHeadline(daysLeft: Long, status: PaymentStatus): String = when (status) {
        PaymentStatus.OVERDUE -> "$MINUS${abs(daysLeft)} дн."
        PaymentStatus.DUE_TODAY -> "Сегодня"
        PaymentStatus.DUE_SOON,
        PaymentStatus.PAID,
        -> formatDaysPlural(daysLeft)
    }

    fun formatReminderSummary(
        remind3Days: Boolean,
        remind1Day: Boolean,
        remindOnDueDate: Boolean,
    ): String {
        val parts = buildList {
            if (remind3Days) add("за 3 дня")
            if (remind1Day) add("за 1 день")
            if (remindOnDueDate) add("в день оплаты")
        }
        return if (parts.isEmpty()) {
            "Выключены"
        } else {
            parts.joinToString(separator = ", ").replaceFirstChar { it.uppercaseChar() }
        }
    }

    fun formatTime(hour: Int, minute: Int): String =
        "%02d:%02d".format(Locale.ROOT, hour, minute)
}
