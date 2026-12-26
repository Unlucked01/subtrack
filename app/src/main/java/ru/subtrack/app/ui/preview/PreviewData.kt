package ru.subtrack.app.ui.preview

import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.PaymentStatus
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.ui.dashboard.DashboardItem
import ru.subtrack.app.ui.dashboard.DashboardUiState
import ru.subtrack.app.ui.details.SubscriptionDetailsUiState
import ru.subtrack.app.ui.editor.SubscriptionEditorUiState
import ru.subtrack.app.ui.settings.SettingsUiState
import java.time.LocalDate

object PreviewData {

    val sampleSubscription: Subscription = Subscription(
        id = "sub-claude-1",
        preset = ServicePreset.CLAUDE,
        name = "Claude",
        planName = "Pro",
        amountMinor = 2_214L,
        currency = CurrencyCode.EUR,
        billingPeriod = BillingPeriod.MONTHLY,
        cycleStartDate = LocalDate.of(2026, 11, 28),
        paidUntil = LocalDate.of(2026, 12, 28),
        billingAnchorDay = 28,
        recipientNote = "Егор · СБП",
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = true,
        createdAtEpochMillis = 1_764_288_000_000L,
    )

    val samplePayments: List<PaymentEvent> = listOf(
        PaymentEvent(
            id = "pay-2",
            subscriptionId = sampleSubscription.id,
            paidAtEpochMillis = 1_764_288_000_000L,
            amountMinor = 2_214L,
            currency = CurrencyCode.EUR,
            periodStart = LocalDate.of(2026, 11, 28),
            periodEnd = LocalDate.of(2026, 12, 28),
        ),
        PaymentEvent(
            id = "pay-1",
            subscriptionId = sampleSubscription.id,
            paidAtEpochMillis = 1_761_609_600_000L,
            amountMinor = 2_214L,
            currency = CurrencyCode.EUR,
            periodStart = LocalDate.of(2026, 10, 28),
            periodEnd = LocalDate.of(2026, 11, 28),
        ),
    )

    val dashboardContentState: DashboardUiState.Content = DashboardUiState.Content(
        items = listOf(
            DashboardItem(
                id = "sub-gemini-1",
                name = "Gemini",
                planName = "AI Pro",
                amountText = "97,99 zł",
                rubEquivalentText = "≈ 2\u00A0156 ₽",
                status = PaymentStatus.OVERDUE,
                statusText = "Пора оплатить",
                dueDateText = "до 25 дек",
                daysLeft = -1L,
            ),
            DashboardItem(
                id = "sub-claude-1",
                name = "Claude",
                planName = "Pro",
                amountText = "22,14 €",
                rubEquivalentText = "≈ 2\u00A0214 ₽",
                status = PaymentStatus.DUE_SOON,
                statusText = "Осталось 2 дня",
                dueDateText = "до 28 дек",
                daysLeft = 2L,
            ),
            DashboardItem(
                id = "sub-chatgpt-1",
                name = "ChatGPT",
                planName = "Plus",
                amountText = "99,99 zł",
                rubEquivalentText = "≈ 2\u00A0200 ₽",
                status = PaymentStatus.PAID,
                statusText = "Оплачено · 14 дн.",
                dueDateText = "до 9 янв",
                daysLeft = 14L,
            ),
        ),
        monthlySummaryText = "≈ 6\u00A0570 ₽ / мес",
        monthlyOriginalSummaryText = "197,98 zł + 22,14 €",
        activeCountText = "3 активных",
        nearestLabel = "Gemini · 25 дек",
    )

    val dashboardEmptyState: DashboardUiState = DashboardUiState.Empty

    val detailsContentState: SubscriptionDetailsUiState.Content = SubscriptionDetailsUiState.Content(
        subscription = sampleSubscription,
        subtitle = "22,14 € (≈ 2\u00A0214 ₽) · раз в месяц",
        headline = "2 дня",
        statusText = "Оплачено до 28 декабря",
        status = PaymentStatus.DUE_SOON,
        progress = 0.93f,
        renewButtonLabel = "Оплатил · продлить до 28 янв",
        recipientNote = "Егор · СБП",
        reminderSummary = "За 3 дня, за 1 день, в день оплаты",
        paymentsCount = samplePayments.size,
        payments = samplePayments,
        isRenewing = false,
        isHistorySheetOpen = false,
    )

    val editorCreateState: SubscriptionEditorUiState = SubscriptionEditorUiState(
        isEditing = false,
        preset = ServicePreset.CLAUDE,
        selectedTierId = ServicePreset.CLAUDE.defaultTierId,
        name = "Claude",
        planName = "Pro",
        amountInput = "22,14",
        currency = CurrencyCode.EUR,
        paidUntil = LocalDate.of(2027, 1, 26),
        recipientNote = "Егор · СБП",
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = true,
    )

    val editorEditState: SubscriptionEditorUiState = SubscriptionEditorUiState(
        isEditing = true,
        preset = ServicePreset.CUSTOM,
        selectedTierId = null,
        name = "Spotify",
        planName = "Duo",
        amountInput = "12,99",
        currency = CurrencyCode.EUR,
        paidUntil = LocalDate.of(2027, 1, 15),
        recipientNote = "Егор · СБП",
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = false,
    )

    val settingsState: SettingsUiState = SettingsUiState(
        themeMode = ThemeMode.SYSTEM,
        reminderHour = 10,
        reminderMinute = 0,
        notificationsEnabled = true,
        showTimePicker = false,
    )
}
