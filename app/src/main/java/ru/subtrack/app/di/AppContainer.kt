package ru.subtrack.app.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import ru.subtrack.app.MainViewModel
import ru.subtrack.app.data.local.SubTrackDatabase
import ru.subtrack.app.data.repository.DataStoreSettingsRepository
import ru.subtrack.app.data.repository.RoomSubscriptionRepository
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.data.repository.subTrackSettingsDataStore
import ru.subtrack.app.intents.AndroidExternalAppLauncher
import ru.subtrack.app.intents.ExternalAppLauncher
import ru.subtrack.app.notifications.AndroidSubscriptionNotificationDisplayer
import ru.subtrack.app.notifications.ReminderScheduler
import ru.subtrack.app.notifications.ReminderWorkerDependencies
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer
import ru.subtrack.app.notifications.WorkManagerReminderScheduler
import ru.subtrack.app.ui.dashboard.DashboardViewModel
import ru.subtrack.app.ui.details.SubscriptionDetailsViewModel
import ru.subtrack.app.ui.editor.SubscriptionEditorViewModel
import ru.subtrack.app.ui.settings.SettingsViewModel

class AppContainer(
    context: Context,
) : ReminderWorkerDependencies {

    private val appContext: Context = context.applicationContext

    val database: SubTrackDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            SubTrackDatabase::class.java,
            SubTrackDatabase.DATABASE_NAME,
        ).build()
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext.subTrackSettingsDataStore)
    }

    override val notificationDisplayer: SubscriptionNotificationDisplayer by lazy {
        AndroidSubscriptionNotificationDisplayer(appContext)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        WorkManagerReminderScheduler(
            context = appContext,
            notifications = notificationDisplayer,
        )
    }

    override val subscriptionRepository: SubscriptionRepository by lazy {
        RoomSubscriptionRepository(
            dao = database.subscriptionDao(),
            settingsRepository = settingsRepository,
            reminderScheduler = reminderScheduler,
        )
    }

    val externalAppLauncher: ExternalAppLauncher by lazy {
        AndroidExternalAppLauncher(appContext)
    }

    fun mainViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            MainViewModel(settingsRepository = settingsRepository)
        }
    }

    fun dashboardViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                subscriptionRepository = subscriptionRepository,
                settingsRepository = settingsRepository,
            )
        }
    }

    fun subscriptionDetailsViewModelFactory(
        subscriptionId: String,
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SubscriptionDetailsViewModel(
                subscriptionId = subscriptionId,
                subscriptionRepository = subscriptionRepository,
                settingsRepository = settingsRepository,
            )
        }
    }

    fun subscriptionEditorViewModelFactory(
        subscriptionId: String?,
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SubscriptionEditorViewModel(
                subscriptionId = subscriptionId,
                subscriptionRepository = subscriptionRepository,
                settingsRepository = settingsRepository,
                notificationDisplayer = notificationDisplayer,
            )
        }
    }

    fun settingsViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SettingsViewModel(
                settingsRepository = settingsRepository,
                subscriptionRepository = subscriptionRepository,
                reminderScheduler = reminderScheduler,
                notificationDisplayer = notificationDisplayer,
            )
        }
    }
}
