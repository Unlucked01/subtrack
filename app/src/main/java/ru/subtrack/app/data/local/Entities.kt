package ru.subtrack.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "subscriptions",
    indices = [
        Index(value = ["paidUntil", "name"]),
    ],
)
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val preset: String,
    val name: String,
    val planName: String,
    val amountMinor: Long,
    val currency: String,
    val billingPeriod: String,
    val cycleStartDate: String,
    val paidUntil: String,
    val billingAnchorDay: Int,
    val recipientNote: String,
    val remind3Days: Boolean,
    val remind1Day: Boolean,
    val remindOnDueDate: Boolean,
    val createdAtEpochMillis: Long,
)

@Entity(
    tableName = "payment_events",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["subscriptionId", "paidAtEpochMillis"]),
    ],
)
data class PaymentEventEntity(
    @PrimaryKey val id: String,
    val subscriptionId: String,
    val paidAtEpochMillis: Long,
    val amountMinor: Long,
    val currency: String,
    val periodStart: String,
    val periodEnd: String,
)
