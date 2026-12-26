import SubTrackCore
import SwiftUI

struct EditorView: View {
    @Environment(\.forma) private var forma
    let store: AppStore
    let subscriptionId: String?

    @State private var preset: ServicePreset = .claude
    @State private var selectedTierId: String? = ServicePreset.claude.defaultTierId
    @State private var name: String = ServicePreset.claude.defaultName
    @State private var planName: String = ServicePreset.claude.defaultTier?.planName ?? ""
    @State private var amountInput: String = ServicePreset.claude.defaultTier
        .map { Formatting.formatAmountForInput($0.amountMinor) } ?? ""
    @State private var currency: CurrencyCode = ServicePreset.claude.defaultTier?.currency ?? .eur
    @State private var paidUntilDate: Date = BillingDateCalculator.stepMonths(
        from: .today(),
        steps: 1,
        anchorDay: CalendarDate.today().day
    ).toDate(hour: 12, minute: 0)
    @State private var recipientNote: String = ""
    @State private var remind3Days: Bool = true
    @State private var remind1Day: Bool = true
    @State private var remindOnDueDate: Bool = true
    @State private var nameError: String?
    @State private var amountError: String?
    @State private var showDeleteConfirm: Bool = false
    @State private var didInitialize: Bool = false

    private var isEditing: Bool { subscriptionId != nil }
    private var showNameAndPlan: Bool { isEditing || preset == .custom }
    private var showCustomAmount: Bool { preset == .custom || selectedTierId == nil }

