package ru.subtrack.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.subtrack.app.data.local.PaymentEventEntity
import ru.subtrack.app.data.local.SubscriptionDao
import ru.subtrack.app.data.local.toEntity
import ru.subtrack.app.data.local.toModel
import ru.subtrack.app.model.BillingDateCalculator
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.notifications.ReminderScheduler
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

data class RenewalReceipt(
    val subscriptionId: String,
    val paymentEventId: String,
    val previousCycleStart: LocalDate,
    val previousPaidUntil: LocalDate,
    val newPaidUntil: LocalDate,
)

data class SaveSubscriptionResult(
    val subscription: Subscription,
    val isFirstSubscription: Boolean,
)

interface SubscriptionRepository {
    fun observeAll(): Flow<List<Subscription>>
    fun observeById(id: String): Flow<Subscription?>
    fun observePayments(subscriptionId: String): Flow<List<PaymentEvent>>
    suspend fun getAll(): List<Subscription>
    suspend fun getById(id: String): Subscription?
    suspend fun save(subscription: Subscription): SaveSubscriptionResult
    suspend fun delete(subscriptionId: String)
    suspend fun renew(subscriptionId: String): RenewalReceipt?
    suspend fun undoRenewal(receipt: RenewalReceipt): Boolean
}

class RoomSubscriptionRepository(
    private val dao: SubscriptionDao,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : SubscriptionRepository {

    override fun observeAll(): Flow<List<Subscription>> =
        dao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observeById(id: String): Flow<Subscription?> =
        dao.observeById(id).map { it?.toModel() }

    override fun observePayments(subscriptionId: String): Flow<List<PaymentEvent>> =
        dao.observePayments(subscriptionId).map { entities -> entities.map { it.toModel() } }

    override suspend fun getAll(): List<Subscription> =
        dao.getAll().map { it.toModel() }

    override suspend fun getById(id: String): Subscription? =
        dao.getById(id)?.toModel()

    override suspend fun save(subscription: Subscription): SaveSubscriptionResult {
        val existing = dao.getById(subscription.id)?.toModel()
        val normalized = if (existing != null && existing.paidUntil != subscription.paidUntil) {
            subscription.copy(billingAnchorDay = subscription.paidUntil.dayOfMonth)
        } else {
            subscription
        }
        val isFirst = dao.upsertAndCheckFirst(normalized.toEntity())
        val settings = settingsRepository.getCurrent()
        reminderScheduler.schedule(normalized, settings.reminderHour, settings.reminderMinute)
        return SaveSubscriptionResult(
            subscription = normalized,
            isFirstSubscription = isFirst,
        )
    }

    override suspend fun delete(subscriptionId: String) {
        dao.deleteById(subscriptionId)
        reminderScheduler.cancel(subscriptionId)
    }

    override suspend fun renew(subscriptionId: String): RenewalReceipt? {
        val current = dao.getById(subscriptionId)?.toModel() ?: return null
        val today = LocalDate.now(clock)
        val calculation = BillingDateCalculator.calculateRenewal(
            paidUntil = current.paidUntil,
            period = current.billingPeriod,
            anchorDay = current.billingAnchorDay,
            today = today,
        )
        val paymentEventId = idGenerator()
        val paymentEvent = PaymentEventEntity(
            id = paymentEventId,
            subscriptionId = current.id,
            paidAtEpochMillis = clock.millis(),
            amountMinor = current.amountMinor,
            currency = current.currency.name,
            periodStart = calculation.newCycleStart.toString(),
            periodEnd = calculation.newPaidUntil.toString(),
        )
        dao.applyRenewal(
            subscriptionId = current.id,
            newCycleStart = calculation.newCycleStart.toString(),
            newPaidUntil = calculation.newPaidUntil.toString(),
            paymentEvent = paymentEvent,
        )
        val updated = current.copy(
            cycleStartDate = calculation.newCycleStart,
            paidUntil = calculation.newPaidUntil,
        )
        val settings = settingsRepository.getCurrent()
        reminderScheduler.schedule(updated, settings.reminderHour, settings.reminderMinute)
        return RenewalReceipt(
            subscriptionId = current.id,
            paymentEventId = paymentEventId,
            previousCycleStart = current.cycleStartDate,
            previousPaidUntil = current.paidUntil,
            newPaidUntil = calculation.newPaidUntil,
        )
    }

    override suspend fun undoRenewal(receipt: RenewalReceipt): Boolean {
        val reverted = dao.revertRenewal(
            subscriptionId = receipt.subscriptionId,
            paymentEventId = receipt.paymentEventId,
            previousCycleStart = receipt.previousCycleStart.toString(),
            previousPaidUntil = receipt.previousPaidUntil.toString(),
        )
        if (!reverted) return false
        val restored = dao.getById(receipt.subscriptionId)?.toModel()
        if (restored != null) {
            val settings = settingsRepository.getCurrent()
            reminderScheduler.schedule(restored, settings.reminderHour, settings.reminderMinute)
        }
        return true
    }
}
