import Foundation

public struct PlannedReminder: Hashable, Sendable {
    public let identifier: String
    public let subscriptionId: String
    public let offsetDays: Int
    public let triggerDate: Date
    public let title: String
    public let body: String
}

public enum ReminderPlanner {
    public static func plan(
        subscription: Subscription,
        hour: Int,
        minute: Int,
        rates: ExchangeRates,
        timeZone: TimeZone = .current,
        now: Date = Date()
    ) -> [PlannedReminder] {
        let offsets: [(Int, Bool)] = [
            (3, subscription.remind3Days),
            (1, subscription.remind1Day),
            (0, subscription.remindOnDueDate),
        ]

        let currentYear = CalendarDate.today(now: now, timeZone: timeZone).year
        let titleName = Formatting.displayTitle(name: subscription.name, planName: subscription.planName)
        let price = Formatting.formatMoney(subscription.amountMinor, currency: subscription.currency)
        let rubPart: String
        if subscription.currency == .rub {
            rubPart = ""
        } else {
            let rub = Formatting.formatRubEstimate(
                rates.convertToRubMinor(amountMinor: subscription.amountMinor, currency: subscription.currency)
            )
            rubPart = " (\(rub))"
        }
        let dateText = Formatting.formatShortDate(subscription.paidUntil, currentYear: currentYear)
        let note = subscription.recipientNote.trimmingCharacters(in: .whitespacesAndNewlines)
        let body = note.isEmpty
            ? "\(price)\(rubPart) · до \(dateText)"
            : "\(price)\(rubPart) · до \(dateText) · \(note)"

        return offsets.compactMap { offsetDays, enabled in
            guard enabled else { return nil }
            let targetDate = subscription.paidUntil.addingDays(-offsetDays)
            let triggerAt = targetDate.toDate(hour: hour, minute: minute, timeZone: timeZone)
            guard triggerAt > now else { return nil }

            let title: String
            switch offsetDays {
            case 3: title = "Через 3 дня оплата \(titleName)"
            case 1: title = "Завтра оплата \(titleName)"
            default: title = "Сегодня оплата \(titleName)"
            }

            return PlannedReminder(
                identifier: "subtrack-\(subscription.id)-\(offsetDays)",
                subscriptionId: subscription.id,
                offsetDays: offsetDays,
                triggerDate: triggerAt,
                title: title,
                body: body
            )
        }
    }
}
