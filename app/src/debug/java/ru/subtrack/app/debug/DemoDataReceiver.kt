package ru.subtrack.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.subtrack.app.SubTrackApplication
import ru.subtrack.app.data.local.toEntity
import ru.subtrack.app.di.AppContainer
import ru.subtrack.app.model.BillingDateCalculator
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class DemoDataReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEED_DEMO) return

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SubTrackApplication
                DemoSeeder(app.container).seed()
                Log.i(TAG, "Demo data seeded")
            } catch (e: Exception) {
                Log.e(TAG, "Demo data seeding failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SEED_DEMO = "ru.subtrack.app.debug.SEED_DEMO"
        private const val TAG = "SubTrackDemo"
    }
}

private class DemoSeeder(
    private val container: AppContainer,
    private val today: LocalDate = LocalDate.now(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {

    suspend fun seed() {
        val existing = container.subscriptionRepository.getAll()
        existing.forEach { subscription ->
            container.reminderScheduler.cancel(subscription.id)
        }

        val subscriptions = buildDemoSubscriptions()
        val claude = subscriptions.first { it.preset == ServicePreset.CLAUDE }
        val claudePayments = buildClaudeHistory(claude)

        container.database.clearAllTables()
        val dao = container.database.subscriptionDao()
        container.database.withTransaction {
            subscriptions.forEach { subscription ->
                dao.upsert(subscription.toEntity())
            }
            claudePayments.forEach { payment ->
                dao.insertPaymentEvent(payment.toEntity())
            }
        }

        val settings = container.settingsRepository.getCurrent()
        container.reminderScheduler.rescheduleAll(
            subscriptions = subscriptions,
            hour = settings.reminderHour,
            minute = settings.reminderMinute,
        )
    }

    private fun buildDemoSubscriptions(): List<Subscription> {
        val gemini = monthlyDemoSubscription(
            id = "demo-gemini",
            preset = ServicePreset.GEMINI,
            name = "Gemini",
            planName = "AI Pro",
            paidUntil = today.minusDays(1),
        )
        val claude = monthlyDemoSubscription(
            id = "demo-claude",
            preset = ServicePreset.CLAUDE,
            name = "Claude",
            planName = "Pro",
            paidUntil = today.plusDays(2),
        )
        val chatGpt = monthlyDemoSubscription(
            id = "demo-chatgpt",
            preset = ServicePreset.CHATGPT,
            name = "ChatGPT",
            planName = "Plus",
            paidUntil = today.plusDays(16),
        )
        return listOf(gemini, claude, chatGpt)
    }

    private fun monthlyDemoSubscription(
        id: String,
        preset: ServicePreset,
        name: String,
        planName: String,
        paidUntil: LocalDate,
    ): Subscription {
        val cycleStart = BillingDateCalculator.initialCycleStart(
            paidUntil = paidUntil,
            period = BillingPeriod.MONTHLY,
            today = today,
        )
        val tier = preset.defaultTier
        return Subscription(
            id = id,
            preset = preset,
            name = name,
            planName = planName,
            amountMinor = tier?.amountMinor ?: DEMO_AMOUNT_MINOR,
            currency = tier?.currency ?: CurrencyCode.RUB,
            billingPeriod = BillingPeriod.MONTHLY,
            cycleStartDate = cycleStart,
            paidUntil = paidUntil,
            billingAnchorDay = paidUntil.dayOfMonth,
            recipientNote = DEMO_RECIPIENT,
            remind3Days = true,
            remind1Day = true,
            remindOnDueDate = true,
            createdAtEpochMillis = cycleStart.atTime(LocalTime.of(10, 0))
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli(),
        )
    }

    private fun buildClaudeHistory(claude: Subscription): List<PaymentEvent> {
        return (1..3).map { index ->
            val periodEnd = if (index == 1) {
                claude.paidUntil
            } else {
                BillingDateCalculator.stepDate(
                    base = claude.paidUntil,
                    steps = -(index - 1),
                    period = BillingPeriod.MONTHLY,
                    anchorDay = claude.billingAnchorDay,
                )
            }
            val periodStart = BillingDateCalculator.stepDate(
                base = claude.paidUntil,
                steps = -index,
                period = BillingPeriod.MONTHLY,
                anchorDay = claude.billingAnchorDay,
            )
            PaymentEvent(
                id = "demo-claude-payment-$index",
                subscriptionId = claude.id,
                paidAtEpochMillis = periodStart.atTime(LocalTime.of(10, 15))
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli(),
                amountMinor = claude.amountMinor,
                currency = claude.currency,
                periodStart = periodStart,
                periodEnd = periodEnd,
            )
        }
    }

    private companion object {
        const val DEMO_AMOUNT_MINOR = 220_000L
        const val DEMO_RECIPIENT = "Егор · СБП"
    }
}
