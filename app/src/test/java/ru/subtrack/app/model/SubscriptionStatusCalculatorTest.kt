package ru.subtrack.app.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionStatusCalculatorTest {

    private val today = LocalDate.of(2026, 12, 26)

    private fun sub(
        id: String = "id-1",
        cycleStart: LocalDate = LocalDate.of(2026, 12, 1),
        paidUntil: LocalDate = LocalDate.of(2026, 12, 31),
        amountMinor: Long = 220_000L,
        currency: CurrencyCode = CurrencyCode.RUB,
        period: BillingPeriod = BillingPeriod.MONTHLY,
    ) = Subscription(
        id = id,
        preset = ServicePreset.CLAUDE,
        name = "Claude",
        planName = "Pro",
        amountMinor = amountMinor,
        currency = currency,
        billingPeriod = period,
        cycleStartDate = cycleStart,
        paidUntil = paidUntil,
        billingAnchorDay = paidUntil.dayOfMonth,
        recipientNote = "",
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = true,
        createdAtEpochMillis = 0L,
    )

    @Test
    fun statusBoundariesAndProgress() {
        val overdue = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = LocalDate.of(2026, 11, 25), paidUntil = LocalDate.of(2026, 12, 25)),
            today,
        )
        assertEquals(-1L, overdue.daysLeft)
        assertEquals(PaymentStatus.OVERDUE, overdue.status)
        assertEquals(1.0f, overdue.progress, 0.0001f)

        val dueToday = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = LocalDate.of(2026, 11, 26), paidUntil = today),
            today,
        )
        assertEquals(0L, dueToday.daysLeft)
        assertEquals(PaymentStatus.DUE_TODAY, dueToday.status)
        assertEquals(1.0f, dueToday.progress, 0.0001f)

        val dueIn1 = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = today.minusDays(9), paidUntil = today.plusDays(1)),
            today,
        )
        assertEquals(1L, dueIn1.daysLeft)
        assertEquals(PaymentStatus.DUE_SOON, dueIn1.status)
        assertEquals(0.9f, dueIn1.progress, 0.0001f)

        val dueIn3 = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = today.minusDays(7), paidUntil = today.plusDays(3)),
            today,
        )
        assertEquals(3L, dueIn3.daysLeft)
        assertEquals(PaymentStatus.DUE_SOON, dueIn3.status)
        assertEquals(0.7f, dueIn3.progress, 0.0001f)

        val paid = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = today.minusDays(6), paidUntil = today.plusDays(4)),
            today,
        )
        assertEquals(4L, paid.daysLeft)
        assertEquals(PaymentStatus.PAID, paid.status)
        assertEquals(0.6f, paid.progress, 0.0001f)
    }

    @Test
    fun progressClampsWhenCycleStartEqualsOrFollowsToday() {
        val futureStart = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = today.plusDays(2), paidUntil = today.plusDays(10)),
            today,
        )
        assertEquals(0.0f, futureStart.progress, 0.0001f)

        val zeroLengthCycle = SubscriptionStatusCalculator.snapshot(
            sub(cycleStart = today.plusDays(5), paidUntil = today.plusDays(5)),
            today,
        )
        assertEquals(0.0f, zeroLengthCycle.progress, 0.0001f)
    }

    @Test
    fun emptyMonthlySummary() {
        val summary = SubscriptionStatusCalculator.monthlySummary(emptyList())
        assertTrue(summary.totals.isEmpty())
        assertFalse(summary.hasApproximateYearly)
    }

    @Test
    fun singleCurrencyMonthlySummaryWithoutApproximatePrefix() {
        val summary = SubscriptionStatusCalculator.monthlySummary(
            listOf(
                sub(id = "1", amountMinor = 220_000L, currency = CurrencyCode.RUB, period = BillingPeriod.MONTHLY),
                sub(id = "2", amountMinor = 220_000L, currency = CurrencyCode.RUB, period = BillingPeriod.MONTHLY),
            ),
        )
        assertEquals(listOf(CurrencyTotal(CurrencyCode.RUB, 440_000L)), summary.totals)
        assertFalse(summary.hasApproximateYearly)
    }

    @Test
    fun mixedCurrencyAndYearlyMonthlySummaryOrdersRubUsdEurAndRoundsHalfUp() {
        val summary = SubscriptionStatusCalculator.monthlySummary(
            listOf(
                sub(id = "eur", amountMinor = 1002L, currency = CurrencyCode.EUR, period = BillingPeriod.YEARLY),
                sub(id = "usd1", amountMinor = 2000L, currency = CurrencyCode.USD, period = BillingPeriod.MONTHLY),
                sub(id = "usd2", amountMinor = 2000L, currency = CurrencyCode.USD, period = BillingPeriod.MONTHLY),
                sub(id = "rub", amountMinor = 1_200_000L, currency = CurrencyCode.RUB, period = BillingPeriod.YEARLY),
            ),
        )
        assertTrue(summary.hasApproximateYearly)
        assertEquals(
            listOf(
                CurrencyTotal(CurrencyCode.RUB, 100_000L),
                CurrencyTotal(CurrencyCode.USD, 4000L),
                CurrencyTotal(CurrencyCode.EUR, 84L),
            ),
            summary.totals,
        )
    }
}
