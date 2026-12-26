package ru.subtrack.app.notifications

import ru.subtrack.app.model.Subscription

interface ReminderScheduler {
    fun schedule(subscription: Subscription, hour: Int, minute: Int)
    fun cancel(subscriptionId: String)
    suspend fun rescheduleAll(subscriptions: List<Subscription>, hour: Int, minute: Int)
}
