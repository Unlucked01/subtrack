import EventKit
import EventKitUI
import SwiftUI

/// Native iOS "New Event" sheet prefilled with the subscription renewal and monthly recurrence.
/// Runs out-of-process on iOS 17+ so no calendar permission prompt is needed.
struct CalendarEventEditor: UIViewControllerRepresentable {
    let subscription: Subscription
    let settings: AppSettings
    let onFinish: (Bool) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onFinish: onFinish)
    }

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let store = EKEventStore()
        let controller = EKEventEditViewController()
        controller.eventStore = store
        controller.event = Self.makeEvent(for: subscription, settings: settings, in: store)
        controller.editViewDelegate = context.coordinator
        return controller
    }

    func updateUIViewController(_ controller: EKEventEditViewController, context: Context) {}

    private static func makeEvent(
        for subscription: Subscription,
        settings: AppSettings,
        in store: EKEventStore
    ) -> EKEvent {
        let event = EKEvent(eventStore: store)
        event.title = CalendarEventBuilder.eventTitle(for: subscription, rates: settings.exchangeRates)
        event.notes = CalendarEventBuilder.eventDescription(for: subscription)
        let start = subscription.paidUntil.toDate(
            hour: settings.reminderHour,
            minute: settings.reminderMinute
        )
        event.startDate = start
        event.endDate = start.addingTimeInterval(30 * 60)
        event.timeZone = .current
        event.recurrenceRules = [
            EKRecurrenceRule(recurrenceWith: .monthly, interval: 1, end: nil),
        ]
        event.addAlarm(EKAlarm(relativeOffset: 0))
        return event
    }

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let onFinish: (Bool) -> Void

        init(onFinish: @escaping (Bool) -> Void) {
            self.onFinish = onFinish
        }

        func eventEditViewController(
            _ controller: EKEventEditViewController,
            didCompleteWith action: EKEventEditViewAction
        ) {
            onFinish(action == .saved)
        }
    }
}
