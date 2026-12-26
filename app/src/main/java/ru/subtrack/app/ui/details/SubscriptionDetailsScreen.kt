package ru.subtrack.app.ui.details

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.common.ObserveAsEvents
import ru.subtrack.app.ui.components.FormaDivider
import ru.subtrack.app.ui.components.FormaPrimaryButton
import ru.subtrack.app.ui.components.FormaSecondaryButton
import ru.subtrack.app.ui.components.FormaSnackbarHost
import ru.subtrack.app.ui.components.FormaStatusDot
import ru.subtrack.app.ui.dashboard.formatCompactDate
import ru.subtrack.app.ui.preview.PreviewData
import ru.subtrack.app.ui.theme.FormaTheme
import ru.subtrack.app.ui.theme.SubTrackTheme
import ru.subtrack.app.ui.theme.TabularTextStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SubscriptionDetailsRoute(
    subscriptionId: String,
    appContainer: AppContainer,
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (String) -> Unit,
) {
    val viewModel: SubscriptionDetailsViewModel = viewModel(
        key = "subscription-details-$subscriptionId",
        factory = appContainer.subscriptionDetailsViewModelFactory(subscriptionId),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            SubscriptionDetailsEffect.NavigateBack -> onNavigateBack()
            is SubscriptionDetailsEffect.NavigateToEdit -> {
                snackbarHostState.currentSnackbarData?.dismiss()
                onNavigateToEdit(effect.subscriptionId)
            }
            is SubscriptionDetailsEffect.OpenCalendar -> {
                val opened = appContainer.externalAppLauncher.addToCalendar(
                    subscription = effect.subscription,
                    reminderHour = effect.hour,
                    reminderMinute = effect.minute,
                )
                if (!opened) {
                    viewModel.onEvent(SubscriptionDetailsEvent.OnCalendarLaunchFailed)
                }
            }
            is SubscriptionDetailsEffect.ShowRenewalUndo -> {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = effect.message,
                        actionLabel = "Отменить",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(SubscriptionDetailsEvent.UndoRenewal(effect.receipt))
                    }
                }
            }
            is SubscriptionDetailsEffect.ShowMessage -> {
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

    SubscriptionDetailsScreen(
        state = state,
        onEvent = viewModel::onEvent,
        snackbarHostState = snackbarHostState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailsScreen(
    state: SubscriptionDetailsUiState,
    onEvent: (SubscriptionDetailsEvent) -> Unit,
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
            DetailsTopBar(
                showEditAction = state is SubscriptionDetailsUiState.Content,
                onBackClick = { onEvent(SubscriptionDetailsEvent.OnBackClick) },
                onEditClick = { onEvent(SubscriptionDetailsEvent.OnEditClick) },
            )

            when (state) {
                SubscriptionDetailsUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize())
                }

                SubscriptionDetailsUiState.NotFound -> {
                    DetailsNotFoundState(
                        onBackClick = { onEvent(SubscriptionDetailsEvent.OnBackClick) },
                    )
                }

                is SubscriptionDetailsUiState.Content -> {
                    DetailsContent(
                        state = state,
                        onEvent = onEvent,
                    )
                    if (state.isHistorySheetOpen) {
                        PaymentHistorySheet(
                            payments = state.payments,
                            onDismiss = { onEvent(SubscriptionDetailsEvent.OnDismissHistory) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsTopBar(
    showEditAction: Boolean,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val colors = FormaTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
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

        if (showEditAction) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onEditClick)
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Изменить",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun DetailsContent(
    state: SubscriptionDetailsUiState.Content,
    onEvent: (SubscriptionDetailsEvent) -> Unit,
) {
    val colors = FormaTheme.colors
    val progressColor = when (state.status) {
        PaymentStatus.PAID -> colors.ink
        PaymentStatus.DUE_SOON -> colors.warn
        PaymentStatus.DUE_TODAY, PaymentStatus.OVERDUE -> colors.danger
    }
    val titleText = remember(state.subscription.name, state.subscription.planName, colors.ink, colors.muted) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.ink, fontWeight = FontWeight.SemiBold)) {
                append(state.subscription.name)
            }
            if (state.subscription.planName.isNotBlank()) {
                append(" ")
                withStyle(SpanStyle(color = colors.muted, fontWeight = FontWeight.Normal)) {
                    append(state.subscription.planName)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 28.dp),
    ) {
        Text(
            text = titleText,
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = state.subtitle,
            style = MaterialTheme.typography.bodyMedium.merge(TabularTextStyle),
            color = colors.muted,
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = state.headline,
            style = TabularTextStyle.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                letterSpacing = (-1.0).sp,
            ),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(10.dp))
        FormaStatusDot(
            status = state.status,
            text = state.statusText,
        )
        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(colors.line),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(progressColor),
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        FormaPrimaryButton(
            text = state.renewButtonLabel,
            onClick = { onEvent(SubscriptionDetailsEvent.OnRenewClick) },
            enabled = !state.isRenewing,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        FormaSecondaryButton(
            text = "В Google Календарь",
            onClick = { onEvent(SubscriptionDetailsEvent.OnAddToCalendarClick) },
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = "Добавить событие в календарь",
                    modifier = Modifier.size(18.dp),
                )
            },
        )

        Spacer(modifier = Modifier.height(28.dp))
        FormaDivider()

        if (state.recipientNote.isNotBlank()) {
            DetailsKeyValueRow(
                label = "Кому переводить",
                value = state.recipientNote,
            )
            FormaDivider()
        }

        DetailsKeyValueRow(
            label = "Пуш-напоминания",
            value = state.reminderSummary,
        )
        FormaDivider()

        DetailsHistoryRow(
            paymentsCount = state.paymentsCount,
            onClick = { onEvent(SubscriptionDetailsEvent.OnOpenHistoryClick) },
        )
        FormaDivider()
    }
}

@Composable
private fun DetailsKeyValueRow(
    label: String,
    value: String,
) {
    val colors = FormaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyMedium
                .merge(TabularTextStyle)
                .copy(fontWeight = FontWeight.Medium),
            color = colors.ink,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailsHistoryRow(
    paymentsCount: Int,
    onClick: () -> Unit,
) {
    val colors = FormaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "История оплат",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatRenewalsCount(paymentsCount),
                style = MaterialTheme.typography.bodyMedium
                    .merge(TabularTextStyle)
                    .copy(fontWeight = FontWeight.Medium),
                color = colors.ink,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "Открыть историю оплат",
                tint = colors.muted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentHistorySheet(
    payments: List<PaymentEvent>,
    onDismiss: () -> Unit,
) {
    val colors = FormaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val referenceDate = remember { LocalDate.now() }
    val zoneId = remember { ZoneId.systemDefault() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bg,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        scrimColor = colors.ink.copy(alpha = 0.35f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "История оплат",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            Spacer(modifier = Modifier.height(14.dp))
            FormaDivider()

            if (payments.isEmpty()) {
                Text(
                    text = "Продлений пока не было",
                    modifier = Modifier.padding(vertical = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(
                        items = payments,
                        key = { it.id },
                    ) { payment ->
                        val paidDate = Instant.ofEpochMilli(payment.paidAtEpochMillis)
                            .atZone(zoneId)
                            .toLocalDate()
                        val periodLabel =
                            "${formatCompactDate(payment.periodStart, referenceDate)} — " +
                                formatCompactDate(payment.periodEnd, referenceDate)
                        val paidAtLabel = "Отмечено ${Formatting.formatShortDate(paidDate, referenceDate.year)}"
                        val amountLabel = Formatting.formatMoney(payment.amountMinor, payment.currency)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = periodLabel,
                                    style = MaterialTheme.typography.bodyMedium
                                        .merge(TabularTextStyle)
                                        .copy(fontWeight = FontWeight.Medium),
                                    color = colors.ink,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = paidAtLabel,
                                    style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                                    color = colors.muted,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = amountLabel,
                                style = MaterialTheme.typography.bodyMedium
                                    .merge(TabularTextStyle)
                                    .copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                            )
                        }
                        FormaDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsNotFoundState(
    onBackClick: () -> Unit,
) {
    val colors = FormaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Подписка не найдена",
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Возможно, она уже была удалена",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        FormaSecondaryButton(
            text = "К списку подписок",
            onClick = onBackClick,
        )
    }
}

private fun formatRenewalsCount(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "продлений"
        mod10 == 1 -> "продление"
        mod10 in 2..4 -> "продления"
        else -> "продлений"
    }
    return "$count $word"
}

@Preview(name = "Subscription Details Light", showBackground = true)
@Composable
private fun SubscriptionDetailsScreenLightPreview() {
    SubTrackTheme(themeMode = ThemeMode.LIGHT) {
        SubscriptionDetailsScreen(
            state = PreviewData.detailsContentState,
            onEvent = {},
        )
    }
}

@Preview(
    name = "Subscription Details Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SubscriptionDetailsScreenDarkPreview() {
    SubTrackTheme(themeMode = ThemeMode.DARK) {
        SubscriptionDetailsScreen(
            state = PreviewData.detailsContentState,
            onEvent = {},
        )
    }
}
