package ru.subtrack.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import ru.subtrack.app.data.repository.RenewalReceipt
import ru.subtrack.app.data.repository.SaveSubscriptionResult
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.BillingDateCalculator
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ExchangeRates
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.notifications.ReminderScheduler
import ru.subtrack.app.notifications.SubscriptionNotificationDisplayer
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

class FakeSubscriptionRepository(
    initialSubscriptions: List<Subscription> = emptyList(),
    initialPayments: List<PaymentEvent> = emptyList(),
    var today: LocalDate = LocalDate.of(2026, 12, 26),
    var nowMillis: Long = 1_798_272_000_000L,
) : SubscriptionRepository {

    private val subscriptionsFlow = MutableStateFlow(sortSubscriptions(initialSubscriptions))
    private val paymentsFlow = MutableStateFlow(initialPayments.sortedByDescending { it.paidAtEpochMillis })
    private var nextPaymentId = 1

    val saveCalls = mutableListOf<Subscription>()
    val deletedIds = mutableListOf<String>()
    val renewCalls = mutableListOf<String>()
    val undoCalls = mutableListOf<RenewalReceipt>()

    var onBeforeSave: (suspend () -> Unit)? = null
    var onBeforeRenew: (suspend () -> Unit)? = null

    override fun observeAll(): Flow<List<Subscription>> = subscriptionsFlow

    override fun observeById(id: String): Flow<Subscription?> =
        subscriptionsFlow.map { list -> list.firstOrNull { it.id == id } }

    override fun observePayments(subscriptionId: String): Flow<List<PaymentEvent>> =
        paymentsFlow.map { list ->
            list.filter { it.subscriptionId == subscriptionId }
                .sortedByDescending { it.paidAtEpochMillis }
        }

    override suspend fun getAll(): List<Subscription> = subscriptionsFlow.value

    override suspend fun getById(id: String): Subscription? =
        subscriptionsFlow.value.firstOrNull { it.id == id }

    override suspend fun save(subscription: Subscription): SaveSubscriptionResult {
        onBeforeSave?.invoke()
        val current = subscriptionsFlow.value
        val existing = current.firstOrNull { it.id == subscription.id }
        val isFirst = existing == null && current.isEmpty()
        val normalized = if (existing != null && existing.paidUntil != subscription.paidUntil) {
            subscription.copy(billingAnchorDay = subscription.paidUntil.dayOfMonth)
        } else {
            subscription
        }
        saveCalls += normalized
        val updated = current.filterNot { it.id == normalized.id } + normalized
        subscriptionsFlow.value = sortSubscriptions(updated)
        return SaveSubscriptionResult(
            subscription = normalized,
            isFirstSubscription = isFirst,
        )
    }

    override suspend fun delete(subscriptionId: String) {
        deletedIds += subscriptionId
        subscriptionsFlow.value = subscriptionsFlow.value.filterNot { it.id == subscriptionId }
        paymentsFlow.value = paymentsFlow.value.filterNot { it.subscriptionId == subscriptionId }
    }

    override suspend fun renew(subscriptionId: String): RenewalReceipt? {
        onBeforeRenew?.invoke()
        renewCalls += subscriptionId
        val existing = getById(subscriptionId) ?: return null
        val calc = BillingDateCalculator.calculateRenewal(
            paidUntil = existing.paidUntil,
            period = existing.billingPeriod,
            anchorDay = existing.billingAnchorDay,
            today = today,
        )
        val paymentId = "payment-${nextPaymentId++}"
        val updated = existing.copy(
            cycleStartDate = calc.newCycleStart,
            paidUntil = calc.newPaidUntil,
        )
        subscriptionsFlow.value = sortSubscriptions(
            subscriptionsFlow.value.filterNot { it.id == subscriptionId } + updated,
        )
        val payment = PaymentEvent(
            id = paymentId,
            subscriptionId = subscriptionId,
            paidAtEpochMillis = nowMillis,
            amountMinor = existing.amountMinor,
            currency = existing.currency,
            periodStart = calc.newCycleStart,
            periodEnd = calc.newPaidUntil,
        )
        paymentsFlow.value = (paymentsFlow.value + payment).sortedByDescending { it.paidAtEpochMillis }
        return RenewalReceipt(
            subscriptionId = subscriptionId,
            paymentEventId = paymentId,
            previousCycleStart = existing.cycleStartDate,
            previousPaidUntil = existing.paidUntil,
            newPaidUntil = calc.newPaidUntil,
        )
    }

    override suspend fun undoRenewal(receipt: RenewalReceipt): Boolean {
        undoCalls += receipt
        val existingSub = getById(receipt.subscriptionId) ?: return false
        if (existingSub.paidUntil != receipt.newPaidUntil) return false
        val existingPayment = paymentsFlow.value.firstOrNull {
            it.id == receipt.paymentEventId && it.subscriptionId == receipt.subscriptionId
        } ?: return false
        paymentsFlow.value = paymentsFlow.value.filterNot { it.id == existingPayment.id }
        val restored = existingSub.copy(
            cycleStartDate = receipt.previousCycleStart,
            paidUntil = receipt.previousPaidUntil,
        )
        subscriptionsFlow.value = sortSubscriptions(
            subscriptionsFlow.value.filterNot { it.id == restored.id } + restored,
        )
        return true
    }

    private fun sortSubscriptions(list: List<Subscription>): List<Subscription> =
        list.sortedWith(
            compareBy<Subscription> { it.paidUntil }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
}

class FakeSettingsRepository(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {

    private val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state

    override suspend fun getCurrent(): AppSettings = state.value

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.value = state.value.copy(themeMode = mode)
    }

    override suspend fun setReminderTime(hour: Int, minute: Int) {
        state.value = state.value.copy(reminderHour = hour, reminderMinute = minute)
    }

    override suspend fun setExchangeRates(rates: ExchangeRates) {
        state.value = state.value.copy(exchangeRates = rates)
    }

    override suspend fun markNotificationPermissionRequested() {
        state.value = state.value.copy(notificationPermissionRequested = true)
    }
}

class FakeReminderScheduler : ReminderScheduler {
    data class ScheduleCall(
        val subscription: Subscription,
        val hour: Int,
        val minute: Int,
    )

    data class RescheduleAllCall(
        val subscriptions: List<Subscription>,
        val hour: Int,
        val minute: Int,
    )

    val scheduleCalls = mutableListOf<ScheduleCall>()
    val cancelledIds = mutableListOf<String>()
    val rescheduleAllCalls = mutableListOf<RescheduleAllCall>()

    override fun schedule(subscription: Subscription, hour: Int, minute: Int) {
        scheduleCalls += ScheduleCall(subscription, hour, minute)
    }

    override fun cancel(subscriptionId: String) {
        cancelledIds += subscriptionId
    }

    override suspend fun rescheduleAll(subscriptions: List<Subscription>, hour: Int, minute: Int) {
        rescheduleAllCalls += RescheduleAllCall(subscriptions, hour, minute)
    }
}

class FakeNotificationDisplayer(
    var permissionGranted: Boolean = true,
    var showTestResult: Boolean = true,
) : SubscriptionNotificationDisplayer {

    var createChannelsCount: Int = 0
    var testNotificationCount: Int = 0
    val shownReminders = mutableListOf<Pair<Subscription, Int>>()
    val cancelledIds = mutableListOf<String>()

    override fun createChannels() {
        createChannelsCount += 1
    }

    override fun showReminder(subscription: Subscription, offsetDays: Int): Boolean {
        if (!permissionGranted) return false
        shownReminders += subscription to offsetDays
        return true
    }

    override fun showTestNotification(): Boolean {
        if (!permissionGranted) return false
        testNotificationCount += 1
        return showTestResult
    }

    override fun cancel(subscriptionId: String) {
        cancelledIds += subscriptionId
    }

    override fun hasPermission(): Boolean = permissionGranted
}

fun sampleSubscription(
    id: String = "sub-1",
    preset: ServicePreset = ServicePreset.CLAUDE,
    name: String = "Claude",
    planName: String = "Pro",
    amountMinor: Long = 220_000L,
    currency: CurrencyCode = CurrencyCode.RUB,
    billingPeriod: BillingPeriod = BillingPeriod.MONTHLY,
    cycleStartDate: LocalDate = LocalDate.of(2026, 11, 28),
    paidUntil: LocalDate = LocalDate.of(2026, 12, 28),
    billingAnchorDay: Int = paidUntil.dayOfMonth,
    recipientNote: String = "Егор · СБП",
    remind3Days: Boolean = true,
    remind1Day: Boolean = true,
    remindOnDueDate: Boolean = true,
    createdAtEpochMillis: Long = 1_798_000_000_000L,
): Subscription = Subscription(
    id = id,
    preset = preset,
    name = name,
    planName = planName,
    amountMinor = amountMinor,
    currency = currency,
    billingPeriod = billingPeriod,
    cycleStartDate = cycleStartDate,
    paidUntil = paidUntil,
    billingAnchorDay = billingAnchorDay,
    recipientNote = recipientNote,
    remind3Days = remind3Days,
    remind1Day = remind1Day,
    remindOnDueDate = remindOnDueDate,
    createdAtEpochMillis = createdAtEpochMillis,
)
