import Foundation

public struct RenewalReceipt: Hashable, Sendable {
    public let subscriptionId: String
    public let paymentEventId: String
    public let previousCycleStart: CalendarDate
    public let previousPaidUntil: CalendarDate
    public let newPaidUntil: CalendarDate
}

public struct PersistedData: Codable, Equatable, Sendable {
    public var subscriptions: [Subscription]
    public var payments: [PaymentEvent]
    public var settings: AppSettings

    public init(
        subscriptions: [Subscription] = [],
        payments: [PaymentEvent] = [],
        settings: AppSettings = AppSettings()
    ) {
        self.subscriptions = subscriptions
        self.payments = payments
        self.settings = settings
    }
}

public final class LocalStore {
    private let fileURL: URL
    private var data: PersistedData

    public var subscriptions: [Subscription] { sortedSubscriptions(data.subscriptions) }
    public var settings: AppSettings { data.settings }

    public init(fileURL: URL) {
        self.fileURL = fileURL
        self.data = LocalStore.load(from: fileURL)
    }

    public static func defaultStoreURL() -> URL {
        let appSupport = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSHomeDirectory(), isDirectory: true)
                .appendingPathComponent("Library/Application Support", isDirectory: true)
        let dir = appSupport.appendingPathComponent("SubTrack", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("store.json")
    }

    public func subscription(byId id: String) -> Subscription? {
        data.subscriptions.first { $0.id == id }
    }

    public func payments(for subscriptionId: String) -> [PaymentEvent] {
        data.payments
            .filter { $0.subscriptionId == subscriptionId }
            .sorted { $0.paidAtEpochMillis > $1.paidAtEpochMillis }
    }

    @discardableResult
    public func save(_ subscription: Subscription) -> Subscription {
        precondition(subscription.amountMinor > 0, "amountMinor must be > 0")
        precondition((1...31).contains(subscription.billingAnchorDay), "billingAnchorDay must be in 1..31")

        var normalized = subscription
        if let existingIndex = data.subscriptions.firstIndex(where: { $0.id == subscription.id }) {
            let existing = data.subscriptions[existingIndex]
            if existing.paidUntil != subscription.paidUntil {
                normalized.billingAnchorDay = subscription.paidUntil.day
            }
            data.subscriptions[existingIndex] = normalized
        } else {
            data.subscriptions.append(normalized)
        }
        persist()
        return normalized
    }

    public func delete(subscriptionId: String) {
        data.subscriptions.removeAll { $0.id == subscriptionId }
        data.payments.removeAll { $0.subscriptionId == subscriptionId }
        persist()
    }

    public func renew(
        subscriptionId: String,
        today: CalendarDate = .today(),
        nowMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    ) -> RenewalReceipt? {
        guard let index = data.subscriptions.firstIndex(where: { $0.id == subscriptionId }) else {
            return nil
        }
        let existing = data.subscriptions[index]
        let calc = BillingDateCalculator.calculateRenewal(
            paidUntil: existing.paidUntil,
            anchorDay: existing.billingAnchorDay,
            today: today
        )
        var updated = existing
        updated.cycleStartDate = calc.newCycleStart
        updated.paidUntil = calc.newPaidUntil
        data.subscriptions[index] = updated

        let event = PaymentEvent(
            id: UUID().uuidString,
            subscriptionId: existing.id,
            paidAtEpochMillis: nowMillis,
            amountMinor: existing.amountMinor,
            currency: existing.currency,
            periodStart: calc.newCycleStart,
            periodEnd: calc.newPaidUntil
        )
        data.payments.append(event)
        persist()

        return RenewalReceipt(
            subscriptionId: existing.id,
            paymentEventId: event.id,
            previousCycleStart: existing.cycleStartDate,
            previousPaidUntil: existing.paidUntil,
            newPaidUntil: calc.newPaidUntil
        )
    }

    public func undoRenewal(_ receipt: RenewalReceipt) -> Bool {
        guard let subIndex = data.subscriptions.firstIndex(where: { $0.id == receipt.subscriptionId }) else {
            return false
        }
        // Guard against reverting a subsequent manual edit to paidUntil
        guard data.subscriptions[subIndex].paidUntil == receipt.newPaidUntil else {
            return false
        }
        guard let payIndex = data.payments.firstIndex(where: {
            $0.id == receipt.paymentEventId && $0.subscriptionId == receipt.subscriptionId
        }) else {
            return false
        }

        data.payments.remove(at: payIndex)
        data.subscriptions[subIndex].cycleStartDate = receipt.previousCycleStart
        data.subscriptions[subIndex].paidUntil = receipt.previousPaidUntil
        persist()
        return true
    }

    public func updateSettings(_ mutate: (inout AppSettings) -> Void) {
        mutate(&data.settings)
        persist()
    }

    private func sortedSubscriptions(_ list: [Subscription]) -> [Subscription] {
        list.sorted { lhs, rhs in
            if lhs.paidUntil != rhs.paidUntil {
                return lhs.paidUntil < rhs.paidUntil
            }
            return lhs.name.localizedCaseInsensitiveCompare(rhs.name) == .orderedAscending
        }
    }

    private func persist() {
        let dir = fileURL.deletingLastPathComponent()
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        if let encoded = try? encoder.encode(data) {
            try? encoded.write(to: fileURL, options: .atomic)
        }
    }

    private static func load(from url: URL) -> PersistedData {
        guard let raw = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode(PersistedData.self, from: raw)
        else {
            return PersistedData()
        }
        return decoded
    }
}
