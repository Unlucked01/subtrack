package ru.subtrack.app

import android.app.Application
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.notifications.ReminderWorkerDependencies
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer

class SubTrackApplication : Application(), ReminderWorkerDependencies {

    val container: AppContainer by lazy { AppContainer(this) }

    override val subscriptionRepository: SubscriptionRepository
        get() = container.subscriptionRepository

    override val notificationDisplayer: SubscriptionNotificationDisplayer
        get() = container.notificationDisplayer

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container.notificationDisplayer.createChannels()
        if (WorkManager.isInitialized()) {
            applicationScope.launch {
                val settings = container.settingsRepository.getCurrent()
                val subscriptions = container.subscriptionRepository.getAll()
                if (subscriptions.isNotEmpty()) {
                    container.reminderScheduler.rescheduleAll(
                        subscriptions = subscriptions,
                        hour = settings.reminderHour,
                        minute = settings.reminderMinute,
                    )
                }
            }
        }
    }
}
