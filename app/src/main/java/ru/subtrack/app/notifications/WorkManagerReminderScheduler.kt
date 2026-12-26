package ru.subtrack.app.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.subtrack.app.model.Subscription
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class WorkManagerReminderScheduler(
    context: Context,
    private val notifications: SubscriptionNotificationDisplayer,
    private val zoneId: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Instant = { Instant.now() },
) : ReminderScheduler {

    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext)

    override fun schedule(subscription: Subscription, hour: Int, minute: Int) {
        val tag = tagFor(subscription.id)
        workManager.cancelAllWorkByTag(tag)

        val currentNow = now()
        val planned = ReminderPlanner.plan(
            subscription = subscription,
            hour = hour,
            minute = minute,
            zoneId = zoneId(),
            now = currentNow,
        )

        planned.forEach { slot ->
            enqueueSlot(subscription, slot, currentNow)
        }
    }

    override fun cancel(subscriptionId: String) {
        workManager.cancelAllWorkByTag(tagFor(subscriptionId))
        notifications.cancel(subscriptionId)
    }

    override suspend fun rescheduleAll(
        subscriptions: List<Subscription>,
        hour: Int,
        minute: Int,
    ) {
        subscriptions.forEach { subscription ->
            rescheduleSubscription(subscription, hour, minute)
        }
    }

    private suspend fun rescheduleSubscription(
        subscription: Subscription,
        hour: Int,
        minute: Int,
    ) {
        val currentNow = now()
        val currentNowMillis = currentNow.toEpochMilli()
        val plannedByOffset = ReminderPlanner.plan(
            subscription = subscription,
            hour = hour,
            minute = minute,
            zoneId = zoneId(),
            now = currentNow,
        ).associateBy { it.offsetDays }

        val protectedOffsets = mutableSetOf<Int>()
        val hasProtectedTagged = withContext(Dispatchers.IO) {
            for (offset in ALL_OFFSETS) {
                val infos = workManager.getWorkInfosForUniqueWork(
                    uniqueWorkName(subscription.id, offset),
                ).get()
                if (infos.any { it.isProtectedInFlight(currentNowMillis) }) {
                    protectedOffsets += offset
                }
            }
            if (protectedOffsets.isNotEmpty()) {
                true
            } else {
                workManager.getWorkInfosByTag(tagFor(subscription.id)).get()
                    .any { it.isProtectedInFlight(currentNowMillis) }
            }
        }

        if (!hasProtectedTagged) {
            workManager.cancelAllWorkByTag(tagFor(subscription.id))
            plannedByOffset.values.forEach { slot ->
                enqueueSlot(subscription, slot, currentNow)
            }
            return
        }

        for (offset in ALL_OFFSETS) {
            if (offset in protectedOffsets) continue
            val name = uniqueWorkName(subscription.id, offset)
            val slot = plannedByOffset[offset]
            if (slot != null) {
                enqueueSlot(subscription, slot, currentNow)
            } else {
                workManager.cancelUniqueWork(name)
            }
        }
    }

    private fun enqueueSlot(
        subscription: Subscription,
        slot: PlannedReminder,
        currentNow: Instant,
    ) {
        val delayMillis = maxOf(0L, Duration.between(currentNow, slot.triggerAt).toMillis())
        val request = OneTimeWorkRequestBuilder<SubscriptionReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(
                buildInputData(
                    subscriptionId = subscription.id,
                    expectedPaidUntil = slot.expectedPaidUntil,
                    offsetDays = slot.offsetDays,
                ),
            )
            .addTag(tagFor(subscription.id))
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(subscription.id, slot.offsetDays),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private fun WorkInfo.isProtectedInFlight(nowMillis: Long): Boolean =
        state == WorkInfo.State.RUNNING ||
            (state == WorkInfo.State.ENQUEUED && nextScheduleTimeMillis <= nowMillis)

    companion object {
        private val ALL_OFFSETS = listOf(
            ReminderPlanner.OFFSET_3_DAYS,
            ReminderPlanner.OFFSET_1_DAY,
            ReminderPlanner.OFFSET_DUE_DATE,
        )

        fun tagFor(subscriptionId: String): String = "sub-reminder-$subscriptionId"

        fun uniqueWorkName(subscriptionId: String, offsetDays: Int): String =
            "sub-reminder-$subscriptionId-$offsetDays"

        fun buildInputData(
            subscriptionId: String,
            expectedPaidUntil: LocalDate,
            offsetDays: Int,
        ): Data = workDataOf(
            SubscriptionReminderWorker.KEY_SUBSCRIPTION_ID to subscriptionId,
            SubscriptionReminderWorker.KEY_EXPECTED_PAID_UNTIL to expectedPaidUntil.toString(),
            SubscriptionReminderWorker.KEY_OFFSET_DAYS to offsetDays,
        )
    }
}
