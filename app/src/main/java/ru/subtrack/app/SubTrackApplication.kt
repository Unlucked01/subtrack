package ru.subtrack.app

import android.app.Application
import android.util.Log
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.notifications.ReminderWorkerDependencies
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer
import java.util.concurrent.atomic.AtomicBoolean

class SubTrackApplication : Application(), ReminderWorkerDependencies {

    val container: AppContainer by lazy { AppContainer(this) }

    override val subscriptionRepository: SubscriptionRepository
        get() = container.subscriptionRepository

    override val notificationDisplayer: SubscriptionNotificationDisplayer
        get() = container.notificationDisplayer

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val remindersRescheduled = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        container.notificationDisplayer.createChannels()
    }

    fun rescheduleRemindersOnce() {
        if (!WorkManager.isInitialized()) return
        if (!remindersRescheduled.compareAndSet(false, true)) return
        applicationScope.launch {
            runCatching {
                val settings = container.settingsRepository.getCurrent()
                val subscriptions = container.subscriptionRepository.getAll()
                if (subscriptions.isNotEmpty()) {
                    container.reminderScheduler.rescheduleAll(
                        subscriptions = subscriptions,
                        hour = settings.reminderHour,
                        minute = settings.reminderMinute,
                    )
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to reschedule reminders on startup", throwable)
            }
        }
    }

    private companion object {
        const val TAG = "SubTrackApplication"
    }
}
