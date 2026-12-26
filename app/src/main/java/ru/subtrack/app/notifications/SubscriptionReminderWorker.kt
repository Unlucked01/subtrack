package ru.subtrack.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ru.subtrack.app.data.repository.SubscriptionRepository

interface ReminderWorkerDependencies {
    val subscriptionRepository: SubscriptionRepository
    val notificationDisplayer: SubscriptionNotificationDisplayer
}

class SubscriptionReminderWorker(
    appContext: Context,
    params: WorkerParameters,
    private val dependenciesOverride: ReminderWorkerDependencies?,
) : CoroutineWorker(appContext, params) {

    constructor(appContext: Context, params: WorkerParameters) : this(
        appContext = appContext,
        params = params,
        dependenciesOverride = null,
    )

    override suspend fun doWork(): Result {
        val subscriptionId = inputData.getString(KEY_SUBSCRIPTION_ID) ?: return Result.success()
        val expectedPaidUntil = inputData.getString(KEY_EXPECTED_PAID_UNTIL) ?: return Result.success()
        val offsetDays = inputData.getInt(KEY_OFFSET_DAYS, -1)
        if (offsetDays !in VALID_OFFSETS) return Result.success()

        val dependencies = dependenciesOverride
            ?: (applicationContext as? ReminderWorkerDependencies)
            ?: return Result.failure()

        val subscription = dependencies.subscriptionRepository.getById(subscriptionId)
            ?: return Result.success()

        if (subscription.paidUntil.toString() != expectedPaidUntil) {
            return Result.success()
        }

        val reminderEnabled = when (offsetDays) {
            ReminderPlanner.OFFSET_3_DAYS -> subscription.remind3Days
            ReminderPlanner.OFFSET_1_DAY -> subscription.remind1Day
            ReminderPlanner.OFFSET_DUE_DATE -> subscription.remindOnDueDate
            else -> false
        }
        if (!reminderEnabled) {
            return Result.success()
        }

        dependencies.notificationDisplayer.showReminder(subscription, offsetDays)
        return Result.success()
    }

    companion object {
        const val KEY_SUBSCRIPTION_ID = "subscriptionId"
        const val KEY_EXPECTED_PAID_UNTIL = "expectedPaidUntil"
        const val KEY_OFFSET_DAYS = "offsetDays"

        private val VALID_OFFSETS = setOf(
            ReminderPlanner.OFFSET_3_DAYS,
            ReminderPlanner.OFFSET_1_DAY,
            ReminderPlanner.OFFSET_DUE_DATE,
        )
    }
}
