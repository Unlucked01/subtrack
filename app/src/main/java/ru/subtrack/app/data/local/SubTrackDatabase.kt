package ru.subtrack.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [SubscriptionEntity::class, PaymentEventEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SubTrackDatabase : RoomDatabase() {
    abstract fun subscriptionDao(): SubscriptionDao

    companion object {
        const val DATABASE_NAME = "subtrack.db"
    }
}
