import SwiftUI

struct DetailsView: View {
    @Environment(\.forma) private var forma
    let store: AppStore
    let subscriptionId: String

    @State private var showHistory = false

    var body: some View {
        VStack(spacing: 0) {
            topBar

            if let sub = store.subscription(byId: subscriptionId) {
                content(for: sub)
            } else {
                notFoundView
            }
        }
        .background(forma.bg)
    }

    private var topBar: some View {
        HStack {
            Button {
                store.route = .dashboard
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 14, weight: .semibold))
                    Text("Подписки")
                        .font(FormaFont.font(size: 15, weight: .medium))
                }
                .foregroundStyle(forma.muted)
                .frame(height: 36)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Spacer()

            if store.subscription(byId: subscriptionId) != nil {
                Button("Изменить") {
                    store.dismissToast()
                    store.route = .editor(subscriptionId)
                }
                .buttonStyle(.plain)
                .font(FormaFont.font(size: 15, weight: .medium))
                .foregroundStyle(forma.muted)
                .frame(height: 36)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 10)
        .padding(.bottom, 8)
    }

    private func content(for sub: Subscription) -> some View {
        let today = store.today
        let snapshot = SubscriptionStatusCalculator.snapshot(subscription: sub, today: today)
        let renewal = BillingDateCalculator.calculateRenewal(
            paidUntil: sub.paidUntil,
            anchorDay: sub.billingAnchorDay,
            today: today
        )
        let renewDateLabel = Formatting.formatCompactDate(renewal.newPaidUntil, reference: today)
        let priceText = Formatting.formatMoney(sub.amountMinor, currency: sub.currency)
        let rubPart: String = sub.currency == .rub ? "" : " (\(Formatting.formatRubEstimate(store.settings.exchangeRates.convertToRubMinor(amountMinor: sub.amountMinor, currency: sub.currency))))"
        let statusLine: String = switch snapshot.status {
        case .overdue: "Просрочено на \(abs(snapshot.daysLeft)) дн."
        case .dueToday: "Срок оплаты сегодня"
        case .dueSoon, .paid: "Оплачено до \(Formatting.formatShortDate(sub.paidUntil, currentYear: today.year))"
        }
        let payments = store.payments(for: sub.id)

        return ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(Formatting.displayTitle(name: sub.name, planName: sub.planName))
                    .font(FormaFont.font(size: 28, weight: .semibold))
                    .tracking(-0.7)
                    .foregroundStyle(forma.ink)

                Text("\(priceText)\(rubPart) · раз в месяц")
                    .font(FormaFont.font(size: 14, weight: .regular))
                    .monospacedDigit()
                    .foregroundStyle(forma.muted)
                    .padding(.top, 4)

                // Hero countdown
                VStack(alignment: .leading, spacing: 9) {
                    Text(Formatting.formatCountdownHeadline(daysLeft: snapshot.daysLeft, status: snapshot.status))
                        .font(FormaFont.font(size: 40, weight: .medium))
                        .tracking(-1.2)
                        .monospacedDigit()
                        .foregroundStyle(forma.ink)

                    FormaStatusDot(status: snapshot.status, text: statusLine)

                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(forma.line)
                            Capsule()
                                .fill(forma.statusColor(for: snapshot.status))
                                .frame(width: geo.size.width * max(0, min(1, snapshot.progress)))
                        }
                    }
                    .frame(height: 2)
                    .padding(.top, 4)
                }
                .padding(.vertical, 24)

                // Two main actions
                VStack(spacing: 10) {
                    FormaPrimaryButton(title: "Оплатил · продлить до \(renewDateLabel)") {
                        store.renewSubscription(id: sub.id)
                    }
                    FormaSecondaryButton(title: "В Календарь", systemImage: "calendar") {
                        store.openCalendar(for: sub)
                    }
                }

                // Key-value metadata
                VStack(spacing: 0) {
                    FormaDivider()
                    if !sub.recipientNote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        kvRow(label: "Кому переводить", value: sub.recipientNote)
                        FormaDivider()
                    }
                    kvRow(
                        label: "Напоминания",
                        value: "\(Formatting.formatReminderSummary(remind3Days: sub.remind3Days, remind1Day: sub.remind1Day, remindOnDueDate: sub.remindOnDueDate)) · \(Formatting.formatTime(hour: store.settings.reminderHour, minute: store.settings.reminderMinute))"
                    )
                    FormaDivider()
                    Button {
                        showHistory = true
                    } label: {
                        HStack {
                            Text("История оплат")
                                .font(FormaFont.font(size: 14, weight: .regular))
                                .foregroundStyle(forma.muted)
                            Spacer()
                            Text(payments.isEmpty ? "Нет записей" : "\(payments.count) продл. ›")
                                .font(FormaFont.font(size: 14, weight: .semibold))
                                .monospacedDigit()
                                .foregroundStyle(forma.ink)
                        }
                        .padding(.vertical, 15)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    FormaDivider()
                }
                .padding(.top, 26)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 88)
        }
        .sheet(isPresented: $showHistory) {
            PaymentHistorySheet(
                title: Formatting.displayTitle(name: sub.name, planName: sub.planName),
                payments: payments,
                onClose: { showHistory = false }
            )
            .environment(\.forma, forma)
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .presentationBackground(forma.bg)
        }
    }

    private func kvRow(label: String, value: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            Text(label)
                .font(FormaFont.font(size: 14, weight: .regular))
                .foregroundStyle(forma.muted)
            Spacer(minLength: 8)
            Text(value)
                .font(FormaFont.font(size: 14, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(forma.ink)
                .multilineTextAlignment(.trailing)
        }
        .padding(.vertical, 15)
    }

    private var notFoundView: some View {
        VStack(spacing: 14) {
            Spacer()
            Text("Подписка не найдена")
                .font(FormaFont.font(size: 17, weight: .semibold))
                .foregroundStyle(forma.ink)
            FormaSecondaryButton(title: "Вернуться к списку", compact: true) {
                store.route = .dashboard
            }
            Spacer()
        }
    }
}

