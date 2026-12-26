import AppKit
import SubTrackCore
import SwiftUI

struct MenuBarView: View {
    @Environment(\.forma) private var forma
    @Environment(\.openWindow) private var openWindow
    let store: AppStore

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("SubTrack")
                    .font(FormaFont.font(size: 14, weight: .semibold))
                    .foregroundStyle(forma.ink)
                Spacer()
                if !store.subscriptions.isEmpty {
                    Text(Formatting.formatMonthlyRubSummary(store.monthlySummary))
                        .font(FormaFont.font(size: 12.5, weight: .medium))
                        .monospacedDigit()
                        .foregroundStyle(forma.muted)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)

            FormaDivider()

            if store.subscriptions.isEmpty {
                Text("Подписок пока нет")
                    .font(FormaFont.font(size: 13, weight: .regular))
                    .foregroundStyle(forma.muted)
                    .padding(14)
            } else {
                VStack(spacing: 0) {
                    ForEach(store.subscriptions.prefix(5)) { sub in
                        let snap = SubscriptionStatusCalculator.snapshot(subscription: sub, today: store.today)
                        let price = Formatting.formatMoney(sub.amountMinor, currency: sub.currency)
                        let rub: String? = sub.currency == .rub ? nil : Formatting.formatRubEstimate(
                            store.settings.exchangeRates.convertToRubMinor(
                                amountMinor: sub.amountMinor,
                                currency: sub.currency
                            )
                        )
                        Button {
                            store.route = .details(sub.id)
                            openWindow(id: "main")
                            NSApplication.shared.activate(ignoringOtherApps: true)
                        } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                HStack {
                                    Text(Formatting.displayTitle(name: sub.name, planName: sub.planName))
                                        .font(FormaFont.font(size: 13, weight: .semibold))
                                        .foregroundStyle(forma.ink)
                                        .lineLimit(1)
                                    Spacer()
                                    Text(rub ?? price)
                                        .font(FormaFont.font(size: 12.5, weight: .medium))
                                        .monospacedDigit()
                                        .foregroundStyle(forma.ink)
                                }
                                FormaStatusDot(
                                    status: snap.status,
                                    text: Formatting.formatStatusRow(daysLeft: snap.daysLeft, status: snap.status)
                                )
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        FormaDivider().padding(.horizontal, 14)
                    }
                }
            }

            HStack(spacing: 8) {
                FormaPrimaryButton(title: "Открыть SubTrack", compact: true) {
                    openWindow(id: "main")
                    NSApplication.shared.activate(ignoringOtherApps: true)
                }
                Spacer()
                Button("Выход") {
                    NSApplication.shared.terminate(nil)
                }
                .buttonStyle(.plain)
                .font(FormaFont.font(size: 12.5, weight: .medium))
                .foregroundStyle(forma.muted)
            }
            .padding(12)
        }
        .frame(width: 290)
        .background(forma.bg)
    }
}
