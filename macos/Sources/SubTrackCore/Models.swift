import Foundation

/// Timezone-independent calendar date (`YYYY-MM-DD`), matching Android's `LocalDate`.
public struct CalendarDate: Hashable, Comparable, Codable, Sendable, CustomStringConvertible {
    public let year: Int
    public let month: Int
    public let day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public init(from date: Date, timeZone: TimeZone = .current) {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        let comps = cal.dateComponents([.year, .month, .day], from: date)
        self.year = comps.year ?? 2026
        self.month = comps.month ?? 1
        self.day = comps.day ?? 1
    }

    public init?(isoString: String) {
        let parts = isoString.split(separator: "-")
        guard parts.count == 3,
              let y = Int(parts[0]),
              let m = Int(parts[1]),
              let d = Int(parts[2]),
              (1...12).contains(m),
              (1...31).contains(d)
        else { return nil }
        let maxDay = CalendarDate.daysInMonth(year: y, month: m)
        guard d <= maxDay else { return nil }
        self.year = y
        self.month = m
        self.day = d
    }

    public var isoString: String {
        String(format: "%04d-%02d-%02d", year, month, day)
    }

    public var description: String { isoString }

    public func toDate(hour: Int = 0, minute: Int = 0, timeZone: TimeZone = .current) -> Date {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = hour
        comps.minute = minute
        comps.second = 0
        return cal.date(from: comps) ?? Date()
    }

    public func addingDays(_ delta: Int) -> CalendarDate {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let base = toDate(hour: 12, minute: 0, timeZone: cal.timeZone)
        let next = cal.date(byAdding: .day, value: delta, to: base) ?? base
        return CalendarDate(from: next, timeZone: cal.timeZone)
    }

    public func daysUntil(_ other: CalendarDate) -> Int {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let d1 = toDate(hour: 12, minute: 0, timeZone: cal.timeZone)
        let d2 = other.toDate(hour: 12, minute: 0, timeZone: cal.timeZone)
        return cal.dateComponents([.day], from: d1, to: d2).day ?? 0
    }

    public static func daysInMonth(year: Int, month: Int) -> Int {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = 1
        guard let date = cal.date(from: comps),
              let range = cal.range(of: .day, in: .month, for: date)
        else { return 30 }
        return range.count
    }

    public static func today(now: Date = Date(), timeZone: TimeZone = .current) -> CalendarDate {
        CalendarDate(from: now, timeZone: timeZone)
    }

    public static func < (lhs: CalendarDate, rhs: CalendarDate) -> Bool {
        if lhs.year != rhs.year { return lhs.year < rhs.year }
        if lhs.month != rhs.month { return lhs.month < rhs.month }
        return lhs.day < rhs.day
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let raw = try container.decode(String.self)
        guard let parsed = CalendarDate(isoString: raw) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Invalid ISO date: \(raw)")
        }
        self = parsed
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(isoString)
    }
}

public enum CurrencyCode: String, CaseIterable, Codable, Sendable, Identifiable {
    case rub = "RUB"
    case pln = "PLN"
    case usd = "USD"
    case eur = "EUR"

    public var id: String { rawValue }

    public var symbol: String {
        switch self {
        case .rub: "₽"
        case .pln: "zł"
        case .usd: "$"
        case .eur: "€"
        }
    }

    public var displayOrder: Int {
        switch self {
        case .rub: 0
        case .pln: 1
        case .usd: 2
        case .eur: 3
        }
    }
}

public struct PlanTier: Hashable, Identifiable, Sendable {
    public let id: String
    public let planName: String
    public let amountMinor: Int64
    public let currency: CurrencyCode

    public init(id: String, planName: String, amountMinor: Int64, currency: CurrencyCode) {
        self.id = id
        self.planName = planName
        self.amountMinor = amountMinor
        self.currency = currency
    }
}

public enum ServicePreset: String, CaseIterable, Codable, Sendable, Identifiable {
    case claude = "CLAUDE"
    case chatgpt = "CHATGPT"
    case gemini = "GEMINI"
    case custom = "CUSTOM"

    public var id: String { rawValue }

