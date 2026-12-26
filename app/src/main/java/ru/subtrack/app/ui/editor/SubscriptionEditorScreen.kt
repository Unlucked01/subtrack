package ru.subtrack.app.ui.editor

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.common.ObserveAsEvents
import ru.subtrack.app.ui.components.FormaDivider
import ru.subtrack.app.ui.components.FormaPrimaryButton
import ru.subtrack.app.ui.components.FormaSegmentedControl
import ru.subtrack.app.ui.components.FormaTextField
import ru.subtrack.app.ui.components.FormaToggleChip
import ru.subtrack.app.ui.preview.PreviewData
import ru.subtrack.app.ui.theme.FormaTheme
import ru.subtrack.app.ui.theme.SubTrackTheme
import ru.subtrack.app.ui.theme.TabularTextStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun SubscriptionEditorRoute(
    subscriptionId: String?,
    appContainer: AppContainer,
    onNavigateBack: () -> Unit,
    onSaved: (subscription: Subscription, shouldRequestNotificationPermission: Boolean) -> Unit,
    onDeleted: () -> Unit,
) {
    val viewModel: SubscriptionEditorViewModel = viewModel(
        key = "subscription-editor-${subscriptionId ?: "new"}",
        factory = appContainer.subscriptionEditorViewModelFactory(subscriptionId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            SubscriptionEditorEffect.NavigateBack -> onNavigateBack()
            is SubscriptionEditorEffect.Saved -> {
                onSaved(effect.subscription, effect.shouldRequestNotificationPermission)
            }
            SubscriptionEditorEffect.Deleted -> onDeleted()
        }
    }

    SubscriptionEditorScreen(
        state = state,
        onEvent = viewModel::onEvent,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionEditorScreen(
    state: SubscriptionEditorUiState,
    onEvent: (SubscriptionEditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FormaTheme.colors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.bg,
        bottomBar = {
            Surface(
                color = colors.bg,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    FormaDivider()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        FormaPrimaryButton(
                            text = "Сохранить",
                            onClick = { onEvent(SubscriptionEditorEvent.OnSaveClick) },
                            enabled = !state.isLoading && !state.isSaving,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            EditorTopBar(
                isEditing = state.isEditing,
                onCancelClick = { onEvent(SubscriptionEditorEvent.OnCancelClick) },
                onDeleteClick = { onEvent(SubscriptionEditorEvent.OnDeleteClick) },
            )

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(
                        text = if (state.isEditing) "Редактирование" else "Новая подписка",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FieldLabel("Сервис")
                        FormaSegmentedControl(
                            options = ServicePreset.entries,
                            selected = state.preset,
                            label = ::presetLabel,
                            onSelect = { onEvent(SubscriptionEditorEvent.OnPresetSelected(it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (state.preset.tiers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FieldLabel("Тариф · Польша")
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.preset.tiers.forEach { tier ->
                                    val priceLabel = Formatting.formatMoney(
                                        amountMinor = tier.amountMinor,
                                        currency = tier.currency,
                                    )
                                    FormaToggleChip(
                                        label = "${tier.planName} · $priceLabel",
                                        selected = state.selectedTierId == tier.id,
                                        onClick = {
                                            onEvent(SubscriptionEditorEvent.OnPlanTierSelected(tier.id))
                                        },
                                    )
                                }
                                FormaToggleChip(
                                    label = "Свой",
                                    selected = state.selectedTierId == null,
                                    onClick = {
                                        onEvent(SubscriptionEditorEvent.OnPlanTierSelected(null))
                                    },
                                )
                            }
                            if (!state.showCustomAmountFields) {
                                val selectedTier = state.preset.tierById(state.selectedTierId)
                                val rubText = state.rubEstimateText
                                if (selectedTier != null) {
                                    val priceSummary = Formatting.formatMoney(
                                        amountMinor = selectedTier.amountMinor,
                                        currency = selectedTier.currency,
                                    )
                                    val line = if (rubText != null) {
                                        "$priceSummary ($rubText) · раз в месяц"
                                    } else {
                                        "$priceSummary · раз в месяц"
                                    }
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                                        color = colors.muted,
                                    )
                                }
                            }
                        }
                    }

                    if (state.showNameAndPlanFields || state.nameError != null) {
                        FormaTextField(
                            label = "Название",
                            value = state.name,
                            onValueChange = { onEvent(SubscriptionEditorEvent.OnNameChange(it)) },
                            placeholder = "Например, Spotify",
                            errorText = state.nameError,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                            ),
                        )

                        FormaTextField(
                            label = "Тариф (необязательно)",
                            value = state.planName,
                            onValueChange = { onEvent(SubscriptionEditorEvent.OnPlanNameChange(it)) },
                            placeholder = "Например, Pro или Plus",
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                            ),
                        )
                    }

                    if (state.showCustomAmountFields || state.amountError != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FormaTextField(
                                label = "Сумма в месяц",
                                value = state.amountInput,
                                onValueChange = { onEvent(SubscriptionEditorEvent.OnAmountChange(it)) },
                                placeholder = "2200",
                                errorText = state.amountError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            FormaSegmentedControl(
                                options = CurrencyCode.entries,
                                selected = state.currency,
                                label = { it.symbol },
                                onSelect = { onEvent(SubscriptionEditorEvent.OnCurrencySelected(it)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val rubEstimate = state.rubEstimateText
                            if (rubEstimate != null) {
                                Text(
                                    text = "$rubEstimate в месяц",
                                    style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                                    color = colors.muted,
                                )
                            }
                        }
                    }

                    PaidUntilField(
                        paidUntil = state.paidUntil,
                        onClick = { onEvent(SubscriptionEditorEvent.OnOpenDatePicker) },
                    )

                    FormaTextField(
                        label = "Кому переводить (необязательно)",
                        value = state.recipientNote,
                        onValueChange = { onEvent(SubscriptionEditorEvent.OnRecipientNoteChange(it)) },
                        placeholder = "Например, Егор · СБП",
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FieldLabel("Напоминания")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FormaToggleChip(
                                label = "За 3 дня",
                                selected = state.remind3Days,
                                onClick = { onEvent(SubscriptionEditorEvent.OnToggleRemind3Days) },
                                modifier = Modifier.weight(1f),
                            )
                            FormaToggleChip(
                                label = "За 1 день",
                                selected = state.remind1Day,
                                onClick = { onEvent(SubscriptionEditorEvent.OnToggleRemind1Day) },
                                modifier = Modifier.weight(1f),
                            )
                            FormaToggleChip(
                                label = "В день",
                                selected = state.remindOnDueDate,
                                onClick = { onEvent(SubscriptionEditorEvent.OnToggleRemindOnDueDate) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showDatePicker) {
        PaidUntilDatePickerDialog(
            initialDate = state.paidUntil,
            onDismiss = { onEvent(SubscriptionEditorEvent.OnDismissDatePicker) },
            onConfirm = { date -> onEvent(SubscriptionEditorEvent.OnPaidUntilSelected(date)) },
        )
    }

    if (state.showDeleteConfirm) {
        DeleteSubscriptionDialog(
            subscriptionName = state.name.ifBlank { "эту подписку" },
            onDismiss = { onEvent(SubscriptionEditorEvent.OnDismissDeleteConfirm) },
            onConfirm = { onEvent(SubscriptionEditorEvent.OnConfirmDelete) },
        )
    }
}

@Composable
private fun EditorTopBar(
    isEditing: Boolean,
    onCancelClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val colors = FormaTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onCancelClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Отмена",
                style = MaterialTheme.typography.labelLarge,
                color = colors.muted,
            )
        }

        if (isEditing) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onDeleteClick)
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Удалить",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.danger,
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
        color = FormaTheme.colors.muted,
    )
}

@Composable
private fun PaidUntilField(
    paidUntil: LocalDate,
    onClick: () -> Unit,
) {
    val colors = FormaTheme.colors
    val shape = RoundedCornerShape(10.dp)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel("Оплачено до")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .background(colors.bg)
                .border(width = 1.dp, color = colors.line2, shape = shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = Formatting.formatFullDate(paidUntil),
                style = MaterialTheme.typography.bodyLarge.merge(TabularTextStyle),
                color = colors.ink,
            )
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = "Выбрать дату оплаты",
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaidUntilDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val colors = FormaTheme.colors
    val initialUtcMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    val selectedDate = if (selectedMillis != null) {
                        Instant.ofEpochMilli(selectedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    } else {
                        initialDate
                    }
                    onConfirm(selectedDate)
                },
            ) {
                Text(text = "Готово", color = colors.ink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Отмена", color = colors.muted)
            }
        },
        colors = DatePickerDefaults.colors(containerColor = colors.bg),
        tonalElevation = 0.dp,
    ) {
        DatePicker(
            state = datePickerState,
            colors = DatePickerDefaults.colors(
                containerColor = colors.bg,
                titleContentColor = colors.muted,
                headlineContentColor = colors.ink,
                weekdayContentColor = colors.muted,
                subheadContentColor = colors.muted,
                dayContentColor = colors.ink,
                selectedDayContainerColor = colors.ink,
                selectedDayContentColor = colors.inverse,
                todayDateBorderColor = colors.accent,
                todayContentColor = colors.ink,
            ),
        )
    }
}

@Composable
private fun DeleteSubscriptionDialog(
    subscriptionName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = FormaTheme.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bg,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "Удалить подписку?",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        },
        text = {
            Text(
                text = "Подписка «$subscriptionName» и история её оплат будут удалены без возможности восстановления.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Удалить",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.danger,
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

private fun presetLabel(preset: ServicePreset): String = when (preset) {
    ServicePreset.CLAUDE -> "Claude"
    ServicePreset.CHATGPT -> "ChatGPT"
    ServicePreset.GEMINI -> "Gemini"
    ServicePreset.CUSTOM -> "Своя"
}

@Preview(name = "Editor Create Light", showBackground = true)
@Composable
private fun SubscriptionEditorLightPreview() {
    SubTrackTheme(themeMode = ThemeMode.LIGHT) {
        SubscriptionEditorScreen(
            state = PreviewData.editorCreateState,
            onEvent = {},
        )
    }
}

@Preview(
    name = "Editor Edit Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SubscriptionEditorDarkPreview() {
    SubTrackTheme(themeMode = ThemeMode.DARK) {
        SubscriptionEditorScreen(
            state = PreviewData.editorEditState,
            onEvent = {},
        )
    }
}