private struct PaymentHistorySheet: View {
    @Environment(\.forma) private var forma
    let title: String
    let payments: [PaymentEvent]
    let onClose: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("История оплат · \(title)")
                    .font(FormaFont.font(size: 17, weight: .semibold))
                    .foregroundStyle(forma.ink)
                    .lineLimit(1)
                Spacer()
                Button("Готово", action: onClose)
                    .buttonStyle(.plain)
                    .font(FormaFont.font(size: 14.5, weight: .semibold))
                    .foregroundStyle(forma.ink)
            }
            .padding(.horizontal, 20)
            .padding(.top, 22)
            .padding(.bottom, 14)
            FormaDivider()

            if payments.isEmpty {
                VStack {
                    Spacer()
                    Text("Продлений ещё не было")
                        .font(FormaFont.font(size: 14, weight: .regular))
                        .foregroundStyle(forma.muted)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
            } else {
                ScrollView {
                    VStack(spacing: 0) {
                        ForEach(payments) { payment in
                            HStack {
                                Text(Formatting.formatFullDate(payment.periodStart))
                                    .font(FormaFont.font(size: 13.5, weight: .regular))
                                    .monospacedDigit()
                                    .foregroundStyle(forma.muted)
                                Spacer()
                                Text("\(Formatting.formatMoney(payment.amountMinor, currency: payment.currency)) · до \(Formatting.formatFullDate(payment.periodEnd))")
                                    .font(FormaFont.font(size: 13.5, weight: .semibold))
                                    .monospacedDigit()
                                    .foregroundStyle(forma.ink)
                            }
                            .padding(.horizontal, 20)
                            .padding(.vertical, 13)
                            FormaDivider().padding(.horizontal, 20)
                        }
                    }
                }
            }
        }
        .background(forma.bg)
    }
}
