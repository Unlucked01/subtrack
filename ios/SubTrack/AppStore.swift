import Foundation
import Observation
import SwiftUI

enum AppRoute: Hashable {
    case dashboard
    case details(String)
    case editor(String?)
    case settings
}

struct ToastMessage: Equatable, Identifiable {
    let id = UUID()
    let text: String
    let actionLabel: String?
    let onAction: (() -> Void)?

    static func == (lhs: ToastMessage, rhs: ToastMessage) -> Bool {
        lhs.id == rhs.id && lhs.text == rhs.text && lhs.actionLabel == rhs.actionLabel
    }
}

@Observable
@MainActor
final class AppStore {
    private let localStore: LocalStore
    let notifications: NotificationManager

    var subscriptions: [Subscription] = []
    var settings: AppSettings = AppSettings()
    var route: AppRoute = .dashboard
    var notificationsEnabled: Bool = false
    var toast: ToastMessage?
    var calendarSubscription: Subscription?

    private var toastDismissTask: Task<Void, Never>?

    init(
        localStore: LocalStore = LocalStore(fileURL: LocalStore.defaultStoreURL()),
        notifications: NotificationManager = NotificationManager()
    ) {
        self.localStore = localStore
        self.notifications = notifications
        self.subscriptions = localStore.subscriptions
        self.settings = localStore.settings

        notifications.onOpenSubscription = { [weak self] subId in
            self?.route = .details(subId)
        }

        Task {
            await refreshNotificationStatus()
        }
    }

    var today: CalendarDate { CalendarDate.today() }

    var monthlySummary: MonthlySummary {
        SubscriptionStatusCalculator.monthlySummary(
            subscriptions: subscriptions,
            exchangeRates: settings.exchangeRates
        )
    }

    var nearestSubscription: Subscription? {
        subscriptions.first
    }

    func subscription(byId id: String) -> Subscription? {
        subscriptions.first { $0.id == id }
    }

    func payments(for subscriptionId: String) -> [PaymentEvent] {
        localStore.payments(for: subscriptionId)
    }

    func refreshNotificationStatus() async {
        notificationsEnabled = await notifications.checkAuthorizationStatus()
    }

    func handleDeepLink(_ url: URL) {
        guard url.scheme == "subtrack", url.host == "subscription" else { return }
        let id = url.pathComponents.dropFirst().first
        if let id, !id.isEmpty {
            route = .details(id)
        }
    }

    func saveSubscription(_ subscription: Subscription, isNew: Bool) {
        let wasEmpty = subscriptions.isEmpty
        let saved = localStore.save(subscription)
        subscriptions = localStore.subscriptions

        let hasAnyReminder = saved.remind3Days || saved.remind1Day || saved.remindOnDueDate
        if wasEmpty && hasAnyReminder {
            Task {
                _ = await notifications.requestAuthorizationIfNeeded()
                await refreshNotificationStatus()
                notifications.schedule(subscription: saved, settings: settings)
            }
        } else {
            notifications.schedule(subscription: saved, settings: settings)
        }

        route = .dashboard
        if isNew {
            showToast(
                text: "Подписка сохранена",
                actionLabel: "В Календарь"
            ) { [weak self] in
                self?.openCalendar(for: saved)
            }
        } else {
            showToast(text: "Изменения сохранены")
        }
    }

    func deleteSubscription(id: String) {
        localStore.delete(subscriptionId: id)
        notifications.cancel(subscriptionId: id)
        subscriptions = localStore.subscriptions
        route = .dashboard
        showToast(text: "Подписка удалена")
    }

    func renewSubscription(id: String) {
        guard let receipt = localStore.renew(subscriptionId: id, today: today) else {
            showToast(text: "Подписка не найдена")
            return
        }
        subscriptions = localStore.subscriptions
        notifications.cancel(subscriptionId: id)
        if let updated = subscription(byId: id) {
            notifications.schedule(subscription: updated, settings: settings)
        }
        let dateText = Formatting.formatShortDate(receipt.newPaidUntil, currentYear: today.year)
        showToast(
            text: "Оплачено до \(dateText)",
            actionLabel: "Отменить",
            durationSeconds: 7
        ) { [weak self] in
            self?.undoRenewal(receipt)
        }
    }

    func undoRenewal(_ receipt: RenewalReceipt) {
        let ok = localStore.undoRenewal(receipt)
        subscriptions = localStore.subscriptions
        if ok, let restored = subscription(byId: receipt.subscriptionId) {
            notifications.schedule(subscription: restored, settings: settings)
            dismissToast()
        } else {
            showToast(text: "Не удалось отменить продление")
        }
    }

    func openCalendar(for subscription: Subscription) {
        calendarSubscription = subscription
    }

    func finishCalendar(saved: Bool) {
        calendarSubscription = nil
        if saved {
            showToast(text: "Событие добавлено в Календарь")
        }
    }

    func setThemeMode(_ mode: ThemeMode) {
        localStore.updateSettings { $0.themeMode = mode }
        settings = localStore.settings
    }

    func setReminderTime(hour: Int, minute: Int) {
        localStore.updateSettings {
            $0.reminderHour = hour
            $0.reminderMinute = minute
        }
        settings = localStore.settings
        notifications.rescheduleAll(subscriptions: subscriptions, settings: settings)
        showToast(text: "Время напоминаний: \(Formatting.formatTime(hour: hour, minute: minute))")
    }

    func setExchangeRates(_ rates: ExchangeRates) {
        localStore.updateSettings { $0.exchangeRates = rates }
        settings = localStore.settings
        notifications.rescheduleAll(subscriptions: subscriptions, settings: settings)
        showToast(text: "Курсы обновлены")
    }

    func sendTestNotification() {
        Task {
            let sent = await notifications.sendTestNotification()
            await refreshNotificationStatus()
            if sent {
                showToast(text: "Тестовое уведомление отправлено")
            } else {
                NotificationManager.openNotificationSettings()
                showToast(text: "Разрешите уведомления в настройках iOS")
            }
        }
    }

    func showToast(
        text: String,
        actionLabel: String? = nil,
        durationSeconds: Double = 4.5,
        onAction: (() -> Void)? = nil
    ) {
        toastDismissTask?.cancel()
        let msg = ToastMessage(text: text, actionLabel: actionLabel, onAction: onAction)
        toast = msg
        toastDismissTask = Task {
            try? await Task.sleep(for: .seconds(durationSeconds))
            guard !Task.isCancelled else { return }
            if toast?.id == msg.id {
                toast = nil
            }
        }
    }

    func dismissToast() {
        toastDismissTask?.cancel()
        toast = nil
    }
}
