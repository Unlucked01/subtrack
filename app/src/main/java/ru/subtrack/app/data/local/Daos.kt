package ru.subtrack.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.subtrack.app.model.BillingDateCalculator
import java.time.LocalDate

data class SaveTransactionResult(
    val savedEntity: SubscriptionEntity,
    val isFirstSubscription: Boolean,
)

data class RenewalTransactionResult(
    val updatedEntity: SubscriptionEntity,
    val paymentEventId: String,
    val previousCycleStart: LocalDate,
    val previousPaidUntil: LocalDate,
    val newPaidUntil: LocalDate,
)

@Dao
interface SubscriptionDao {

    @Query("SELECT * FROM subscriptions ORDER BY paidUntil ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    fun observeById(id: String): Flow<SubscriptionEntity?>

    @Query("SELECT * FROM subscriptions ORDER BY paidUntil ASC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getById(id: String): SubscriptionEntity?

    @Query("SELECT COUNT(*) FROM subscriptions")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: SubscriptionEntity)

    @Transaction
    suspend fun saveInTransaction(entity: SubscriptionEntity): SaveTransactionResult {
        val existing = getById(entity.id)
        val isFirst = existing == null && count() == 0
        val normalized = if (existing != null && existing.paidUntil != entity.paidUntil) {
            entity.copy(billingAnchorDay = LocalDate.parse(entity.paidUntil).dayOfMonth)
        } else {
            entity
        }
        upsert(normalized)
        return SaveTransactionResult(
            savedEntity = normalized,
            isFirstSubscription = isFirst,
        )
    }

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        """
        UPDATE subscriptions
        SET cycleStartDate = :cycleStartDate, paidUntil = :paidUntil
        WHERE id = :id
        """,
    )
    suspend fun updateDates(
        id: String,
        cycleStartDate: String,
        paidUntil: String,
    ): Int

    @Query("SELECT * FROM payment_events WHERE subscriptionId = :subscriptionId ORDER BY paidAtEpochMillis DESC")
    fun observePayments(subscriptionId: String): Flow<List<PaymentEventEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentEvent(event: PaymentEventEntity)

    @Query("DELETE FROM payment_events WHERE id = :eventId AND subscriptionId = :subscriptionId")
    suspend fun deletePaymentEventById(eventId: String, subscriptionId: String): Int

    @Transaction
    suspend fun renewInTransaction(
        subscriptionId: String,
        today: LocalDate,
        paidAtEpochMillis: Long,
        paymentEventId: String,
    ): RenewalTransactionResult? {
        val currentEntity = getById(subscriptionId) ?: return null
        val current = currentEntity.toModel()
        val calculation = BillingDateCalculator.calculateRenewal(
            paidUntil = current.paidUntil,
            period = current.billingPeriod,
            anchorDay = current.billingAnchorDay,
            today = today,
        )
        val newCycleStart = calculation.newCycleStart.toString()
        val newPaidUntil = calculation.newPaidUntil.toString()
        val updated = updateDates(
            id = current.id,
            cycleStartDate = newCycleStart,
            paidUntil = newPaidUntil,
        )
        if (updated != 1) return null
        val paymentEvent = PaymentEventEntity(
            id = paymentEventId,
            subscriptionId = current.id,
            paidAtEpochMillis = paidAtEpochMillis,
            amountMinor = current.amountMinor,
            currency = current.currency.name,
            periodStart = newCycleStart,
            periodEnd = newPaidUntil,
        )
        insertPaymentEvent(paymentEvent)
        return RenewalTransactionResult(
            updatedEntity = currentEntity.copy(
                cycleStartDate = newCycleStart,
                paidUntil = newPaidUntil,
            ),
            paymentEventId = paymentEventId,
            previousCycleStart = current.cycleStartDate,
            previousPaidUntil = current.paidUntil,
            newPaidUntil = calculation.newPaidUntil,
        )
    }

    @Transaction
    suspend fun revertRenewal(
        subscriptionId: String,
        paymentEventId: String,
        expectedNewPaidUntil: String,
        previousCycleStart: String,
        previousPaidUntil: String,
    ): Boolean {
        val current = getById(subscriptionId) ?: return false
        if (current.paidUntil != expectedNewPaidUntil) return false
        val deleted = deletePaymentEventById(
            eventId = paymentEventId,
            subscriptionId = subscriptionId,
        )
        if (deleted != 1) return false
        val updated = updateDates(
            id = subscriptionId,
            cycleStartDate = previousCycleStart,
            paidUntil = previousPaidUntil,
        )
        return updated == 1
    }
}
