package ru.subtrack.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.model.ThemeMode

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val themeMode: ThemeMode) : MainUiState
}

class MainViewModel(
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<MainUiState> = settingsRepository.settings
        .map<_, MainUiState> { settings ->
            MainUiState.Ready(themeMode = settings.themeMode)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MainUiState.Loading,
        )
}
