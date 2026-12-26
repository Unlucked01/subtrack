import SwiftUI

struct DashboardView: View {
    @Environment(\.forma) private var forma
    let store: AppStore

    var body: some View {
        VStack(spacing: 0) {
            // Header
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Подписки")
                        .font(FormaFont.font(size: 28, weight: .semibold))
                        .tracking(-0.7)
                        .foregroundStyle(forma.ink)
                    if !store.subscriptions.isEmpty {
                        Text(Formatting.formatActiveCount(store.subscriptions.count))
                            .font(FormaFont.font(size: 13.5, weight: .regular))
                            .monospacedDigit()
                            .foregroundStyle(forma.muted)
                    }
                }
                Spacer()
                Button {
                    store.route = .settings
                } label: {
                    Image(systemName: "gearshape")
                        .font(.system(size: 18, weight: .regular))
                        .foregroundStyle(forma.ink)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Настройки")

                FormaPrimaryButton(title: "Новая", compact: true, systemImage: "plus") {
                    store.route = .editor(nil)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 14)
            .padding(.bottom, 14)

            if store.subscriptions.isEmpty {
                FormaDivider().padding(.horizontal, 20)
                emptyState
            } else {
                summaryStrip
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(store.subscriptions) { sub in
                            subscriptionRow(sub)
                            FormaDivider().padding(.horizontal, 20)
                        }
                    }
                    .padding(.bottom, 88)
                }
            }
        }
        .background(forma.bg)
    }

    private var summaryStrip: some View {
        let summary = store.monthlySummary
        let originalBreakdown = Formatting.formatOriginalCurrenciesBreakdown(summary)
        let nearest = store.nearestSubscription
        let nearestLabel = nearest.map {
            "\($0.name) · \(Formatting.formatCompactDate($0.paidUntil, reference: store.today))"
        } ?? ""

        return VStack(spacing: 0) {
            FormaDivider().padding(.horizontal, 20)
            HStack(alignment: .top, spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("В месяц")
                        .font(FormaFont.font(size: 12, weight: .medium))
                        .foregroundStyle(forma.muted)
                    Text(Formatting.formatMonthlyRubSummary(summary))
                        .font(FormaFont.font(size: 18, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(forma.ink)
                        .lineLimit(1)
                    if let originalBreakdown {
                        Text(originalBreakdown)
                            .font(FormaFont.font(size: 12.5, weight: .regular))
                            .monospacedDigit()
                            .foregroundStyle(forma.muted)
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 2) {
                    Text("Ближайшая")
                        .font(FormaFont.font(size: 12, weight: .medium))
                        .foregroundStyle(forma.muted)
                    Text(nearestLabel)
                        .font(FormaFont.font(size: 14, weight: .medium))
                        .monospacedDigit()
                        .foregroundStyle(forma.ink)
                        .lineLimit(1)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 14)
            FormaDivider().padding(.horizontal, 20)
        }
    }

    private func subscriptionRow(_ sub: Subscription) -> some View {
        let snapshot = SubscriptionStatusCalculator.snapshot(subscription: sub, today: store.today)
        let priceText = Formatting.formatMoney(sub.amountMinor, currency: sub.currency)
        let rubText: String? = sub.currency == .rub ? nil : Formatting.formatRubEstimate(
            store.settings.exchangeRates.convertToRubMinor(amountMinor: sub.amountMinor, currency: sub.currency)
        )

        return Button {
            store.route = .details(sub.id)
        } label: {
            VStack(alignment: .leading, spacing: 7) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    HStack(spacing: 5) {
                        Text(sub.name)
                            .font(FormaFont.font(size: 15.5, weight: .semibold))
                            .foregroundStyle(forma.ink)
                            .lineLimit(1)
                        if !sub.planName.isEmpty {
                            Text(sub.planName)
                                .font(FormaFont.font(size: 14, weight: .regular))
                                .foregroundStyle(forma.muted)
                                .lineLimit(1)
                        }
                    }
                    Spacer(minLength: 8)
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(priceText)
                            .font(FormaFont.font(size: 15.5, weight: .semibold))
                            .monospacedDigit()
                            .foregroundStyle(forma.ink)
                        if let rubText {
                            Text(rubText)
                                .font(FormaFont.font(size: 13, weight: .regular))
                                .monospacedDigit()
                                .foregroundStyle(forma.muted)
                        }
                    }
                }

                HStack(alignment: .center) {
                    FormaStatusDot(
                        status: snapshot.status,
                        text: Formatting.formatStatusRow(daysLeft: snapshot.daysLeft, status: snapshot.status)
                    )
                    Spacer(minLength: 8)
                    Text("до \(Formatting.formatCompactDate(sub.paidUntil, reference: store.today))")
                        .font(FormaFont.font(size: 13, weight: .regular))
                        .monospacedDigit()
                        .foregroundStyle(forma.muted)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 15)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var emptyState: some View {
        VStack(spacing: 12) {
            Spacer()
            Text("Подписок пока нет")
                .font(FormaFont.font(size: 18, weight: .semibold))
                .foregroundStyle(forma.ink)
            Text("Добавьте Claude, ChatGPT, Gemini или любую свою подписку — приложение напомнит вовремя скинуть деньги.")
                .font(FormaFont.font(size: 14, weight: .regular))
                .foregroundStyle(forma.muted)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 300)
            Spacer().frame(height: 6)
            FormaPrimaryButton(title: "Добавить подписку", compact: true, systemImage: "plus") {
                store.route = .editor(nil)
            }
            Spacer()
        }
        .padding(.horizontal, 28)
    }
}
