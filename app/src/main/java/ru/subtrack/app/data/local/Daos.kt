package ru.subtrack.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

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
    suspend fun upsertAndCheckFirst(entity: SubscriptionEntity): Boolean {
        val hadNone = count() == 0
        upsert(entity)
        return hadNone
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

    @Query("DELETE FROM payment_events WHERE id = :eventId")
    suspend fun deletePaymentEventById(eventId: String): Int

    @Transaction
    suspend fun applyRenewal(
        subscriptionId: String,
        newCycleStart: String,
        newPaidUntil: String,
        paymentEvent: PaymentEventEntity,
    ) {
        val updated = updateDates(
            id = subscriptionId,
            cycleStartDate = newCycleStart,
            paidUntil = newPaidUntil,
        )
        check(updated == 1) { "Subscription $subscriptionId not found during renewal" }
        insertPaymentEvent(paymentEvent)
    }

    @Transaction
    suspend fun revertRenewal(
        subscriptionId: String,
        paymentEventId: String,
        previousCycleStart: String,
        previousPaidUntil: String,
    ): Boolean {
        val deleted = deletePaymentEventById(paymentEventId)
        if (deleted != 1) return false
        updateDates(
            id = subscriptionId,
            cycleStartDate = previousCycleStart,
            paidUntil = previousPaidUntil,
        )
        return true
    }
}
