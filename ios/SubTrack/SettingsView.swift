import SwiftUI

struct SettingsView: View {
    @Environment(\.forma) private var forma
    @Environment(\.scenePhase) private var scenePhase
    let store: AppStore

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
            }
            .padding(.horizontal, 20)
            .padding(.top, 10)
            .padding(.bottom, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Настройки")
                        .font(FormaFont.font(size: 28, weight: .semibold))
                        .tracking(-0.7)
                        .foregroundStyle(forma.ink)
                        .padding(.bottom, 18)

                    FormaDivider()

                    // Row 1: Theme
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Тема")
                            .font(FormaFont.font(size: 15, weight: .medium))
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
                                .font(FormaFont.font(size: 15, weight: .medium))
                                .foregroundStyle(forma.ink)
                            Text("Локальное время напоминаний")
                                .font(FormaFont.font(size: 13, weight: .regular))
                                .foregroundStyle(forma.muted)
                        }
                        Spacer()
                        FormaTimePickerButton(
                            hour: store.settings.reminderHour,
                            minute: store.settings.reminderMinute
                        ) { h, m in
                            store.setReminderTime(hour: h, minute: m)
                        }
                    }
                    .padding(.vertical, 16)

                    FormaDivider()

                    // Row 3: Notifications
                    HStack {
                        VStack(alignment: .leading, spacing: 5) {
                            Text("Уведомления")
                                .font(FormaFont.font(size: 15, weight: .medium))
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
                    .padding(.vertical, 16)

                    FormaDivider()

                    // Row 4: Exchange rates
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Курсы к рублю")
                                .font(FormaFont.font(size: 15, weight: .medium))
                                .foregroundStyle(forma.ink)
                            Text(Formatting.formatExchangeRatesSummary(store.settings.exchangeRates))
                                .font(FormaFont.font(size: 13, weight: .regular))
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
                    .padding(.vertical, 16)

                    FormaDivider()
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 88)
            }
        }
        .background(forma.bg)
        .onAppear {
            Task { await store.refreshNotificationStatus() }
        }
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .active {
                Task { await store.refreshNotificationStatus() }
            }
        }
        .sheet(isPresented: $showRatesSheet) {
            VStack(alignment: .leading, spacing: 14) {
                Text("Курсы к рублю")
                    .font(FormaFont.font(size: 19, weight: .semibold))
                    .foregroundStyle(forma.ink)
                Text("Сколько рублей выходит за 1 единицу валюты с учётом комиссии")
                    .font(FormaFont.font(size: 13, weight: .regular))
                    .foregroundStyle(forma.muted)
                FormaTextField(label: "1 zł (PLN) → ₽", text: $plnInput, placeholder: "22", keyboard: .decimalPad)
                FormaTextField(label: "1 $ (USD) → ₽", text: $usdInput, placeholder: "110", keyboard: .decimalPad)
                FormaTextField(
                    label: "1 € (EUR) → ₽",
                    text: $eurInput,
                    placeholder: "100",
                    keyboard: .decimalPad,
                    error: ratesError
                )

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
            .padding(.horizontal, 20)
            .padding(.top, 24)
            .padding(.bottom, 20)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(forma.bg)
            .environment(\.forma, forma)
            .presentationDetents([.height(450)])
            .presentationDragIndicator(.visible)
            .presentationBackground(forma.bg)
        }
    }
}
