import Foundation
import XCTest
@testable import SubTrackCore

final class SubTrackCoreTests: XCTestCase {

    func testPolandPresetsAndRubConversion() {
        XCTAssertEqual(ServicePreset.claude.defaultTier?.planName, "Pro")
        XCTAssertEqual(ServicePreset.claude.defaultTier?.amountMinor, 2_214)
        XCTAssertEqual(ServicePreset.claude.defaultTier?.currency, .eur)
        XCTAssertEqual(ServicePreset.claude.tiers.count, 3)

        XCTAssertEqual(ServicePreset.chatgpt.defaultTier?.planName, "Plus")
        XCTAssertEqual(ServicePreset.chatgpt.defaultTier?.amountMinor, 9_999)
        XCTAssertEqual(ServicePreset.chatgpt.defaultTier?.currency, .pln)
        XCTAssertEqual(ServicePreset.chatgpt.tiers.count, 4)

        XCTAssertEqual(ServicePreset.gemini.defaultTier?.planName, "AI Pro")
        XCTAssertEqual(ServicePreset.gemini.defaultTier?.amountMinor, 9_799)
        XCTAssertEqual(ServicePreset.gemini.defaultTier?.currency, .pln)
        XCTAssertEqual(ServicePreset.gemini.tiers.count, 4)

        let rates = ExchangeRates()
        XCTAssertEqual(rates.convertToRubMinor(amountMinor: 9_999, currency: .pln), 219_978)
        XCTAssertEqual(Formatting.formatRubEstimate(219_978), "≈ 2\u{00A0}200 ₽")
        XCTAssertEqual(Formatting.formatRubEstimate(rates.convertToRubMinor(amountMinor: 2_214, currency: .eur)), "≈ 2\u{00A0}214 ₽")
        XCTAssertEqual(Formatting.formatRubEstimate(rates.convertToRubMinor(amountMinor: 9_799, currency: .pln)), "≈ 2\u{00A0}156 ₽")
    }

    func testAnchorDayDoesNotDriftAcrossFebruaryAndMultiMonthOverdue() {
        let feb = BillingDateCalculator.stepMonths(
            from: CalendarDate(year: 2026, month: 1, day: 31),
            steps: 1,
            anchorDay: 31
        )
        XCTAssertEqual(feb, CalendarDate(year: 2026, month: 2, day: 28))

        let mar = BillingDateCalculator.stepMonths(from: feb, steps: 1, anchorDay: 31)
        XCTAssertEqual(mar, CalendarDate(year: 2026, month: 3, day: 31))

        let jump = BillingDateCalculator.calculateRenewal(
            paidUntil: CalendarDate(year: 2026, month: 9, day: 30),
            anchorDay: 31,
            today: CalendarDate(year: 2026, month: 12, day: 26)
        )
        XCTAssertEqual(jump.newCycleStart, CalendarDate(year: 2026, month: 11, day: 30))
        XCTAssertEqual(jump.newPaidUntil, CalendarDate(year: 2026, month: 12, day: 31))
        XCTAssertEqual(jump.periodsAdvanced, 3)
    }

    func testAmountParsingAndFormatting() {
        XCTAssertEqual(Formatting.parseAmountToMinor("2200"), 220_000)
        XCTAssertEqual(Formatting.parseAmountToMinor("99,99"), 9_999)
        XCTAssertEqual(Formatting.parseAmountToMinor("22.14"), 2_214)
        XCTAssertEqual(Formatting.parseAmountToMinor("1 500,5"), 150_050)
        XCTAssertNil(Formatting.parseAmountToMinor("0"))
        XCTAssertNil(Formatting.parseAmountToMinor("-10"))
        XCTAssertNil(Formatting.parseAmountToMinor("19.999"))
        XCTAssertEqual(Formatting.formatDaysPlural(1), "1 день")
        XCTAssertEqual(Formatting.formatDaysPlural(2), "2 дня")
        XCTAssertEqual(Formatting.formatDaysPlural(5), "5 дней")
        XCTAssertEqual(Formatting.formatDaysPlural(11), "11 дней")
    }

