package ru.subtrack.app.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlannerTest {

    @Test
    fun plan_returnsAllThreeOffsetsInOrderWhenAllEnabledAndInFuture() {
        val zone = ZoneId.of("Europe/Moscow")
        val paidUntil = LocalDate.of(2026, 5, 20)
        val now = ZonedDateTime.of(2026, 5, 10, 9, 0, 0, 0, zone).toInstant()
        val sub = sampleSubscription(paidUntil = paidUntil)

        val planned = ReminderPlanner.plan(
            subscription = sub,
            hour = 10,
            minute = 0,
            zoneId = zone,
            now = now,
        )

        assertEquals(
            listOf(
                PlannedReminder(
                    offsetDays = 3,
                    triggerAt = ZonedDateTime.of(2026, 5, 17, 10, 0, 0, 0, zone).toInstant(),
                    expectedPaidUntil = paidUntil,
                ),
                PlannedReminder(
                    offsetDays = 1,
                    triggerAt = ZonedDateTime.of(2026, 5, 19, 10, 0, 0, 0, zone).toInstant(),
                    expectedPaidUntil = paidUntil,
                ),
                PlannedReminder(
                    offsetDays = 0,
                    triggerAt = ZonedDateTime.of(2026, 5, 20, 10, 0, 0, 0, zone).toInstant(),
                    expectedPaidUntil = paidUntil,
                ),
            ),
            planned,
        )
    }

    @Test
    fun plan_respectsSelectiveReminderFlags() {
        val zone = ZoneId.of("UTC")
        val paidUntil = LocalDate.of(2026, 5, 20)
        val now = Instant.parse("2026-05-10T08:00:00Z")

        val onlyOneDay = sampleSubscription(
            paidUntil = paidUntil,
            remind3Days = false,
            remind1Day = true,
            remindOnDueDate = false,
        )
        assertEquals(
            listOf(1),
            ReminderPlanner.plan(onlyOneDay, 10, 30, zone, now).map { it.offsetDays },
        )

        val noneEnabled = sampleSubscription(
            paidUntil = paidUntil,
            remind3Days = false,
            remind1Day = false,
            remindOnDueDate = false,
        )
        assertTrue(ReminderPlanner.plan(noneEnabled, 10, 30, zone, now).isEmpty())
    }

    @Test
    fun plan_skipsPastAndExactNowSlots() {
        val zone = ZoneId.of("UTC")
        val paidUntil = LocalDate.of(2026, 5, 20)
        // Exactly at the 1-day-before reminder time: 3-day slot is in past, 1-day slot == now
        val now = ZonedDateTime.of(2026, 5, 19, 10, 0, 0, 0, zone).toInstant()
        val sub = sampleSubscription(paidUntil = paidUntil)

        val planned = ReminderPlanner.plan(sub, 10, 0, zone, now)

        assertEquals(listOf(0), planned.map { it.offsetDays })
        assertEquals(
            ZonedDateTime.of(2026, 5, 20, 10, 0, 0, 0, zone).toInstant(),
            planned.single().triggerAt,
        )
    }

    @Test
    fun plan_onDueDateAfterReminderTimeDoesNotScheduleInstantPush() {
        val zone = ZoneId.of("Europe/Moscow")
        val paidUntil = LocalDate.of(2026, 5, 20)
        val nowAfter = ZonedDateTime.of(2026, 5, 20, 10, 1, 0, 0, zone).toInstant()
        val nowBefore = ZonedDateTime.of(2026, 5, 20, 9, 59, 0, 0, zone).toInstant()
        val sub = sampleSubscription(paidUntil = paidUntil)

        assertTrue(ReminderPlanner.plan(sub, 10, 0, zone, nowAfter).isEmpty())

        val beforePlanned = ReminderPlanner.plan(sub, 10, 0, zone, nowBefore)
        assertEquals(listOf(0), beforePlanned.map { it.offsetDays })
    }

    @Test
    fun plan_handlesDaylightSavingSpringForwardAndFallBack() {
        val berlin = ZoneId.of("Europe/Berlin")

        // Spring forward in Europe/Berlin: 2026-03-29 at 02:00 -> 03:00 (CET +01:00 -> CEST +02:00)
        val springSub = sampleSubscription(paidUntil = LocalDate.of(2026, 3, 30))
        val beforeSpring = ZonedDateTime.of(2026, 3, 25, 9, 0, 0, 0, berlin).toInstant()
        val springPlanned = ReminderPlanner.plan(springSub, 10, 0, berlin, beforeSpring)

        assertEquals(3, springPlanned.size)
        // 2026-03-27 10:00 CET (+01:00) == 09:00Z
        assertEquals(Instant.parse("2026-03-27T09:00:00Z"), springPlanned[0].triggerAt)
        // 2026-03-29 10:00 CEST (+02:00) == 08:00Z
        assertEquals(Instant.parse("2026-03-29T08:00:00Z"), springPlanned[1].triggerAt)
        // 2026-03-30 10:00 CEST (+02:00) == 08:00Z
        assertEquals(Instant.parse("2026-03-30T08:00:00Z"), springPlanned[2].triggerAt)

        // Fall back in Europe/Berlin: 2026-10-25 at 03:00 -> 02:00 (CEST +02:00 -> CET +01:00)
        val fallSub = sampleSubscription(paidUntil = LocalDate.of(2026, 10, 26))
        val beforeFall = ZonedDateTime.of(2026, 10, 20, 9, 0, 0, 0, berlin).toInstant()
        val fallPlanned = ReminderPlanner.plan(fallSub, 10, 0, berlin, beforeFall)

        assertEquals(3, fallPlanned.size)
        // 2026-10-23 10:00 CEST (+02:00) == 08:00Z
        assertEquals(Instant.parse("2026-10-23T08:00:00Z"), fallPlanned[0].triggerAt)
        // 2026-10-25 10:00 CET (+01:00) == 09:00Z
        assertEquals(Instant.parse("2026-10-25T09:00:00Z"), fallPlanned[1].triggerAt)
        // 2026-10-26 10:00 CET (+01:00) == 09:00Z
        assertEquals(Instant.parse("2026-10-26T09:00:00Z"), fallPlanned[2].triggerAt)
    }

    @Test
    fun shouldRequestNotificationPermission_appliesApi33AndFirstSubscriptionRules() {
        // API 32: never request runtime POST_NOTIFICATIONS
        assertFalse(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = true,
                hasAnyReminderEnabled = true,
                alreadyRequested = false,
                alreadyGranted = false,
                sdkInt = 32,
            ),
        )

        // API 33+: request only when first subscription + reminders enabled + not requested + not granted
        assertTrue(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = true,
                hasAnyReminderEnabled = true,
                alreadyRequested = false,
                alreadyGranted = false,
                sdkInt = 33,
            ),
        )
        assertFalse(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = false,
                hasAnyReminderEnabled = true,
                alreadyRequested = false,
                alreadyGranted = false,
                sdkInt = 33,
            ),
        )
        assertFalse(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = true,
                hasAnyReminderEnabled = false,
                alreadyRequested = false,
                alreadyGranted = false,
                sdkInt = 35,
            ),
        )
        assertFalse(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = true,
                hasAnyReminderEnabled = true,
                alreadyRequested = true,
                alreadyGranted = false,
                sdkInt = 35,
            ),
        )
        assertFalse(
            ReminderPlanner.shouldRequestNotificationPermission(
                isFirstSubscription = true,
                hasAnyReminderEnabled = true,
                alreadyRequested = false,
                alreadyGranted = true,
                sdkInt = 35,
            ),
        )
    }

    private fun sampleSubscription(
        paidUntil: LocalDate,
        remind3Days: Boolean = true,
        remind1Day: Boolean = true,
        remindOnDueDate: Boolean = true,
    ) = Subscription(
        id = "sub-1",
        preset = ServicePreset.CLAUDE,
        name = "Claude",
        planName = "Pro",
        amountMinor = 220_000L,
        currency = CurrencyCode.RUB,
        billingPeriod = BillingPeriod.MONTHLY,
        cycleStartDate = paidUntil.minusMonths(1),
        paidUntil = paidUntil,
        billingAnchorDay = paidUntil.dayOfMonth,
        recipientNote = "",
        remind3Days = remind3Days,
        remind1Day = remind1Day,
        remindOnDueDate = remindOnDueDate,
        createdAtEpochMillis = 1_700_000_000_000L,
    )
}
