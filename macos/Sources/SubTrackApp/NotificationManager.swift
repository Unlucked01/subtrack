import Foundation
import SubTrackCore
@preconcurrency import UserNotifications

@MainActor
final class NotificationManager: NSObject, UNUserNotificationCenterDelegate {
    private let isBundledApp: Bool
    var onOpenSubscription: ((String) -> Void)?

    override init() {
        self.isBundledApp = Bundle.main.bundleURL.pathExtension == "app"
        super.init()
        if isBundledApp {
            UNUserNotificationCenter.current().delegate = self
        }
    }

    func checkAuthorizationStatus() async -> Bool {
        guard isBundledApp else { return false }
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        return settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional
    }

    func requestAuthorizationIfNeeded() async -> Bool {
        guard isBundledApp else { return false }
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .authorized, .provisional:
            return true
        case .notDetermined:
            return (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        default:
            return false
        }
    }

    func schedule(subscription: Subscription, settings: AppSettings) {
        guard isBundledApp else { return }
        let center = UNUserNotificationCenter.current()
        let ids = [3, 1, 0].map { "subtrack-\(subscription.id)-\($0)" }
        center.removePendingNotificationRequests(withIdentifiers: ids)

        let planned = ReminderPlanner.plan(
            subscription: subscription,
            hour: settings.reminderHour,
            minute: settings.reminderMinute,
            rates: settings.exchangeRates
        )

        for item in planned {
            let content = UNMutableNotificationContent()
            content.title = item.title
            content.body = item.body
            content.sound = .default
            content.userInfo = ["subscriptionId": item.subscriptionId]

            let comps = Calendar.current.dateComponents(
                [.year, .month, .day, .hour, .minute, .second],
                from: item.triggerDate
            )
            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            let request = UNNotificationRequest(identifier: item.identifier, content: content, trigger: trigger)
            center.add(request)
        }
    }

    func cancel(subscriptionId: String) {
        guard isBundledApp else { return }
        let center = UNUserNotificationCenter.current()
        let ids = [3, 1, 0].map { "subtrack-\(subscriptionId)-\($0)" }
        center.removePendingNotificationRequests(withIdentifiers: ids)
        center.removeDeliveredNotifications(withIdentifiers: ids)
    }

    func rescheduleAll(subscriptions: [Subscription], settings: AppSettings) {
        guard isBundledApp else { return }
        for sub in subscriptions {
            schedule(subscription: sub, settings: settings)
        }
    }

    func sendTestNotification() async -> Bool {
        guard isBundledApp else { return false }
        let granted = await requestAuthorizationIfNeeded()
        guard granted else { return false }

        let content = UNMutableNotificationContent()
        content.title = "Напоминания SubTrack работают"
        content.body = "Уведомления о продлении подписок будут приходить в выбранное время."
        content.sound = .default

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        let request = UNNotificationRequest(
            identifier: "subtrack-test-\(UUID().uuidString)",
            content: content,
            trigger: trigger
        )
        try? await UNUserNotificationCenter.current().add(request)
        return true
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .sound]
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse
    ) async {
        let subId = response.notification.request.content.userInfo["subscriptionId"] as? String
        if let subId {
            await MainActor.run {
                self.onOpenSubscription?(subId)
            }
        }
    }
}
