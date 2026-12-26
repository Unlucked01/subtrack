package ru.subtrack.app.model

import java.time.LocalDate
import java.time.YearMonth

object BillingDateCalculator {

    fun stepDate(
        base: LocalDate,
        steps: Int,
        period: BillingPeriod,
        anchorDay: Int,
    ): LocalDate {
        require(anchorDay in 1..31) { "anchorDay must be in 1..31, got $anchorDay" }
        val targetYm = when (period) {
            BillingPeriod.MONTHLY -> YearMonth.from(base).plusMonths(steps.toLong())
            BillingPeriod.YEARLY -> YearMonth.from(base).plusYears(steps.toLong())
        }
        val day = minOf(anchorDay, targetYm.lengthOfMonth())
        return targetYm.atDay(day)
    }

    fun calculateRenewal(
        paidUntil: LocalDate,
        period: BillingPeriod,
        anchorDay: Int,
        today: LocalDate,
    ): RenewalCalculation {
        var k = 1
        var candidate = stepDate(paidUntil, k, period, anchorDay)
        while (!candidate.isAfter(today)) {
            k += 1
            candidate = stepDate(paidUntil, k, period, anchorDay)
        }
        val newCycleStart = if (k == 1) {
            paidUntil
        } else {
            stepDate(paidUntil, k - 1, period, anchorDay)
        }
        return RenewalCalculation(
            newCycleStart = newCycleStart,
            newPaidUntil = candidate,
            periodsAdvanced = k,
        )
    }

    fun initialCycleStart(
        paidUntil: LocalDate,
        period: BillingPeriod,
        today: LocalDate,
    ): LocalDate {
        val candidate = stepDate(paidUntil, -1, period, paidUntil.dayOfMonth)
        return if (candidate.isAfter(today)) today else candidate
    }
}