    private var rubEstimateText: String? {
        guard currency != .rub, let minor = Formatting.parseAmountToMinor(amountInput) else { return nil }
        let rub = store.settings.exchangeRates.convertToRubMinor(amountMinor: minor, currency: currency)
        return Formatting.formatRubEstimate(rub)
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text(isEditing ? "Редактирование" : "Новая подписка")
                        .font(FormaFont.font(size: 24, weight: .semibold))
                        .tracking(-0.5)
                        .foregroundStyle(forma.ink)

                    // Service selector
                    VStack(alignment: .leading, spacing: 6) {
                        fieldLabel("Сервис")
                        FormaSegmentedControl(
                            options: ServicePreset.allCases,
                            selected: preset,
                            label: \.displayLabel,
                            onSelect: selectPreset
                        )
                    }

                    // Poland plan tiers
                    if !preset.tiers.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            fieldLabel("Тариф · Польша")
                            FormaFlowLayout(spacing: 8) {
                                ForEach(preset.tiers) { tier in
                                    let price = Formatting.formatMoney(tier.amountMinor, currency: tier.currency)
                                    FormaToggleChip(
                                        label: "\(tier.planName) · \(price)",
                                        selected: selectedTierId == tier.id
                                    ) {
                                        selectTier(tier.id)
                                    }
                                }
                                FormaToggleChip(label: "Свой", selected: selectedTierId == nil) {
                                    selectTier(nil)
                                }
                            }
                            if !showCustomAmount, let tier = preset.tier(byId: selectedTierId) {
                                let price = Formatting.formatMoney(tier.amountMinor, currency: tier.currency)
                                let line = rubEstimateText.map { "\(price) (\($0)) · раз в месяц" }
                                    ?? "\(price) · раз в месяц"
                                Text(line)
                                    .font(FormaFont.font(size: 12.5, weight: .regular))
                                    .monospacedDigit()
                                    .foregroundStyle(forma.muted)
                            }
                        }
                    }

                    if showNameAndPlan || nameError != nil {
                        FormaTextField(
                            label: "Название",
                            text: $name,
                            placeholder: "Например, Cursor",
                            error: nameError
                        )
                        .onChange(of: name) { _, newValue in
                            if newValue.count > 60 { name = String(newValue.prefix(60)) }
                            nameError = nil
                        }

                        FormaTextField(
                            label: "Тариф (необязательно)",
                            text: $planName,
                            placeholder: "Например, Pro"
                        )
                        .onChange(of: planName) { _, newValue in
                            if newValue.count > 40 { planName = String(newValue.prefix(40)) }
                        }
                    }

                    if showCustomAmount || amountError != nil {
                        VStack(alignment: .leading, spacing: 8) {
                            FormaTextField(
                                label: "Сумма в месяц",
                                text: $amountInput,
                                placeholder: "2200",
                                error: amountError
                            )
                            .onChange(of: amountInput) { _, _ in
                                amountError = nil
                            }

                            FormaSegmentedControl(
                                options: CurrencyCode.allCases,
                                selected: currency,
                                label: \.symbol
                            ) { next in
                                currency = next
                                selectedTierId = nil
                            }

                            if let rub = rubEstimateText {
                                Text("\(rub) в месяц")
                                    .font(FormaFont.font(size: 12.5, weight: .regular))
                                    .monospacedDigit()
                                    .foregroundStyle(forma.muted)
                            }
                        }
                    }

                    // Paid until (any date!)
                    VStack(alignment: .leading, spacing: 6) {
                        fieldLabel("Оплачено до")
                        HStack {
                            DatePicker(
                                "",
                                selection: $paidUntilDate,
                                displayedComponents: .date
                            )
                            .labelsHidden()
                            .datePickerStyle(.field)
                            Spacer()
                            Text(Formatting.formatFullDate(CalendarDate(from: paidUntilDate)))
                                .font(FormaFont.font(size: 13, weight: .medium))
                                .monospacedDigit()
                                .foregroundStyle(forma.muted)
                        }
                        .padding(.horizontal, 12)
                        .frame(height: 38)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(forma.bg)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .stroke(forma.line2, lineWidth: 1)
                                )
                        )
                    }

                    FormaTextField(
                        label: "Кому переводить (необязательно)",
                        text: $recipientNote,
                        placeholder: "Например, Егор · СБП"
                    )
                    .onChange(of: recipientNote) { _, newValue in
                        if newValue.count > 120 { recipientNote = String(newValue.prefix(120)) }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        fieldLabel("Напоминания")
                        HStack(spacing: 8) {
                            FormaToggleChip(label: "За 3 дня", selected: remind3Days) {
                                remind3Days.toggle()
                            }
                            FormaToggleChip(label: "За 1 день", selected: remind1Day) {
                                remind1Day.toggle()
                            }
                            FormaToggleChip(label: "В день", selected: remindOnDueDate) {
                                remindOnDueDate.toggle()
                            }
                        }
                    }
                }
                .padding(.horizontal, 22)
                .padding(.top, 4)
                .padding(.bottom, 24)
            }

            FormaDivider()
            FormaPrimaryButton(title: "Сохранить", action: handleSave)
                .padding(.horizontal, 22)
                .padding(.vertical, 14)
        }
        .background(forma.bg)
        .onAppear(perform: loadExistingIfNeeded)
        .alert("Удалить подписку?", isPresented: $showDeleteConfirm) {
            Button("Удалить", role: .destructive) {
                if let id = subscriptionId {
                    store.deleteSubscription(id: id)
                }
            }
            Button("Отмена", role: .cancel) {}
        } message: {
            Text("Запись и история её продлений будут удалены.")
        }
    }

    private var topBar: some View {
        HStack {
            Button("Отмена") {
                if let id = subscriptionId {
                    store.route = .details(id)
                } else {
                    store.route = .dashboard
                }
            }
            .buttonStyle(.plain)
            .font(FormaFont.font(size: 13.5, weight: .medium))
            .foregroundStyle(forma.muted)

            Spacer()

            if isEditing {
                Button("Удалить") {
                    showDeleteConfirm = true
                }
                .buttonStyle(.plain)
                .font(FormaFont.font(size: 13.5, weight: .medium))
                .foregroundStyle(forma.danger)
            }
        }
        .padding(.horizontal, 22)
        .padding(.top, 14)
        .padding(.bottom, 10)
    }

    private func fieldLabel(_ text: String) -> some View {
        Text(text)
            .font(FormaFont.font(size: 12.5, weight: .medium))
            .foregroundStyle(forma.muted)
    }

    private func loadExistingIfNeeded() {
        guard !didInitialize else { return }
        didInitialize = true
        guard let id = subscriptionId, let existing = store.subscription(byId: id) else { return }
        preset = existing.preset
        selectedTierId = existing.preset.findMatchingTier(
            planName: existing.planName,
            amountMinor: existing.amountMinor,
            currency: existing.currency
        )?.id
        name = existing.name
        planName = existing.planName
        amountInput = Formatting.formatAmountForInput(existing.amountMinor)
        currency = existing.currency
        paidUntilDate = existing.paidUntil.toDate(hour: 12, minute: 0)
        recipientNote = existing.recipientNote
        remind3Days = existing.remind3Days
        remind1Day = existing.remind1Day
        remindOnDueDate = existing.remindOnDueDate
    }

    private func selectPreset(_ next: ServicePreset) {
        guard next != preset else { return }
        preset = next
        nameError = nil
        amountError = nil
        if isEditing {
            selectedTierId = nil
            return
        }
        if let tier = next.defaultTier {
            selectedTierId = tier.id
            name = next.defaultName
            planName = tier.planName
            amountInput = Formatting.formatAmountForInput(tier.amountMinor)
            currency = tier.currency
        } else {
            selectedTierId = nil
            name = ""
            planName = ""
            amountInput = ""
            currency = .rub
        }
    }

    private func selectTier(_ tierId: String?) {
        amountError = nil
        if let tier = preset.tier(byId: tierId) {
            selectedTierId = tier.id
            planName = tier.planName
            amountInput = Formatting.formatAmountForInput(tier.amountMinor)
            currency = tier.currency
        } else {
            selectedTierId = nil
        }
    }

    private func handleSave() {
        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedPlan = planName.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedNote = recipientNote.trimmingCharacters(in: .whitespacesAndNewlines)
        let parsedAmount = Formatting.parseAmountToMinor(amountInput)

        nameError = trimmedName.isEmpty ? "Введите название" : nil
        amountError = parsedAmount == nil ? "Введите сумму больше 0" : nil
        guard nameError == nil, let amountMinor = parsedAmount else { return }

        let paidUntil = CalendarDate(from: paidUntilDate)
        let today = store.today

        if let id = subscriptionId, var existing = store.subscription(byId: id) {
            let dateChanged = existing.paidUntil != paidUntil
            existing.preset = preset
            existing.name = String(trimmedName.prefix(60))
            existing.planName = String(trimmedPlan.prefix(40))
            existing.amountMinor = amountMinor
            existing.currency = currency
            if dateChanged {
                existing.paidUntil = paidUntil
                existing.billingAnchorDay = paidUntil.day
                existing.cycleStartDate = BillingDateCalculator.initialCycleStart(
                    paidUntil: paidUntil,
                    today: today
                )
            }
            existing.recipientNote = String(trimmedNote.prefix(120))
            existing.remind3Days = remind3Days
            existing.remind1Day = remind1Day
            existing.remindOnDueDate = remindOnDueDate
            store.saveSubscription(existing, isNew: false)
        } else {
            let sub = Subscription(
                preset: preset,
                name: String(trimmedName.prefix(60)),
                planName: String(trimmedPlan.prefix(40)),
                amountMinor: amountMinor,
                currency: currency,
                cycleStartDate: BillingDateCalculator.initialCycleStart(paidUntil: paidUntil, today: today),
                paidUntil: paidUntil,
                billingAnchorDay: paidUntil.day,
                recipientNote: String(trimmedNote.prefix(120)),
                remind3Days: remind3Days,
                remind1Day: remind1Day,
                remindOnDueDate: remindOnDueDate
            )
            store.saveSubscription(sub, isNew: true)
        }
    }
}
