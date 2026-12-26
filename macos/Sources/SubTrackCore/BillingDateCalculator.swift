import Foundation

public enum BillingDateCalculator {
    public static func stepMonths(
        from base: CalendarDate,
        steps: Int,
        anchorDay: Int
    ) -> CalendarDate {
        let clampedAnchor = min(max(anchorDay, 1), 31)
        let totalMonths = (base.year * 12 + (base.month - 1)) + steps
        let targetYear = MathDiv.floorDiv(totalMonths, 12)
        let targetMonth = MathDiv.floorMod(totalMonths, 12) + 1
        let maxDay = CalendarDate.daysInMonth(year: targetYear, month: targetMonth)
        return CalendarDate(year: targetYear, month: targetMonth, day: min(clampedAnchor, maxDay))
    }

    public static func calculateRenewal(
        paidUntil: CalendarDate,
        anchorDay: Int,
        today: CalendarDate
    ) -> RenewalCalculation {
        var k = 1
        var candidate = stepMonths(from: paidUntil, steps: k, anchorDay: anchorDay)
        while candidate <= today {
            k += 1
            candidate = stepMonths(from: paidUntil, steps: k, anchorDay: anchorDay)
        }
        let newCycleStart = k == 1
            ? paidUntil
            : stepMonths(from: paidUntil, steps: k - 1, anchorDay: anchorDay)
        return RenewalCalculation(
            newCycleStart: newCycleStart,
            newPaidUntil: candidate,
            periodsAdvanced: k
        )
    }

    public static func initialCycleStart(
        paidUntil: CalendarDate,
        today: CalendarDate
    ) -> CalendarDate {
        let candidate = stepMonths(from: paidUntil, steps: -1, anchorDay: paidUntil.day)
        return candidate > today ? today : candidate
    }
}

public enum SubscriptionStatusCalculator {
    public static func snapshot(
        subscription: Subscription,
        today: CalendarDate
    ) -> SubscriptionSnapshot {
        let daysLeft = today.daysUntil(subscription.paidUntil)
        let status: PaymentStatus
        if daysLeft < 0 {
            status = .overdue
        } else if daysLeft == 0 {
            status = .dueToday
        } else if daysLeft <= 3 {
            status = .dueSoon
        } else {
            status = .paid
        }

        let progress: Double
        if status == .overdue || status == .dueToday {
            progress = 1.0
        } else {
            let totalDays = max(1, subscription.cycleStartDate.daysUntil(subscription.paidUntil))
            let elapsed = min(max(0, subscription.cycleStartDate.daysUntil(today)), totalDays)
            progress = Double(elapsed) / Double(totalDays)
        }

        return SubscriptionSnapshot(daysLeft: daysLeft, status: status, progress: progress)
    }

    public static func monthlySummary(
        subscriptions: [Subscription],
        exchangeRates: ExchangeRates = ExchangeRates()
    ) -> MonthlySummary {
        guard !subscriptions.isEmpty else {
            return MonthlySummary(totals: [], totalRubMinor: 0, hasForeignCurrency: false)
        }
        var byCurrency: [CurrencyCode: Int64] = [:]
        var totalRubMinor: Int64 = 0
        var hasForeign = false

        for sub in subscriptions {
            if sub.currency != .rub {
                hasForeign = true
            }
            totalRubMinor += exchangeRates.convertToRubMinor(
                amountMinor: sub.amountMinor,
                currency: sub.currency
            )
            byCurrency[sub.currency, default: 0] += sub.amountMinor
        }

        let totals = byCurrency.keys
            .sorted { $0.displayOrder < $1.displayOrder }
            .map { CurrencyTotal(currency: $0, monthlyAmountMinor: byCurrency[$0] ?? 0) }

        return MonthlySummary(
            totals: totals,
            totalRubMinor: totalRubMinor,
            hasForeignCurrency: hasForeign
        )
    }
}

private enum MathDiv {
    static func floorDiv(_ a: Int, _ b: Int) -> Int {
        let q = a / b
        let r = a % b
        return (r != 0 && ((a < 0) != (b < 0))) ? q - 1 : q
    }

    static func floorMod(_ a: Int, _ b: Int) -> Int {
        a - floorDiv(a, b) * b
    }
}
