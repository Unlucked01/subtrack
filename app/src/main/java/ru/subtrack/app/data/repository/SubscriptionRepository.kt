package ru.subtrack.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.subtrack.app.data.local.SubscriptionDao
import ru.subtrack.app.data.local.toEntity
import ru.subtrack.app.data.local.toModel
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
    private val clock: () -> Clock = Clock::systemDefaultZone,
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
        require(subscription.amountMinor > 0L) {
            "Subscription amountMinor must be positive, got ${subscription.amountMinor}"
        }
        require(subscription.billingAnchorDay in 1..31) {
            "Subscription billingAnchorDay must be in 1..31, got ${subscription.billingAnchorDay}"
        }
        val result = dao.saveInTransaction(subscription.toEntity())
        val saved = result.savedEntity.toModel()
        val settings = settingsRepository.getCurrent()
        reminderScheduler.schedule(saved, settings.reminderHour, settings.reminderMinute)
        return SaveSubscriptionResult(
            subscription = saved,
            isFirstSubscription = result.isFirstSubscription,
        )
    }

    override suspend fun delete(subscriptionId: String) {
        dao.deleteById(subscriptionId)
        reminderScheduler.cancel(subscriptionId)
    }

    override suspend fun renew(subscriptionId: String): RenewalReceipt? {
        val currentClock = clock()
        val result = dao.renewInTransaction(
            subscriptionId = subscriptionId,
            today = LocalDate.now(currentClock),
            paidAtEpochMillis = currentClock.millis(),
            paymentEventId = idGenerator(),
        ) ?: return null
        val settings = settingsRepository.getCurrent()
        reminderScheduler.cancel(subscriptionId)
        reminderScheduler.schedule(
            result.updatedEntity.toModel(),
            settings.reminderHour,
            settings.reminderMinute,
        )
        return RenewalReceipt(
            subscriptionId = subscriptionId,
            paymentEventId = result.paymentEventId,
            previousCycleStart = result.previousCycleStart,
            previousPaidUntil = result.previousPaidUntil,
            newPaidUntil = result.newPaidUntil,
        )
    }

    override suspend fun undoRenewal(receipt: RenewalReceipt): Boolean {
        val reverted = dao.revertRenewal(
            subscriptionId = receipt.subscriptionId,
            paymentEventId = receipt.paymentEventId,
            expectedNewPaidUntil = receipt.newPaidUntil.toString(),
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
