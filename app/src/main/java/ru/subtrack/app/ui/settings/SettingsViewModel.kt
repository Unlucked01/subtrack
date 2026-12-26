package ru.subtrack.app.ui.settings

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.notifications.ReminderScheduler
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reminderHour: Int = 10,
    val reminderMinute: Int = 0,
    val notificationsEnabled: Boolean = false,
    val showTimePicker: Boolean = false,
) {
    val formattedReminderTime: String
        get() = Formatting.formatTime(reminderHour, reminderMinute)
}

sealed interface SettingsEvent {
    data object OnBackClick : SettingsEvent
    data class OnThemeSelected(val mode: ThemeMode) : SettingsEvent
    data object OnTimeClick : SettingsEvent
    data object OnDismissTimePicker : SettingsEvent
    data class OnReminderTimeSelected(val hour: Int, val minute: Int) : SettingsEvent
    data object OnTestNotificationClick : SettingsEvent
    data object RefreshNotificationStatus : SettingsEvent
    data class OnNotificationPermissionResult(val granted: Boolean) : SettingsEvent
}

sealed interface SettingsEffect {
    data object RequestNotificationPermission : SettingsEffect
    data object OpenNotificationSettings : SettingsEffect
    data class ShowMessage(val text: String) : SettingsEffect
    data object NavigateBack : SettingsEffect
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val reminderScheduler: ReminderScheduler,
    private val notificationDisplayer: SubscriptionNotificationDisplayer,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : ViewModel() {

    private val notificationsEnabled = MutableStateFlow(notificationDisplayer.hasPermission())
    private val showTimePicker = MutableStateFlow(false)

    private val _effects = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsEffect> = _effects.receiveAsFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        notificationsEnabled,
        showTimePicker,
    ) { settings: AppSettings, enabled: Boolean, timePickerVisible: Boolean ->
        SettingsUiState(
            themeMode = settings.themeMode,
            reminderHour = settings.reminderHour,
            reminderMinute = settings.reminderMinute,
            notificationsEnabled = enabled,
            showTimePicker = timePickerVisible,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            notificationsEnabled = notificationsEnabled.value,
        ),
    )

    fun onEvent(event: SettingsEvent) {
        when (event) {
            SettingsEvent.OnBackClick -> {
                viewModelScope.launch { _effects.send(SettingsEffect.NavigateBack) }
            }
            is SettingsEvent.OnThemeSelected -> {
                viewModelScope.launch { settingsRepository.setThemeMode(event.mode) }
            }
            SettingsEvent.OnTimeClick -> {
                showTimePicker.value = true
            }
            SettingsEvent.OnDismissTimePicker -> {
                showTimePicker.value = false
            }
            is SettingsEvent.OnReminderTimeSelected -> handleReminderTimeSelected(event.hour, event.minute)
            SettingsEvent.OnTestNotificationClick -> handleTestNotificationClick()
            SettingsEvent.RefreshNotificationStatus -> {
                notificationsEnabled.value = notificationDisplayer.hasPermission()
            }
            is SettingsEvent.OnNotificationPermissionResult -> {
                handleNotificationPermissionResult(event.granted)
            }
        }
    }

    private fun handleReminderTimeSelected(hour: Int, minute: Int) {
        showTimePicker.value = false
        viewModelScope.launch {
            settingsRepository.setReminderTime(hour, minute)
            val subscriptions = subscriptionRepository.getAll()
            reminderScheduler.rescheduleAll(subscriptions, hour, minute)
            _effects.send(
                SettingsEffect.ShowMessage(
                    "Время напоминаний: ${Formatting.formatTime(hour, minute)}",
                ),
            )
        }
    }

    private fun handleTestNotificationClick() {
        viewModelScope.launch {
            val hasPermission = notificationDisplayer.hasPermission()
            notificationsEnabled.value = hasPermission
            if (hasPermission) {
                if (notificationDisplayer.showTestNotification()) {
                    _effects.send(SettingsEffect.ShowMessage("Тестовое уведомление отправлено"))
                } else {
                    _effects.send(SettingsEffect.OpenNotificationSettings)
                }
                return@launch
            }

            val settings = settingsRepository.getCurrent()
            if (sdkInt >= Build.VERSION_CODES.TIRAMISU && !settings.notificationPermissionRequested) {
                settingsRepository.markNotificationPermissionRequested()
                _effects.send(SettingsEffect.RequestNotificationPermission)
            } else {
                _effects.send(SettingsEffect.OpenNotificationSettings)
            }
        }
    }

    private fun handleNotificationPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            val hasPermission = notificationDisplayer.hasPermission()
            notificationsEnabled.value = hasPermission
            if (granted && hasPermission) {
                if (notificationDisplayer.showTestNotification()) {
                    _effects.send(SettingsEffect.ShowMessage("Тестовое уведомление отправлено"))
                } else {
                    _effects.send(SettingsEffect.OpenNotificationSettings)
                }
            } else if (granted) {
                _effects.send(SettingsEffect.OpenNotificationSettings)
            } else {
                _effects.send(SettingsEffect.ShowMessage("Уведомления отключены"))
            }
        }
    }
}
