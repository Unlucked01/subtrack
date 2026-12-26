package ru.subtrack.app.notifications

import ru.subtrack.app.model.Subscription
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class PlannedReminder(
    val offsetDays: Int,
    val triggerAt: Instant,
    val expectedPaidUntil: LocalDate,
)

object ReminderPlanner {

    const val OFFSET_3_DAYS = 3
    const val OFFSET_1_DAY = 1
    const val OFFSET_DUE_DATE = 0
    private const val MIN_NOTIFICATION_PERMISSION_SDK = 33

    fun plan(
        subscription: Subscription,
        hour: Int,
        minute: Int,
        zoneId: ZoneId,
        now: Instant,
    ): List<PlannedReminder> {
        val reminderTime = LocalTime.of(hour, minute)
        val candidates = buildList {
            if (subscription.remind3Days) add(OFFSET_3_DAYS)
            if (subscription.remind1Day) add(OFFSET_1_DAY)
            if (subscription.remindOnDueDate) add(OFFSET_DUE_DATE)
        }
        return candidates.mapNotNull { offsetDays ->
            val targetDate = subscription.paidUntil.minusDays(offsetDays.toLong())
            val triggerAt = ZonedDateTime.of(targetDate, reminderTime, zoneId).toInstant()
            if (triggerAt.isAfter(now)) {
                PlannedReminder(
                    offsetDays = offsetDays,
                    triggerAt = triggerAt,
                    expectedPaidUntil = subscription.paidUntil,
                )
            } else {
                null
            }
        }
    }

    fun shouldRequestNotificationPermission(
        isFirstSubscription: Boolean,
        hasAnyReminderEnabled: Boolean,
        alreadyRequested: Boolean,
        alreadyGranted: Boolean,
        sdkInt: Int,
    ): Boolean =
        sdkInt >= MIN_NOTIFICATION_PERMISSION_SDK &&
            isFirstSubscription &&
            hasAnyReminderEnabled &&
            !alreadyRequested &&
            !alreadyGranted
}
