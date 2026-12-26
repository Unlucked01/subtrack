import SubTrackCore
import SwiftUI

struct SettingsView: View {
    @Environment(\.forma) private var forma
    let store: AppStore

    @State private var reminderTimeDate: Date = Date()
    @State private var showRatesSheet = false
    @State private var plnInput = ""
    @State private var usdInput = ""
    @State private var eurInput = ""
    @State private var ratesError: String?

    var body: some View {
        VStack(spacing: 0) {
            // Top bar
            HStack {
                Button {
                    store.route = .dashboard
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 13, weight: .semibold))
                        Text("Подписки")
                            .font(FormaFont.font(size: 13.5, weight: .medium))
                    }
                    .foregroundStyle(forma.muted)
                    .padding(.vertical, 6)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                Spacer()
            }
            .padding(.horizontal, 22)
            .padding(.top, 14)
            .padding(.bottom, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Настройки")
                        .font(FormaFont.font(size: 26, weight: .semibold))
                        .tracking(-0.6)
                        .foregroundStyle(forma.ink)
                        .padding(.bottom, 18)

                    FormaDivider()

                    // Row 1: Theme
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Тема")
                            .font(FormaFont.font(size: 14, weight: .medium))
                            .foregroundStyle(forma.ink)
                        FormaSegmentedControl(
                            options: ThemeMode.allCases,
                            selected: store.settings.themeMode,
                            label: \.label
                        ) { mode in
                            store.setThemeMode(mode)
                        }
                    }
                    .padding(.vertical, 16)

                    FormaDivider()

                    // Row 2: Push time
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Время пушей")
                                .font(FormaFont.font(size: 14, weight: .medium))
                                .foregroundStyle(forma.ink)
                            Text("Локальное время напоминаний")
                                .font(FormaFont.font(size: 12.5, weight: .regular))
                                .foregroundStyle(forma.muted)
                        }
                        Spacer()
                        DatePicker(
                            "",
                            selection: $reminderTimeDate,
                            displayedComponents: .hourAndMinute
                        )
                        .labelsHidden()
                        .onChange(of: reminderTimeDate) { _, newValue in
                            let comps = Calendar.current.dateComponents([.hour, .minute], from: newValue)
                            let h = comps.hour ?? 10
                            let m = comps.minute ?? 0
                            if h != store.settings.reminderHour || m != store.settings.reminderMinute {
                                store.setReminderTime(hour: h, minute: m)
                            }
                        }
                    }
                    .padding(.vertical, 14)

                    FormaDivider()

                    // Row 3: Notifications
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Уведомления")
                                .font(FormaFont.font(size: 14, weight: .medium))
                                .foregroundStyle(forma.ink)
                            FormaStatusDot(
                                status: store.notificationsEnabled ? .paid : .overdue,
                                text: store.notificationsEnabled ? "Включены" : "Отключены"
                            )
                        }
                        Spacer()
                        FormaSecondaryButton(title: "Тест", compact: true) {
                            store.sendTestNotification()
                        }
                    }
                    .padding(.vertical, 14)

                    FormaDivider()

                    // Row 4: Exchange rates
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Курсы к рублю")
                                .font(FormaFont.font(size: 14, weight: .medium))
                                .foregroundStyle(forma.ink)
                            Text(Formatting.formatExchangeRatesSummary(store.settings.exchangeRates))
                                .font(FormaFont.font(size: 12.5, weight: .regular))
                                .monospacedDigit()
                                .foregroundStyle(forma.muted)
                        }
                        Spacer(minLength: 10)
                        FormaSecondaryButton(title: "Курсы", compact: true) {
                            let r = store.settings.exchangeRates
                            plnInput = Formatting.formatAmountForInput(r.plnToRubMinor)
                            usdInput = Formatting.formatAmountForInput(r.usdToRubMinor)
                            eurInput = Formatting.formatAmountForInput(r.eurToRubMinor)
                            ratesError = nil
                            showRatesSheet = true
                        }
                    }
                    .padding(.vertical, 14)

                    FormaDivider()
                }
                .padding(.horizontal, 22)
                .padding(.bottom, 72)
            }
        }
        .background(forma.bg)
        .onAppear {
            reminderTimeDate = CalendarDate.today().toDate(
                hour: store.settings.reminderHour,
                minute: store.settings.reminderMinute
            )
            Task { await store.refreshNotificationStatus() }
        }
        .sheet(isPresented: $showRatesSheet) {
            VStack(alignment: .leading, spacing: 14) {
                Text("Курсы к рублю")
                    .font(FormaFont.font(size: 18, weight: .semibold))
                    .foregroundStyle(forma.ink)
                Text("Сколько рублей выходит за 1 единицу валюты с учётом комиссии")
                    .font(FormaFont.font(size: 12.5, weight: .regular))
                    .foregroundStyle(forma.muted)
                FormaTextField(label: "1 zł (PLN) → ₽", text: $plnInput, placeholder: "22")
                FormaTextField(label: "1 $ (USD) → ₽", text: $usdInput, placeholder: "110")
                FormaTextField(label: "1 € (EUR) → ₽", text: $eurInput, placeholder: "100", error: ratesError)

                HStack(spacing: 10) {
                    FormaSecondaryButton(title: "Отмена") {
                        showRatesSheet = false
                    }
                    FormaPrimaryButton(title: "Сохранить") {
                        guard let pln = Formatting.parseAmountToMinor(plnInput),
                              let usd = Formatting.parseAmountToMinor(usdInput),
                              let eur = Formatting.parseAmountToMinor(eurInput)
                        else {
                            ratesError = "Введите курсы больше 0"
                            return
                        }
                        store.setExchangeRates(
                            ExchangeRates(plnToRubMinor: pln, usdToRubMinor: usd, eurToRubMinor: eur)
                        )
                        showRatesSheet = false
                    }
                }
                .padding(.top, 4)
            }
            .padding(22)
            .frame(width: 340)
            .background(forma.bg)
            .environment(\.forma, forma)
        }
    }
}
