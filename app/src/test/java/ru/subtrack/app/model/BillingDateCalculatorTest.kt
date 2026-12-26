package ru.subtrack.app.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class BillingDateCalculatorTest {

    @Test
    fun monthlyAnchor31DoesNotDriftAfterFebruary() {
        val feb = BillingDateCalculator.stepDate(LocalDate.of(2026, 1, 31), 1, BillingPeriod.MONTHLY, 31)
        assertEquals(LocalDate.of(2026, 2, 28), feb)
        val mar = BillingDateCalculator.stepDate(feb, 1, BillingPeriod.MONTHLY, 31)
        assertEquals(LocalDate.of(2026, 3, 31), mar)
    }

    @Test
    fun yearlyLeapDayReturnsToFeb29InNextLeapYear() {
        val y2025 = BillingDateCalculator.stepDate(LocalDate.of(2024, 2, 29), 1, BillingPeriod.YEARLY, 29)
        assertEquals(LocalDate.of(2025, 2, 28), y2025)
        val y2028 = BillingDateCalculator.stepDate(y2025, 3, BillingPeriod.YEARLY, 29)
        assertEquals(LocalDate.of(2028, 2, 29), y2028)
    }

    @Test
    fun overdueByMultipleMonthsJumpsPastTodayWithoutOverlap() {
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = LocalDate.of(2026, 9, 30),
            period = BillingPeriod.MONTHLY,
            anchorDay = 31,
            today = LocalDate.of(2026, 12, 26),
        )
        assertEquals(LocalDate.of(2026, 11, 30), calc.newCycleStart)
        assertEquals(LocalDate.of(2026, 12, 31), calc.newPaidUntil)
        assertEquals(3, calc.periodsAdvanced)
    }

    @Test
    fun renewalOnDueDateAdvancesSinglePeriodFromPaidUntil() {
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = LocalDate.of(2026, 12, 26),
            period = BillingPeriod.MONTHLY,
            anchorDay = 26,
            today = LocalDate.of(2026, 12, 26),
        )
        assertEquals(LocalDate.of(2026, 12, 26), calc.newCycleStart)
        assertEquals(LocalDate.of(2027, 1, 26), calc.newPaidUntil)
        assertEquals(1, calc.periodsAdvanced)
    }

    @Test
    fun renewalEarlyAdvancesSinglePeriodFromPaidUntil() {
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = LocalDate.of(2027, 1, 10),
            period = BillingPeriod.MONTHLY,
            anchorDay = 10,
            today = LocalDate.of(2026, 12, 26),
        )
        assertEquals(LocalDate.of(2027, 1, 10), calc.newCycleStart)
        assertEquals(LocalDate.of(2027, 2, 10), calc.newPaidUntil)
        assertEquals(1, calc.periodsAdvanced)
    }

    @Test
    fun renewalLandingExactlyOnTodayAdvancesOneMorePeriod() {
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = LocalDate.of(2026, 11, 26),
            period = BillingPeriod.MONTHLY,
            anchorDay = 26,
            today = LocalDate.of(2026, 12, 26),
        )
        assertEquals(LocalDate.of(2026, 12, 26), calc.newCycleStart)
        assertEquals(LocalDate.of(2027, 1, 26), calc.newPaidUntil)
        assertEquals(2, calc.periodsAdvanced)
    }

    @Test
    fun renewalYearlyMultiYearOverdueKeepsLeapAnchor() {
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = LocalDate.of(2024, 2, 29),
            period = BillingPeriod.YEARLY,
            anchorDay = 29,
            today = LocalDate.of(2027, 3, 1),
        )
        assertEquals(LocalDate.of(2027, 2, 28), calc.newCycleStart)
        assertEquals(LocalDate.of(2028, 2, 29), calc.newPaidUntil)
        assertEquals(4, calc.periodsAdvanced)
    }

    @Test
    fun initialCycleStartSubtractsPeriodOrClampsToToday() {
        val today = LocalDate.of(2026, 12, 26)
        assertEquals(
            LocalDate.of(2026, 11, 28),
            BillingDateCalculator.initialCycleStart(LocalDate.of(2026, 12, 28), BillingPeriod.MONTHLY, today),
        )
        assertEquals(
            today,
            BillingDateCalculator.initialCycleStart(LocalDate.of(2027, 2, 10), BillingPeriod.MONTHLY, today),
        )
        assertEquals(
            LocalDate.of(2026, 6, 1),
            BillingDateCalculator.initialCycleStart(LocalDate.of(2027, 6, 1), BillingPeriod.YEARLY, today),
        )
        assertEquals(
            today,
            BillingDateCalculator.initialCycleStart(LocalDate.of(2027, 12, 28), BillingPeriod.YEARLY, today),
        )
        assertEquals(
            LocalDate.of(2026, 2, 28),
            BillingDateCalculator.initialCycleStart(LocalDate.of(2026, 3, 31), BillingPeriod.MONTHLY, LocalDate.of(2026, 3, 10)),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun stepDateRejectsInvalidAnchorDay() {
        BillingDateCalculator.stepDate(LocalDate.of(2026, 1, 1), 1, BillingPeriod.MONTHLY, 0)
    }

    @Test
    fun presetsAndDeepLinksMatchSpec() {
        assertEquals("Claude", ServicePreset.CLAUDE.defaultName)
        assertEquals("Pro", ServicePreset.CLAUDE.defaultPlan)
        assertEquals(2_214L, ServicePreset.CLAUDE.defaultAmountMinor)
        assertEquals(CurrencyCode.EUR, ServicePreset.CLAUDE.defaultCurrency)
        assertEquals(3, ServicePreset.CLAUDE.tiers.size)

        assertEquals("ChatGPT", ServicePreset.CHATGPT.defaultName)
        assertEquals("Plus", ServicePreset.CHATGPT.defaultPlan)
        assertEquals(9_999L, ServicePreset.CHATGPT.defaultAmountMinor)
        assertEquals(CurrencyCode.PLN, ServicePreset.CHATGPT.defaultCurrency)
        assertEquals(4, ServicePreset.CHATGPT.tiers.size)

        assertEquals("Gemini", ServicePreset.GEMINI.defaultName)
        assertEquals("AI Pro", ServicePreset.GEMINI.defaultPlan)
        assertEquals(9_799L, ServicePreset.GEMINI.defaultAmountMinor)
        assertEquals(CurrencyCode.PLN, ServicePreset.GEMINI.defaultCurrency)
        assertEquals(4, ServicePreset.GEMINI.tiers.size)

        assertEquals("", ServicePreset.CUSTOM.defaultName)
        assertEquals("", ServicePreset.CUSTOM.defaultPlan)
        assertEquals(null, ServicePreset.CUSTOM.defaultAmountMinor)
        assertEquals(CurrencyCode.RUB, ServicePreset.CUSTOM.defaultCurrency)
        assertEquals(0, ServicePreset.CUSTOM.tiers.size)

        assertEquals("subtrack", DeepLinks.SCHEME)
        assertEquals("subtrack://subscription/abc-123", DeepLinks.subscriptionUri("abc-123"))
    }
}
