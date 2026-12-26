package ru.subtrack.app.ui.dashboard

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.common.ObserveAsEvents
import ru.subtrack.app.ui.components.FormaDivider
import ru.subtrack.app.ui.components.FormaPrimaryButton
import ru.subtrack.app.ui.components.FormaSnackbarHost
import ru.subtrack.app.ui.components.FormaStatusDot
import ru.subtrack.app.ui.preview.PreviewData
import ru.subtrack.app.ui.theme.FormaTheme
import ru.subtrack.app.ui.theme.SubTrackTheme
import ru.subtrack.app.ui.theme.TabularTextStyle

@Composable
fun DashboardRoute(
    appContainer: AppContainer,
    snackbarHostState: SnackbarHostState,
    onNavigateToDetails: (String) -> Unit,
    onNavigateToCreate: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val viewModel: DashboardViewModel = viewModel(
        factory = appContainer.dashboardViewModelFactory(),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            is DashboardEffect.NavigateToDetails -> onNavigateToDetails(effect.subscriptionId)
            DashboardEffect.NavigateToCreate -> onNavigateToCreate()
            DashboardEffect.NavigateToSettings -> onNavigateToSettings()
        }
    }

    DashboardScreen(
        state = state,
        onEvent = viewModel::onEvent,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit,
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
            DashboardHeader(
                activeCountText = (state as? DashboardUiState.Content)?.activeCountText,
                onSettingsClick = { onEvent(DashboardEvent.OnSettingsClick) },
                onAddClick = { onEvent(DashboardEvent.OnAddClick) },
            )

            when (state) {
                DashboardUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize())
                }

                DashboardUiState.Empty -> {
                    FormaDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    DashboardEmptyState(
                        onAddClick = { onEvent(DashboardEvent.OnAddClick) },
                    )
                }

                is DashboardUiState.Content -> {
                    DashboardSummaryStrip(
                        monthlySummaryText = state.monthlySummaryText,
                        monthlyOriginalSummaryText = state.monthlyOriginalSummaryText,
                        nearestLabel = state.nearestLabel,
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(
                            items = state.items,
                            key = { it.id },
                        ) { item ->
                            DashboardSubscriptionRow(
                                item = item,
                                onClick = { onEvent(DashboardEvent.OnSubscriptionClick(item.id)) },
                            )
                            FormaDivider(modifier = Modifier.padding(horizontal = 20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    activeCountText: String?,
    onSettingsClick: () -> Unit,
    onAddClick: () -> Unit,
) {
    val colors = FormaTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Подписки",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (activeCountText != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = activeCountText,
                    style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Настройки",
                    tint = colors.ink,
                    modifier = Modifier.size(22.dp),
                )
            }
            FormaPrimaryButton(
                text = "+ Новая",
                onClick = onAddClick,
                compact = true,
            )
        }
    }
}

@Composable
private fun DashboardSummaryStrip(
    monthlySummaryText: String,
    monthlyOriginalSummaryText: String?,
    nearestLabel: String,
) {
    val colors = FormaTheme.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        FormaDivider(modifier = Modifier.padding(horizontal = 20.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "В месяц",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = monthlySummaryText,
                    style = MaterialTheme.typography.titleMedium.merge(TabularTextStyle),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!monthlyOriginalSummaryText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = monthlyOriginalSummaryText,
                        style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "Ближайшая",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = nearestLabel,
                    style = MaterialTheme.typography.bodyMedium
                        .merge(TabularTextStyle)
                        .copy(fontWeight = FontWeight.Medium),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FormaDivider(modifier = Modifier.padding(horizontal = 20.dp))
    }
}

@Composable
private fun DashboardSubscriptionRow(
    item: DashboardItem,
    onClick: () -> Unit,
) {
    val colors = FormaTheme.colors
    val titleText = remember(item.name, item.planName, colors.ink, colors.muted) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = colors.ink,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                ),
            ) {
                append(item.name)
            }
            if (item.planName.isNotBlank()) {
                append(" ")
                withStyle(
                    SpanStyle(
                        color = colors.muted,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                    ),
                ) {
                    append(item.planName)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = titleText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.amountText,
                    style = MaterialTheme.typography.titleMedium.merge(TabularTextStyle),
                    color = colors.ink,
                    maxLines = 1,
                )
                if (item.rubEquivalentText != null) {
                    Text(
                        text = item.rubEquivalentText,
                        style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                        color = colors.muted,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FormaStatusDot(
                status = item.status,
                text = item.statusText,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = item.dueDateText,
                style = MaterialTheme.typography.bodySmall.merge(TabularTextStyle),
                color = colors.muted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DashboardEmptyState(
    onAddClick: () -> Unit,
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
            text = "Подписок пока нет",
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Добавьте первую подписку, чтобы видеть срок оплаты и получать напоминания",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        FormaPrimaryButton(
            text = "Добавить подписку",
            onClick = onAddClick,
        )
    }
}

@Preview(name = "Dashboard Light", showBackground = true)
@Composable
private fun DashboardScreenLightPreview() {
    SubTrackTheme(themeMode = ThemeMode.LIGHT) {
        DashboardScreen(
            state = PreviewData.dashboardContentState,
            onEvent = {},
        )
    }
}

@Preview(name = "Dashboard Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DashboardScreenDarkPreview() {
    SubTrackTheme(themeMode = ThemeMode.DARK) {
        DashboardScreen(
            state = PreviewData.dashboardContentState,
            onEvent = {},
        )
    }
}

@Preview(name = "Dashboard Empty Light", showBackground = true)
@Composable
private fun DashboardScreenEmptyPreview() {
    SubTrackTheme(themeMode = ThemeMode.LIGHT) {
        DashboardScreen(
            state = PreviewData.dashboardEmptyState,
            onEvent = {},
        )
    }
}