    func testICSGenerationContainsMonthlyRRuleAndEscapedFields() {
        let sub = Subscription(
            id: "claude-1",
            preset: .claude,
            name: "Claude",
            planName: "Pro",
            amountMinor: 2_214,
            currency: .eur,
            cycleStartDate: CalendarDate(year: 2026, month: 11, day: 28),
            paidUntil: CalendarDate(year: 2026, month: 12, day: 28),
            billingAnchorDay: 28,
            recipientNote: "Егор, СБП; перевод"
        )
        let tz = TimeZone(identifier: "Europe/Moscow")!
        let ics = CalendarEventBuilder.buildICS(
            subscription: sub,
            reminderHour: 10,
            reminderMinute: 0,
            rates: ExchangeRates(),
            timeZone: tz,
            now: Date(timeIntervalSince1970: 1_798_272_000)
        )
        XCTAssertTrue(ics.contains("BEGIN:VCALENDAR"))
        XCTAssertTrue(ics.contains("RRULE:FREQ=MONTHLY"))
        XCTAssertTrue(ics.contains("DTSTART;TZID=Europe/Moscow:20261228T100000"))
        XCTAssertTrue(ics.contains("DTEND;TZID=Europe/Moscow:20261228T103000"))
        XCTAssertTrue(ics.contains("SUMMARY:Оплатить Claude Pro — 22\\,14 € (≈ 2\u{00A0}214 ₽)"))
        XCTAssertTrue(ics.contains("DESCRIPTION:Кому переводить: Егор\\, СБП\\; перевод\\nНапоминание из SubTrack."))
    }

    func testReminderPlannerSkipsPastSlots() {
        let tz = TimeZone(identifier: "Europe/Moscow")!
        let sub = Subscription(
            id: "sub-1",
            preset: .chatgpt,
            name: "ChatGPT",
            planName: "Plus",
            amountMinor: 9_999,
            currency: .pln,
            cycleStartDate: CalendarDate(year: 2026, month: 11, day: 28),
            paidUntil: CalendarDate(year: 2026, month: 12, day: 28),
            billingAnchorDay: 28,
            recipientNote: "Егор"
        )
        let now = CalendarDate(year: 2026, month: 12, day: 26).toDate(hour: 12, minute: 0, timeZone: tz)
        let planned = ReminderPlanner.plan(subscription: sub, hour: 10, minute: 0, rates: ExchangeRates(), timeZone: tz, now: now)
        // Dec 25 (3d before) is in the past; Dec 27 (1d) and Dec 28 (0d) remain
        XCTAssertEqual(planned.map(\.offsetDays), [1, 0])
        XCTAssertEqual(planned[0].title, "Завтра оплата ChatGPT Plus")
        XCTAssertEqual(planned[1].title, "Сегодня оплата ChatGPT Plus")
    }

    func testLocalStoreCrudAtomicRenewUndoAndStaleUndoGuard() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        defer { try? FileManager.default.removeItem(at: dir) }
        let file = dir.appendingPathComponent("store.json")

        let store = LocalStore(fileURL: file)
        let sub = Subscription(
            id: "sub-claude",
            preset: .claude,
            name: "Claude",
            planName: "Pro",
            amountMinor: 2_214,
            currency: .eur,
            cycleStartDate: CalendarDate(year: 2026, month: 1, day: 31),
            paidUntil: CalendarDate(year: 2026, month: 2, day: 28),
            billingAnchorDay: 31
        )
        store.save(sub)

        let today = CalendarDate(year: 2026, month: 2, day: 27)
        let receipt = try XCTUnwrap(store.renew(subscriptionId: sub.id, today: today))
        XCTAssertEqual(receipt.newPaidUntil, CalendarDate(year: 2026, month: 3, day: 31))
        XCTAssertEqual(store.payments(for: sub.id).count, 1)

        // Reload from disk verifies persistence
        let reloaded = LocalStore(fileURL: file)
        XCTAssertEqual(reloaded.subscription(byId: sub.id)?.paidUntil, CalendarDate(year: 2026, month: 3, day: 31))
        XCTAssertTrue(reloaded.undoRenewal(receipt))
        XCTAssertFalse(reloaded.undoRenewal(receipt)) // idempotent
        XCTAssertEqual(reloaded.subscription(byId: sub.id)?.paidUntil, CalendarDate(year: 2026, month: 2, day: 28))
        XCTAssertTrue(reloaded.payments(for: sub.id).isEmpty)

        // Renew again, then manually edit paidUntil -> stale undo must be rejected
        let receipt2 = try XCTUnwrap(reloaded.renew(subscriptionId: sub.id, today: today))
        var edited = try XCTUnwrap(reloaded.subscription(byId: sub.id))
        edited.paidUntil = CalendarDate(year: 2026, month: 4, day: 15)
        reloaded.save(edited)
        XCTAssertFalse(reloaded.undoRenewal(receipt2))
        XCTAssertEqual(reloaded.subscription(byId: sub.id)?.paidUntil, CalendarDate(year: 2026, month: 4, day: 15))
        XCTAssertEqual(reloaded.subscription(byId: sub.id)?.billingAnchorDay, 15)
        XCTAssertEqual(reloaded.payments(for: sub.id).count, 1)
    }
}
