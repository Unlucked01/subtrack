package ru.subtrack.app.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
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
                .addTag(tag)
                .build()

            workManager.enqueueUniqueWork(
                uniqueWorkName(subscription.id, slot.offsetDays),
                ExistingWorkPolicy.REPLACE,
                request,
            )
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
            schedule(subscription, hour, minute)
        }
    }

    companion object {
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
