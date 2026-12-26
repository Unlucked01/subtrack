import SwiftUI

/// Clean Forma-styled date field + custom monochrome calendar sheet (zero bulky system UIDatePicker).
struct FormaDateField: View {
    @Environment(\.forma) private var forma
    let label: String
    @Binding var selectedDate: CalendarDate

    @State private var isSheetOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(FormaFont.font(size: 13, weight: .medium))
                .foregroundStyle(forma.muted)

            Button {
                isSheetOpen = true
            } label: {
                HStack {
                    Text(Formatting.formatFullDate(selectedDate))
                        .font(FormaFont.font(size: 15, weight: .medium))
                        .monospacedDigit()
                        .foregroundStyle(forma.ink)
                    Spacer()
                    Image(systemName: "calendar")
                        .font(.system(size: 16, weight: .regular))
                        .foregroundStyle(isSheetOpen ? forma.accent : forma.muted)
                }
                .padding(.horizontal, 12)
                .frame(height: 44)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(forma.bg)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(isSheetOpen ? forma.accent : forma.line2, lineWidth: isSheetOpen ? 1.5 : 1)
                        )
                )
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .sheet(isPresented: $isSheetOpen) {
                FormaCalendarSheet(
                    selectedDate: $selectedDate,
                    onPick: { isSheetOpen = false }
                )
                .environment(\.forma, forma)
                .presentationDetents([.height(430)])
                .presentationDragIndicator(.visible)
                .presentationBackground(forma.bg)
            }
        }
    }
}

private struct FormaCalendarSheet: View {
    @Environment(\.forma) private var forma
    @Binding var selectedDate: CalendarDate
    let onPick: () -> Void

    @State private var displayedYear: Int = 2026
    @State private var displayedMonth: Int = 1

    private static let monthTitles = [
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    ]
    private static let weekdayLabels = ["Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"]

    private let today = CalendarDate.today()

