package ru.subtrack.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import ru.subtrack.app.ui.SubTrackApp

class MainActivity : ComponentActivity() {

    private val appContainer by lazy {
        (application as SubTrackApplication).container
    }

    private val mainViewModel: MainViewModel by viewModels {
        appContainer.mainViewModelFactory()
    }

    private val deepLinkIntents = Channel<Intent>(Channel.BUFFERED)
    private val deepLinkIntentFlow: Flow<Intent> = deepLinkIntents.receiveAsFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        (application as? SubTrackApplication)?.rescheduleRemindersOnce()

        splashScreen.setKeepOnScreenCondition {
            mainViewModel.uiState.value is MainUiState.Loading
        }

        setContent {
            val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
            when (val state = mainState) {
                MainUiState.Loading -> Unit
                is MainUiState.Ready -> {
                    SubTrackApp(
                        appContainer = appContainer,
                        themeMode = state.themeMode,
                        deepLinkIntents = deepLinkIntentFlow,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkIntents.trySend(intent)
    }
}