    public var displayLabel: String {
        switch self {
        case .claude: "Claude"
        case .chatgpt: "ChatGPT"
        case .gemini: "Gemini"
        case .custom: "Своя"
        }
    }

    public var defaultName: String {
        switch self {
        case .claude: "Claude"
        case .chatgpt: "ChatGPT"
        case .gemini: "Gemini"
        case .custom: ""
        }
    }

    public var tiers: [PlanTier] {
        switch self {
        case .claude:
            [
                PlanTier(id: "claude_pro", planName: "Pro", amountMinor: 2_214, currency: .eur),
                PlanTier(id: "claude_max_5x", planName: "Max 5x", amountMinor: 11_070, currency: .eur),
                PlanTier(id: "claude_max_20x", planName: "Max 20x", amountMinor: 22_140, currency: .eur),
            ]
        case .chatgpt:
            [
                PlanTier(id: "chatgpt_go", planName: "Go", amountMinor: 3_499, currency: .pln),
                PlanTier(id: "chatgpt_plus", planName: "Plus", amountMinor: 9_999, currency: .pln),
                PlanTier(id: "chatgpt_pro_100", planName: "Pro 100", amountMinor: 43_900, currency: .pln),
                PlanTier(id: "chatgpt_pro_200", planName: "Pro 200", amountMinor: 99_999, currency: .pln),
            ]
        case .gemini:
            [
                PlanTier(id: "gemini_ai_plus", planName: "AI Plus", amountMinor: 2_399, currency: .pln),
                PlanTier(id: "gemini_ai_pro", planName: "AI Pro", amountMinor: 9_799, currency: .pln),
                PlanTier(id: "gemini_ai_ultra_5x", planName: "AI Ultra 5x", amountMinor: 46_999, currency: .pln),
                PlanTier(id: "gemini_ai_ultra_20x", planName: "AI Ultra 20x", amountMinor: 97_999, currency: .pln),
            ]
        case .custom:
            []
        }
    }

    public var defaultTierId: String? {
        switch self {
        case .claude: "claude_pro"
        case .chatgpt: "chatgpt_plus"
        case .gemini: "gemini_ai_pro"
        case .custom: nil
        }
    }

    public var defaultTier: PlanTier? {
        guard let id = defaultTierId else { return nil }
        return tiers.first { $0.id == id }
    }

    public func tier(byId id: String?) -> PlanTier? {
        guard let id else { return nil }
        return tiers.first { $0.id == id }
    }

    public func findMatchingTier(planName: String, amountMinor: Int64, currency: CurrencyCode) -> PlanTier? {
        let trimmed = planName.trimmingCharacters(in: .whitespacesAndNewlines)
        return tiers.first { tier in
            tier.planName.caseInsensitiveCompare(trimmed) == .orderedSame &&
                tier.amountMinor == amountMinor &&
                tier.currency == currency
        }
    }
}

public enum PaymentStatus: String, Sendable {
    case overdue
    case dueToday
    case dueSoon
    case paid
}

public enum ThemeMode: String, CaseIterable, Codable, Sendable, Identifiable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .system: "Система"
        case .light: "Светлая"
        case .dark: "Тёмная"
        }
    }
}

public struct ExchangeRates: Hashable, Codable, Sendable {
    public var plnToRubMinor: Int64
    public var usdToRubMinor: Int64
    public var eurToRubMinor: Int64

    public static let defaultPlnToRubMinor: Int64 = 2_200
    public static let defaultUsdToRubMinor: Int64 = 11_000
    public static let defaultEurToRubMinor: Int64 = 10_000

    public init(
        plnToRubMinor: Int64 = defaultPlnToRubMinor,
        usdToRubMinor: Int64 = defaultUsdToRubMinor,
        eurToRubMinor: Int64 = defaultEurToRubMinor
    ) {
        self.plnToRubMinor = plnToRubMinor
        self.usdToRubMinor = usdToRubMinor
        self.eurToRubMinor = eurToRubMinor
    }

    public func ratePerUnitMinor(for currency: CurrencyCode) -> Int64 {
        switch currency {
        case .rub: 100
        case .pln: plnToRubMinor
        case .usd: usdToRubMinor
        case .eur: eurToRubMinor
        }
    }

