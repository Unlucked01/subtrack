package ru.subtrack.app.ui.settings

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.common.ObserveAsEvents
import ru.subtrack.app.ui.components.FormaDivider
import ru.subtrack.app.ui.components.FormaSecondaryButton
import ru.subtrack.app.ui.components.FormaSegmentedControl
import ru.subtrack.app.ui.components.FormaSnackbarHost
import ru.subtrack.app.ui.components.FormaStatusDot
import ru.subtrack.app.ui.components.FormaTextField
import ru.subtrack.app.ui.preview.PreviewData
import ru.subtrack.app.ui.theme.FormaTheme
import ru.subtrack.app.ui.theme.SubTrackTheme
import ru.subtrack.app.ui.theme.TabularTextStyle

@Composable
fun SettingsRoute(
    appContainer: AppContainer,
    onNavigateBack: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = appContainer.settingsViewModelFactory(),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onEvent(SettingsEvent.OnNotificationPermissionResult(granted))
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(SettingsEvent.RefreshNotificationStatus)
        onPauseOrDispose {}
    }

    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            SettingsEffect.NavigateBack -> onNavigateBack()
            SettingsEffect.RequestNotificationPermission -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.onEvent(SettingsEvent.RefreshNotificationStatus)
                }
            }
            SettingsEffect.OpenNotificationSettings -> {
                val opened = appContainer.externalAppLauncher.openNotificationSettings()
                if (!opened) {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = "Не удалось открыть настройки уведомлений",
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            }
            is SettingsEffect.ShowMessage -> {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = effect.text,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    SettingsScreen(
        state = state,
        onEvent = viewModel::onEvent,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = FormaTheme.colors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.bg,
        snackbarHost = { FormaSnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SettingsTopBar(onBackClick = { onEvent(SettingsEvent.OnBackClick) })

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp, bottom = 28.dp),
            ) {
                Text(
                    text = "Настройки",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.ink,
                )

                Spacer(modifier = Modifier.height(18.dp))
                FormaDivider()

                // Row 1: Theme
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Тема",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                    )
                    FormaSegmentedControl(
                        options = ThemeMode.entries,
                        selected = state.themeMode,
                        label = ::themeModeLabel,
                        onSelect = { onEvent(SettingsEvent.OnThemeSelected(it)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                FormaDivider()

                // Row 2: Push reminder time
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Время пушей",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Локальное время напоминаний",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 68.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.canvas)
                            .clickable(role = Role.Button) { onEvent(SettingsEvent.OnTimeClick) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.formattedReminderTime,
                            style = MaterialTheme.typography.titleMedium.merge(TabularTextStyle),
                            color = colors.ink,
                        )
                    }
                }

                FormaDivider()

                // Row 3: Notifications status + Test button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Уведомления",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                        )
                        FormaStatusDot(
                            status = if (state.notificationsEnabled) {
                                PaymentStatus.PAID
                            } else {
                                PaymentStatus.OVERDUE
                            },
                            text = if (state.notificationsEnabled) "Включены" else "Отключены",
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    FormaSecondaryButton(
                        text = "Тест",
                        onClick = { onEvent(SettingsEvent.OnTestNotificationClick) },
                        compact = true,
                    )
                }

                FormaDivider()

                // Row 4: Exchange rates to RUB
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Курсы к рублю",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                        )
                        Text(
                            text = state.formattedExchangeRates,
                            style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                            color = colors.muted,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    FormaSecondaryButton(
                        text = "Курсы",
                        onClick = { onEvent(SettingsEvent.OnExchangeRatesClick) },
                        compact = true,
                    )
                }

                FormaDivider()
            }
        }
    }

    if (state.showTimePicker) {
        ReminderTimePickerDialog(
            initialHour = state.reminderHour,
            initialMinute = state.reminderMinute,
            onDismiss = { onEvent(SettingsEvent.OnDismissTimePicker) },
            onConfirm = { hour, minute ->
                onEvent(SettingsEvent.OnReminderTimeSelected(hour, minute))
            },
        )
    }

    if (state.exchangeRatesDialog.visible) {
        ExchangeRatesDialog(
            state = state.exchangeRatesDialog,
            onPlnChange = { onEvent(SettingsEvent.OnPlnRateChange(it)) },
            onUsdChange = { onEvent(SettingsEvent.OnUsdRateChange(it)) },
            onEurChange = { onEvent(SettingsEvent.OnEurRateChange(it)) },
            onDismiss = { onEvent(SettingsEvent.OnDismissExchangeRatesDialog) },
            onSave = { onEvent(SettingsEvent.OnSaveExchangeRates) },
        )
    }
}

@Composable
private fun SettingsTopBar(
    onBackClick: () -> Unit,
) {
    val colors = FormaTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onBackClick)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Назад к списку подписок",
                tint = colors.ink,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Подписки",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.ink,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val colors = FormaTheme.colors
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bg,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "Время напоминаний",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = colors.canvas,
                        clockDialSelectedContentColor = colors.inverse,
                        clockDialUnselectedContentColor = colors.ink,
                        selectorColor = colors.ink,
                        containerColor = colors.bg,
                        timeSelectorSelectedContainerColor = colors.ink,
                        timeSelectorUnselectedContainerColor = colors.canvas,
                        timeSelectorSelectedContentColor = colors.inverse,
                        timeSelectorUnselectedContentColor = colors.ink,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
            ) {
                Text(
                    text = "Готово",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Отмена",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.muted,
                )
            }
        },
    )
}

@Composable
private fun ExchangeRatesDialog(
    state: ExchangeRatesDialogState,
    onPlnChange: (String) -> Unit,
    onUsdChange: (String) -> Unit,
    onEurChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = FormaTheme.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bg,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "Курсы к рублю",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Сколько рублей выходит за 1 единицу валюты с учётом комиссии",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                FormaTextField(
                    label = "1 zł (PLN) → ₽",
                    value = state.plnInput,
                    onValueChange = onPlnChange,
                    placeholder = "22",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FormaTextField(
                    label = "1 $ (USD) → ₽",
                    value = state.usdInput,
                    onValueChange = onUsdChange,
                    placeholder = "110",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FormaTextField(
                    label = "1 € (EUR) → ₽",
                    value = state.eurInput,
                    onValueChange = onEurChange,
                    placeholder = "100",
                    errorText = state.error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text(
                    text = "Сохранить",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Отмена",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.muted,
                )
            }
        },
    )
}

private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Система"
    ThemeMode.LIGHT -> "Светлая"
    ThemeMode.DARK -> "Тёмная"
}

@Preview(name = "Settings Light", showBackground = true)
@Composable
private fun SettingsScreenLightPreview() {
    SubTrackTheme(themeMode = ThemeMode.LIGHT) {
        SettingsScreen(
            state = PreviewData.settingsState,
            onEvent = {},
        )
    }
}

@Preview(name = "Settings Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenDarkPreview() {
    SubTrackTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
            state = PreviewData.settingsState.copy(notificationsEnabled = false),
            onEvent = {},
        )
    }
}
