package ru.subtrack.app.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattingTest {

    @Test
    fun formatMoneyOmitsWholeFractionsAndUsesNbspThousandsSeparator() {
        assertEquals("2\u00A0200 ₽", Formatting.formatMoney(220_000L, CurrencyCode.RUB))
        assertEquals("2\u00A0199,50 ₽", Formatting.formatMoney(219_950L, CurrencyCode.RUB))
        assertEquals("20 $", Formatting.formatMoney(2000L, CurrencyCode.USD))
        assertEquals("19,99 $", Formatting.formatMoney(1999L, CurrencyCode.USD))
        assertEquals("1\u00A0000,05 €", Formatting.formatMoney(100_005L, CurrencyCode.EUR))
    }

    @Test
    fun mixedCurrencyAndYearlyMonthlySummary() {
        val summary = MonthlySummary(
            totals = listOf(
                CurrencyTotal(CurrencyCode.RUB, 100_000L),
                CurrencyTotal(CurrencyCode.USD, 4000L),
            ),
            hasApproximateYearly = true,
        )
        val formatted = Formatting.formatMonthlySummary(summary)
        assertEquals("≈ 1\u00A0000 ₽ + 40 $ / мес", formatted)

        val exactRub = MonthlySummary(
            totals = listOf(CurrencyTotal(CurrencyCode.RUB, 660_000L)),
            hasApproximateYearly = false,
        )
        assertEquals("6\u00A0600 ₽ / мес", Formatting.formatMonthlySummary(exactRub))

        assertEquals(
            "0 ₽ / мес",
            Formatting.formatMonthlySummary(MonthlySummary(emptyList(), hasApproximateYearly = false)),
        )
    }

    @Test
    fun parseAmountAcceptsDotAndCommaRejectsInvalid() {
        assertEquals(2000L, Formatting.parseAmountToMinor("20"))
        assertEquals(1999L, Formatting.parseAmountToMinor("19,99"))
        assertEquals(1999L, Formatting.parseAmountToMinor("19.99"))
        assertEquals(150050L, Formatting.parseAmountToMinor("1 500,5"))
        assertEquals(150050L, Formatting.parseAmountToMinor("1\u00A0500,5"))
        assertEquals(50L, Formatting.parseAmountToMinor("0,5"))
        assertEquals(100_000_000_00L, Formatting.parseAmountToMinor("100000000"))

        assertNull(Formatting.parseAmountToMinor(""))
        assertNull(Formatting.parseAmountToMinor("   "))
        assertNull(Formatting.parseAmountToMinor("0"))
        assertNull(Formatting.parseAmountToMinor("0,00"))
        assertNull(Formatting.parseAmountToMinor("-5"))
        assertNull(Formatting.parseAmountToMinor("19.999"))
        assertNull(Formatting.parseAmountToMinor("19."))
        assertNull(Formatting.parseAmountToMinor(".5"))
        assertNull(Formatting.parseAmountToMinor("1,2.3"))
        assertNull(Formatting.parseAmountToMinor("20$"))
        assertNull(Formatting.parseAmountToMinor("1e3"))
        assertNull(Formatting.parseAmountToMinor("100000000.01"))
        assertNull(Formatting.parseAmountToMinor("99999999999999999"))
    }

    @Test
    fun formatDaysPluralHandlesRussianRules() {
        assertEquals("1 день", Formatting.formatDaysPlural(1))
        assertEquals("2 дня", Formatting.formatDaysPlural(2))
        assertEquals("5 дней", Formatting.formatDaysPlural(5))
        assertEquals("11 дней", Formatting.formatDaysPlural(11))
        assertEquals("12 дней", Formatting.formatDaysPlural(12))
        assertEquals("14 дней", Formatting.formatDaysPlural(14))
        assertEquals("21 день", Formatting.formatDaysPlural(21))
        assertEquals("22 дня", Formatting.formatDaysPlural(22))
        assertEquals("111 дней", Formatting.formatDaysPlural(111))
        assertEquals("0 дней", Formatting.formatDaysPlural(0))
        assertEquals("3 дня", Formatting.formatDaysPlural(-3))
    }

    @Test
    fun formatDatesAndStatusesAndRemindersAndTime() {
        assertEquals("28 декабря", Formatting.formatShortDate(LocalDate.of(2026, 12, 28), currentYear = 2026))
        assertEquals("5 января 2027", Formatting.formatShortDate(LocalDate.of(2027, 1, 5), currentYear = 2026))
        assertEquals("28 декабря 2026", Formatting.formatFullDate(LocalDate.of(2026, 12, 28)))

        assertEquals("Пора оплатить", Formatting.formatStatusRow(-2, PaymentStatus.OVERDUE))
        assertEquals("Оплатить сегодня", Formatting.formatStatusRow(0, PaymentStatus.DUE_TODAY))
        assertEquals("Осталось 1 день", Formatting.formatStatusRow(1, PaymentStatus.DUE_SOON))
        assertEquals("Осталось 2 дня", Formatting.formatStatusRow(2, PaymentStatus.DUE_SOON))
        assertEquals("Оплачено · 14 дн.", Formatting.formatStatusRow(14, PaymentStatus.PAID))

        assertEquals("−1 дн.", Formatting.formatCountdownHeadline(-1, PaymentStatus.OVERDUE))
        assertEquals("Сегодня", Formatting.formatCountdownHeadline(0, PaymentStatus.DUE_TODAY))
        assertEquals("2 дня", Formatting.formatCountdownHeadline(2, PaymentStatus.DUE_SOON))
        assertEquals("14 дней", Formatting.formatCountdownHeadline(14, PaymentStatus.PAID))

        assertEquals("За 3 дня, за 1 день, в день оплаты", Formatting.formatReminderSummary(true, true, true))
        assertEquals("За 1 день", Formatting.formatReminderSummary(false, true, false))
        assertEquals("В день оплаты", Formatting.formatReminderSummary(false, false, true))
        assertEquals("Выключены", Formatting.formatReminderSummary(false, false, false))

        assertEquals("10:00", Formatting.formatTime(10, 0))
        assertEquals("09:05", Formatting.formatTime(9, 5))
    }

    @Test
    fun plnFormattingAndRubExchangeRateConversion() {
        assertEquals("99,99 zł", Formatting.formatMoney(9_999L, CurrencyCode.PLN))
        assertEquals("439 zł", Formatting.formatMoney(43_900L, CurrencyCode.PLN))

        val rates = ExchangeRates()
        assertEquals(219_978L, rates.convertToRubMinor(9_999L, CurrencyCode.PLN))
        assertEquals("≈ 2\u00A0200 ₽", Formatting.formatRubEstimate(219_978L))
        assertEquals(221_400L, rates.convertToRubMinor(2_214L, CurrencyCode.EUR))
        assertEquals("≈ 2\u00A0214 ₽", Formatting.formatRubEstimate(221_400L))
        assertEquals(220_000L, rates.convertToRubMinor(2_000L, CurrencyCode.USD))
        assertEquals(150_000L, rates.convertToRubMinor(150_000L, CurrencyCode.RUB))

        assertEquals(
            "1 zł = 22 ₽ · 1 $ = 110 ₽ · 1 € = 100 ₽",
            Formatting.formatExchangeRatesSummary(rates),
        )
    }
}