    public func convertToRubMinor(amountMinor: Int64, currency: CurrencyCode) -> Int64 {
        if currency == .rub { return amountMinor }
        let a = Decimal(amountMinor)
        let r = Decimal(ratePerUnitMinor(for: currency))
        var raw = (a * r) / Decimal(100)
        var rounded = Decimal()
        NSDecimalRound(&rounded, &raw, 0, .plain)
        return NSDecimalNumber(decimal: rounded).int64Value
    }
}

public struct AppSettings: Hashable, Codable, Sendable {
    public var themeMode: ThemeMode
    public var reminderHour: Int
    public var reminderMinute: Int
    public var exchangeRates: ExchangeRates

    public init(
        themeMode: ThemeMode = .system,
        reminderHour: Int = 10,
        reminderMinute: Int = 0,
        exchangeRates: ExchangeRates = ExchangeRates()
    ) {
        self.themeMode = themeMode
        self.reminderHour = reminderHour
        self.reminderMinute = reminderMinute
        self.exchangeRates = exchangeRates
    }
}

public struct Subscription: Hashable, Codable, Identifiable, Sendable {
    public var id: String
    public var preset: ServicePreset
    public var name: String
    public var planName: String
    public var amountMinor: Int64
    public var currency: CurrencyCode
    public var cycleStartDate: CalendarDate
    public var paidUntil: CalendarDate
    public var billingAnchorDay: Int
    public var recipientNote: String
    public var remind3Days: Bool
    public var remind1Day: Bool
    public var remindOnDueDate: Bool
    public var createdAtEpochMillis: Int64

    public init(
        id: String = UUID().uuidString,
        preset: ServicePreset,
        name: String,
        planName: String,
        amountMinor: Int64,
        currency: CurrencyCode,
        cycleStartDate: CalendarDate,
        paidUntil: CalendarDate,
        billingAnchorDay: Int,
        recipientNote: String = "",
        remind3Days: Bool = true,
        remind1Day: Bool = true,
        remindOnDueDate: Bool = true,
        createdAtEpochMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    ) {
        self.id = id
        self.preset = preset
        self.name = name
        self.planName = planName
        self.amountMinor = amountMinor
        self.currency = currency
        self.cycleStartDate = cycleStartDate
        self.paidUntil = paidUntil
        self.billingAnchorDay = billingAnchorDay
        self.recipientNote = recipientNote
        self.remind3Days = remind3Days
        self.remind1Day = remind1Day
        self.remindOnDueDate = remindOnDueDate
        self.createdAtEpochMillis = createdAtEpochMillis
    }
}

public struct PaymentEvent: Hashable, Codable, Identifiable, Sendable {
    public var id: String
    public var subscriptionId: String
    public var paidAtEpochMillis: Int64
    public var amountMinor: Int64
    public var currency: CurrencyCode
    public var periodStart: CalendarDate
    public var periodEnd: CalendarDate

    public init(
        id: String = UUID().uuidString,
        subscriptionId: String,
        paidAtEpochMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000),
        amountMinor: Int64,
        currency: CurrencyCode,
        periodStart: CalendarDate,
        periodEnd: CalendarDate
    ) {
        self.id = id
        self.subscriptionId = subscriptionId
        self.paidAtEpochMillis = paidAtEpochMillis
        self.amountMinor = amountMinor
        self.currency = currency
        self.periodStart = periodStart
        self.periodEnd = periodEnd
    }
}

public struct RenewalCalculation: Hashable, Sendable {
    public let newCycleStart: CalendarDate
    public let newPaidUntil: CalendarDate
    public let periodsAdvanced: Int
}

public struct SubscriptionSnapshot: Hashable, Sendable {
    public let daysLeft: Int
    public let status: PaymentStatus
    public let progress: Double
}

public struct CurrencyTotal: Hashable, Sendable {
    public let currency: CurrencyCode
    public let monthlyAmountMinor: Int64
}

public struct MonthlySummary: Hashable, Sendable {
    public let totals: [CurrencyTotal]
    public let totalRubMinor: Int64
    public let hasForeignCurrency: Bool
}
