import AppKit
import Foundation
import SubTrackCore

@MainActor
enum CalendarLauncher {
    /// Writes a temporary `.ics` event file and opens it in native macOS Calendar (no permissions required).
    @discardableResult
    static func addToAppleCalendar(subscription: Subscription, settings: AppSettings) -> Bool {
        let ics = CalendarEventBuilder.buildICS(
            subscription: subscription,
            reminderHour: settings.reminderHour,
            reminderMinute: settings.reminderMinute,
            rates: settings.exchangeRates
        )
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("SubTrackCalendar", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)

        let safeName = subscription.name
            .replacingOccurrences(of: "/", with: "-")
            .replacingOccurrences(of: ":", with: "-")
        let filename = "SubTrack-\(safeName.isEmpty ? "Subscription" : safeName)-\(subscription.paidUntil.isoString).ics"
        let fileURL = dir.appendingPathComponent(filename)

        do {
            try ics.write(to: fileURL, atomically: true, encoding: .utf8)
            return NSWorkspace.shared.open(fileURL)
        } catch {
            return false
        }
    }

    static func openNotificationSettings() {
        if let url = URL(string: "x-apple.systempreferences:com.apple.Notifications-Settings.extension") {
            NSWorkspace.shared.open(url)
        }
    }
}
