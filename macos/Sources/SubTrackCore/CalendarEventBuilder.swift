import Foundation

public enum CalendarEventBuilder {
    public static func eventTitle(for subscription: Subscription, rates: ExchangeRates) -> String {
        let title = Formatting.displayTitle(name: subscription.name, planName: subscription.planName)
        let price = Formatting.formatMoney(subscription.amountMinor, currency: subscription.currency)
        if subscription.currency == .rub {
            return "Оплатить \(title) — \(price)"
        }
        let rub = Formatting.formatRubEstimate(
            rates.convertToRubMinor(amountMinor: subscription.amountMinor, currency: subscription.currency)
        )
        return "Оплатить \(title) — \(price) (\(rub))"
    }

    public static func eventDescription(for subscription: Subscription) -> String {
        let note = subscription.recipientNote.trimmingCharacters(in: .whitespacesAndNewlines)
        if note.isEmpty {
            return "Напоминание из SubTrack."
        }
        return "Кому переводить: \(note)\nНапоминание из SubTrack."
    }

    /// Generates an RFC 5545 `.ics` calendar event for native Apple Calendar (opens directly without permissions).
    public static func buildICS(
        subscription: Subscription,
        reminderHour: Int,
        reminderMinute: Int,
        rates: ExchangeRates,
        timeZone: TimeZone = .current,
        now: Date = Date()
    ) -> String {
        let start = subscription.paidUntil.toDate(hour: reminderHour, minute: reminderMinute, timeZone: timeZone)
        let end = start.addingTimeInterval(30 * 60)

        let utcFormatter = DateFormatter()
        utcFormatter.calendar = Calendar(identifier: .gregorian)
        utcFormatter.locale = Locale(identifier: "en_US_POSIX")
        utcFormatter.timeZone = TimeZone(secondsFromGMT: 0)
        utcFormatter.dateFormat = "yyyyMMdd'T'HHmmss'Z'"

        let localFormatter = DateFormatter()
        localFormatter.calendar = Calendar(identifier: .gregorian)
        localFormatter.locale = Locale(identifier: "en_US_POSIX")
        localFormatter.timeZone = timeZone
        localFormatter.dateFormat = "yyyyMMdd'T'HHmmss"

        let dtStamp = utcFormatter.string(from: now)
        let dtStart = localFormatter.string(from: start)
        let dtEnd = localFormatter.string(from: end)
        let tzId = timeZone.identifier

        let summary = escapeICS(eventTitle(for: subscription, rates: rates))
        let description = escapeICS(eventDescription(for: subscription))
        let uid = "subtrack-\(subscription.id)-\(subscription.paidUntil.isoString)@subtrack.local"

        let lines = [
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//SubTrack//macOS//RU",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
            "BEGIN:VEVENT",
            "UID:\(uid)",
            "DTSTAMP:\(dtStamp)",
            "DTSTART;TZID=\(tzId):\(dtStart)",
            "DTEND;TZID=\(tzId):\(dtEnd)",
            "RRULE:FREQ=MONTHLY",
            "SUMMARY:\(summary)",
            "DESCRIPTION:\(description)",
            "BEGIN:VALARM",
            "ACTION:DISPLAY",
            "DESCRIPTION:\(summary)",
            "TRIGGER:-PT0M",
            "END:VALARM",
            "END:VEVENT",
            "END:VCALENDAR",
        ]
        return lines.joined(separator: "\r\n") + "\r\n"
    }

    private static func escapeICS(_ value: String) -> String {
        value
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: ";", with: "\\;")
            .replacingOccurrences(of: ",", with: "\\,")
            .replacingOccurrences(of: "\r\n", with: "\\n")
            .replacingOccurrences(of: "\n", with: "\\n")
    }
}