    var body: some View {
        VStack(spacing: 14) {
            // Month navigation header
            HStack {
                Text("\(Self.monthTitles[max(0, min(11, displayedMonth - 1))]) \(String(displayedYear))")
                    .font(FormaFont.font(size: 17, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(forma.ink)
                Spacer()
                HStack(spacing: 6) {
                    monthNavButton(systemName: "chevron.left") { shiftMonth(-1) }
                    monthNavButton(systemName: "chevron.right") { shiftMonth(1) }
                }
            }

            // Weekday labels + day grid
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 6) {
                ForEach(Self.weekdayLabels, id: \.self) { day in
                    Text(day)
                        .font(FormaFont.font(size: 12, weight: .medium))
                        .foregroundStyle(forma.faint)
                        .frame(height: 24)
                }

                ForEach(buildDaysGrid(), id: \.date) { cell in
                    let isSelected = cell.date == selectedDate
                    let isToday = cell.date == today
                    Button {
                        selectedDate = cell.date
                        onPick()
                    } label: {
                        Text("\(cell.date.day)")
                            .font(FormaFont.font(size: 14.5, weight: isSelected || isToday ? .semibold : .regular))
                            .monospacedDigit()
                            .foregroundStyle(
                                isSelected
                                    ? forma.inverse
                                    : (cell.inDisplayedMonth ? forma.ink : forma.faint.opacity(0.42))
                            )
                            .frame(maxWidth: .infinity)
                            .frame(height: 38)
                            .background(
                                RoundedRectangle(cornerRadius: 9, style: .continuous)
                                    .fill(isSelected ? forma.ink : Color.clear)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                                            .stroke(
                                                !isSelected && isToday ? forma.accent : Color.clear,
                                                lineWidth: 1.4
                                            )
                                    )
                            )
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }

            FormaDivider()

            // Quick presets
            HStack(spacing: 10) {
                quickPill("Сегодня") {
                    selectedDate = today
                    onPick()
                }
                quickPill("+1 месяц") {
                    selectedDate = BillingDateCalculator.stepMonths(
                        from: today,
                        steps: 1,
                        anchorDay: today.day
                    )
                    onPick()
                }
                Spacer()
                Button("Закрыть", action: onPick)
                    .buttonStyle(.plain)
                    .font(FormaFont.font(size: 14, weight: .medium))
                    .foregroundStyle(forma.muted)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 22)
        .padding(.bottom, 16)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(forma.bg)
        .onAppear {
            displayedYear = selectedDate.year
            displayedMonth = selectedDate.month
        }
    }

    private func monthNavButton(systemName: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(forma.ink)
                .frame(width: 34, height: 34)
                .background(
                    RoundedRectangle(cornerRadius: 9, style: .continuous)
                        .fill(forma.canvas)
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func quickPill(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(FormaFont.font(size: 13, weight: .semibold))
                .foregroundStyle(forma.ink2)
                .padding(.horizontal, 12)
                .frame(height: 34)
                .background(
                    RoundedRectangle(cornerRadius: 9, style: .continuous)
                        .fill(forma.canvas)
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func shiftMonth(_ delta: Int) {
        let stepped = BillingDateCalculator.stepMonths(
            from: CalendarDate(year: displayedYear, month: displayedMonth, day: 1),
            steps: delta,
            anchorDay: 1
        )
        displayedYear = stepped.year
        displayedMonth = stepped.month
    }

    private struct DayCell {
        let date: CalendarDate
        let inDisplayedMonth: Bool
    }

    private func buildDaysGrid() -> [DayCell] {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let firstOfMonth = CalendarDate(year: displayedYear, month: displayedMonth, day: 1)
        let firstDate = firstOfMonth.toDate(hour: 12, minute: 0, timeZone: cal.timeZone)
        let weekday = cal.component(.weekday, from: firstDate)
        let leadingOffset = (weekday + 5) % 7

        let daysInCurrent = CalendarDate.daysInMonth(year: displayedYear, month: displayedMonth)
        let totalCells = ((leadingOffset + daysInCurrent + 6) / 7) * 7

        var cells: [DayCell] = []
        cells.reserveCapacity(totalCells)
        for index in 0..<totalCells {
            let dayOffset = index - leadingOffset
            let cellDate = firstOfMonth.addingDays(dayOffset)
            let inMonth = cellDate.year == displayedYear && cellDate.month == displayedMonth
            cells.append(DayCell(date: cellDate, inDisplayedMonth: inMonth))
        }
        return cells
    }
}

/// Clean Forma-styled time pill + sheet for reminder hour/minute.
struct FormaTimePickerButton: View {
    @Environment(\.forma) private var forma
    let hour: Int
    let minute: Int
    let onSelect: (Int, Int) -> Void

    @State private var isSheetOpen = false
    @State private var draftHour = 10
    @State private var draftMinute = 0

    private let quickMinutes = [0, 15, 30, 45]

    var body: some View {
        Button {
            draftHour = hour
            draftMinute = minute
            isSheetOpen = true
        } label: {
            Text(Formatting.formatTime(hour: hour, minute: minute))
                .font(FormaFont.font(size: 14.5, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(forma.ink)
                .padding(.horizontal, 14)
                .frame(height: 36)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(forma.canvas)
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .sheet(isPresented: $isSheetOpen) {
            VStack(alignment: .leading, spacing: 18) {
                Text("Время напоминаний")
                    .font(FormaFont.font(size: 18, weight: .semibold))
                    .foregroundStyle(forma.ink)

                HStack(spacing: 12) {
                    timeStepper(label: "Час", value: String(format: "%02d", draftHour)) {
                        draftHour = (draftHour + 23) % 24
                    } onPlus: {
                        draftHour = (draftHour + 1) % 24
                    }

                    Text(":")
                        .font(FormaFont.font(size: 22, weight: .semibold))
                        .foregroundStyle(forma.muted)
                        .padding(.top, 18)

                    timeStepper(label: "Минуты", value: String(format: "%02d", draftMinute)) {
                        draftMinute = (draftMinute + 55) % 60
                    } onPlus: {
                        draftMinute = (draftMinute + 5) % 60
                    }
                }

                HStack(spacing: 8) {
                    ForEach(quickMinutes, id: \.self) { m in
                        FormaToggleChip(
                            label: String(format: ":%02d", m),
                            selected: draftMinute == m
                        ) {
                            draftMinute = m
                        }
                    }
                }

                FormaPrimaryButton(title: "Готово") {
                    onSelect(draftHour, draftMinute)
                    isSheetOpen = false
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 24)
            .padding(.bottom, 20)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(forma.bg)
            .environment(\.forma, forma)
            .presentationDetents([.height(310)])
            .presentationDragIndicator(.visible)
            .presentationBackground(forma.bg)
        }
    }

    private func timeStepper(
        label: String,
        value: String,
        onMinus: @escaping () -> Void,
        onPlus: @escaping () -> Void
    ) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(FormaFont.font(size: 12.5, weight: .medium))
                .foregroundStyle(forma.muted)
            HStack(spacing: 10) {
                stepBtn("minus", action: onMinus)
                Text(value)
                    .font(FormaFont.font(size: 20, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(forma.ink)
                    .frame(maxWidth: .infinity)
                stepBtn("plus", action: onPlus)
            }
            .padding(.horizontal, 8)
            .frame(height: 46)
            .background(
                RoundedRectangle(cornerRadius: 11, style: .continuous)
                    .fill(forma.canvas)
            )
        }
    }

    private func stepBtn(_ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(forma.ink)
                .frame(width: 32, height: 32)
                .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(forma.bg))
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
