import Foundation

public enum Formatting {
    private static let nbsp = "\u{00A0}"
    private static let minus = "−"
    private static let maxAmountMinor: Int64 = 10_000_000_000

    private static let compactMonths = [
        "янв", "фев", "мар", "апр", "мая", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек",
    ]
    private static let fullGenitiveMonths = [
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    ]

    public static func formatMoney(_ amountMinor: Int64, currency: CurrencyCode) -> String {
        let isNegative = amountMinor < 0
        let absVal = abs(amountMinor)
        let major = absVal / 100
        let minor = absVal % 100

        let groupedMajor = formatGroupedInteger(major)
        let prefix = isNegative ? minus : ""
        if minor == 0 {
            return "\(prefix)\(groupedMajor) \(currency.symbol)"
        } else {
            return String(format: "%@%@,%02lld %@", prefix, groupedMajor, minor, currency.symbol)
        }
    }

    public static func formatRubEstimate(_ rubMinor: Int64) -> String {
        let roundedWhole = ((rubMinor + 50) / 100) * 100
        return "≈ \(formatMoney(roundedWhole, currency: .rub))"
    }

    public static func formatAmountForInput(_ amountMinor: Int64) -> String {
        let major = amountMinor / 100
        let minor = abs(amountMinor % 100)
        return minor == 0 ? "\(major)" : String(format: "%lld,%02lld", major, minor)
    }

    public static func parseAmountToMinor(_ input: String) -> Int64? {
        let cleaned = input
            .replacingOccurrences(of: " ", with: "")
            .replacingOccurrences(of: "\u{00A0}", with: "")
            .replacingOccurrences(of: "\u{202F}", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return nil }

        let normalized = cleaned.replacingOccurrences(of: ",", with: ".")
        let parts = normalized.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count == 1 || parts.count == 2 else { return nil }

        let intPart = parts[0]
        guard !intPart.isEmpty, intPart.allSatisfy({ $0 >= "0" && $0 <= "9" }) else { return nil }
        guard let major = Int64(intPart) else { return nil }

        var minor: Int64 = 0
        if parts.count == 2 {
            let fracPart = parts[1]
            guard (1...2).contains(fracPart.count), fracPart.allSatisfy({ $0 >= "0" && $0 <= "9" }) else {
                return nil
            }
            let padded = fracPart.count == 1 ? "\(fracPart)0" : String(fracPart)
            guard let parsedFrac = Int64(padded) else { return nil }
            minor = parsedFrac
        }

        let (scaled, overflow1) = major.multipliedReportingOverflow(by: 100)
        guard !overflow1 else { return nil }
        let (total, overflow2) = scaled.addingReportingOverflow(minor)
        guard !overflow2, total > 0, total <= maxAmountMinor else { return nil }
        return total
    }

    public static func formatMonthlyRubSummary(_ summary: MonthlySummary) -> String {
        if summary.totals.isEmpty {
            return "\(formatMoney(0, currency: .rub)) / мес"
        }
        return summary.hasForeignCurrency
            ? "\(formatRubEstimate(summary.totalRubMinor)) / мес"
            : "\(formatMoney(summary.totalRubMinor, currency: .rub)) / мес"
    }

    public static func formatOriginalCurrenciesBreakdown(_ summary: MonthlySummary) -> String? {
        guard summary.hasForeignCurrency, !summary.totals.isEmpty else { return nil }
        return summary.totals
            .map { formatMoney($0.monthlyAmountMinor, currency: $0.currency) }
            .joined(separator: " + ")
    }

    public static func formatExchangeRatesSummary(_ rates: ExchangeRates) -> String {
        "1 zł = \(formatMoney(rates.plnToRubMinor, currency: .rub)) · " +
            "1 $ = \(formatMoney(rates.usdToRubMinor, currency: .rub)) · " +
            "1 € = \(formatMoney(rates.eurToRubMinor, currency: .rub))"
    }

    public static func formatDaysPlural(_ days: Int) -> String {
        let count = abs(days)
        let mod100 = count % 100
        let mod10 = count % 10
        let word: String
        if (11...14).contains(mod100) {
            word = "дней"
        } else if mod10 == 1 {
            word = "день"
        } else if (2...4).contains(mod10) {
            word = "дня"
        } else {
            word = "дней"
        }
        return "\(count) \(word)"
    }

    public static func formatActiveCount(_ count: Int) -> String {
        let mod100 = count % 100
        let mod10 = count % 10
        let word = (mod10 == 1 && mod100 != 11) ? "активная" : "активных"
        return "\(count) \(word)"
    }

    public static func formatCompactDate(_ date: CalendarDate, reference: CalendarDate) -> String {
        let month = compactMonths[max(0, min(11, date.month - 1))]
        let diff = abs(reference.daysUntil(date))
        return (date.year == reference.year || diff < 300)
            ? "\(date.day) \(month)"
            : "\(date.day) \(month) \(date.year)"
    }

    public static func formatShortDate(_ date: CalendarDate, currentYear: Int) -> String {
        let month = fullGenitiveMonths[max(0, min(11, date.month - 1))]
        return date.year == currentYear
            ? "\(date.day) \(month)"
            : "\(date.day) \(month) \(date.year)"
    }

    public static func formatFullDate(_ date: CalendarDate) -> String {
        let month = fullGenitiveMonths[max(0, min(11, date.month - 1))]
        return "\(date.day) \(month) \(date.year)"
    }

    public static func formatStatusRow(daysLeft: Int, status: PaymentStatus) -> String {
        switch status {
        case .overdue: "Пора оплатить"
        case .dueToday: "Оплатить сегодня"
        case .dueSoon: "Осталось \(formatDaysPlural(daysLeft))"
        case .paid: "Оплачено · \(daysLeft) дн."
        }
    }

    public static func formatCountdownHeadline(daysLeft: Int, status: PaymentStatus) -> String {
        switch status {
        case .overdue: "\(minus)\(abs(daysLeft)) дн."
        case .dueToday: "Сегодня"
        case .dueSoon, .paid: formatDaysPlural(daysLeft)
        }
    }

    public static func formatReminderSummary(remind3Days: Bool, remind1Day: Bool, remindOnDueDate: Bool) -> String {
        var parts: [String] = []
        if remind3Days { parts.append("за 3 дня") }
        if remind1Day { parts.append("за 1 день") }
        if remindOnDueDate { parts.append("в день оплаты") }
        guard !parts.isEmpty else { return "Выключены" }
        let joined = parts.joined(separator: ", ")
        return joined.prefix(1).uppercased() + joined.dropFirst()
    }

    public static func formatTime(hour: Int, minute: Int) -> String {
        String(format: "%02d:%02d", hour, minute)
    }

    public static func displayTitle(name: String, planName: String) -> String {
        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedPlan = planName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedPlan.isEmpty else { return trimmedName }
        guard !trimmedName.isEmpty else { return trimmedPlan }
        if trimmedName.lowercased().hasSuffix(" " + trimmedPlan.lowercased()) ||
            trimmedName.caseInsensitiveCompare(trimmedPlan) == .orderedSame {
            return trimmedName
        }
        return "\(trimmedName) \(trimmedPlan)"
    }

    private static func formatGroupedInteger(_ value: Int64) -> String {
        let digits = String(value)
        guard digits.count > 3 else { return digits }
        var result = ""
        let chars = Array(digits)
        for (index, ch) in chars.enumerated() {
            let remaining = chars.count - index
            if index > 0 && remaining % 3 == 0 {
                result.append(nbsp)
            }
            result.append(ch)
        }
        return result
    }
}
