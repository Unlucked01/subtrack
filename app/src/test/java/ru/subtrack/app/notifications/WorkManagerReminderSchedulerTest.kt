package ru.subtrack.app.notifications

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkManagerReminderSchedulerTest {

    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var fakeNotifications: FakeNotificationDisplayer
    private lateinit var scheduler: WorkManagerReminderScheduler
    private var currentNow: Instant = Instant.parse("2026-05-10T08:00:00Z")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        workManager = WorkManager.getInstance(context)
        fakeNotifications = FakeNotificationDisplayer()
        scheduler = WorkManagerReminderScheduler(
            context = context,
            notifications = fakeNotifications,
            zoneId = { ZoneOffset.UTC },
            now = { currentNow },
        )
    }

    @Test
    fun schedule_enqueuesUniqueWorksWithTagAndInputData() {
        val sub = sampleSubscription(
            id = "sub-1",
            paidUntil = LocalDate.of(2026, 5, 20),
        )

        scheduler.schedule(sub, hour = 10, minute = 0)

        val taggedInfos = workManager.getWorkInfosByTag("sub-reminder-sub-1").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(3, taggedInfos.size)

        val expectedDelays = mapOf(
            3 to java.time.Duration.ofDays(7).plusHours(2).toMillis(),
            1 to java.time.Duration.ofDays(9).plusHours(2).toMillis(),
            0 to java.time.Duration.ofDays(10).plusHours(2).toMillis(),
        )

        listOf(3, 1, 0).forEach { offset ->
            val uniqueInfos = workManager.getWorkInfosForUniqueWork("sub-reminder-sub-1-$offset").get()
                .filter { it.state == WorkInfo.State.ENQUEUED }
            assertEquals(1, uniqueInfos.size)
            val info = uniqueInfos.single()
            assertTrue(info.tags.contains("sub-reminder-sub-1"))
            assertEquals(expectedDelays[offset], info.initialDelayMillis)
        }
    }

    @Test
    fun schedule_replacesPreviousWorksWhenFlagsChange() {
        val sub = sampleSubscription(
            id = "sub-2",
            paidUntil = LocalDate.of(2026, 5, 20),
            remind3Days = true,
            remind1Day = true,
            remindOnDueDate = true,
        )
        scheduler.schedule(sub, hour = 10, minute = 0)
        assertEquals(
            3,
            workManager.getWorkInfosByTag("sub-reminder-sub-2").get()
                .count { it.state == WorkInfo.State.ENQUEUED },
        )

        scheduler.schedule(
            sub.copy(remind3Days = false, remind1Day = false, remindOnDueDate = true),
            hour = 10,
            minute = 0,
        )

        val activeAfterUpdate = workManager.getWorkInfosByTag("sub-reminder-sub-2").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, activeAfterUpdate.size)

        val dueDateWork = workManager.getWorkInfosForUniqueWork("sub-reminder-sub-2-0").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, dueDateWork.size)
        val threeDayWork = workManager.getWorkInfosForUniqueWork("sub-reminder-sub-2-3").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
        assertTrue(threeDayWork.isEmpty())
    }

    @Test
    fun cancel_cancelsAllTaggedWorksAndNotifications() {
        val sub = sampleSubscription(
            id = "sub-cancel",
            paidUntil = LocalDate.of(2026, 5, 20),
        )
        scheduler.schedule(sub, hour = 10, minute = 0)

        scheduler.cancel(sub.id)

        val active = workManager.getWorkInfosByTag("sub-reminder-sub-cancel").get()
            .filter { !it.state.isFinished }
        assertTrue(active.isEmpty())
        assertEquals(listOf("sub-cancel"), fakeNotifications.cancelledIds)
    }

    @Test
    fun rescheduleAll_reschedulesEverySubscription() = runTest {
        val sub1 = sampleSubscription(
            id = "sub-a",
            paidUntil = LocalDate.of(2026, 5, 20),
            remind3Days = true,
            remind1Day = false,
            remindOnDueDate = false,
        )
        val sub2 = sampleSubscription(
            id = "sub-b",
            paidUntil = LocalDate.of(2026, 5, 25),
            remind3Days = true,
            remind1Day = true,
            remindOnDueDate = true,
        )

        scheduler.rescheduleAll(listOf(sub1, sub2), hour = 12, minute = 30)

        val activeA = workManager.getWorkInfosByTag("sub-reminder-sub-a").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
        val activeB = workManager.getWorkInfosByTag("sub-reminder-sub-b").get()
            .filter { it.state == WorkInfo.State.ENQUEUED }

        assertEquals(1, activeA.size)
        assertEquals(3, activeB.size)
    }

    @Test
    fun buildInputData_populatesExpectedKeys() {
        val data = WorkManagerReminderScheduler.buildInputData(
            subscriptionId = "sub-99",
            expectedPaidUntil = LocalDate.of(2026, 6, 15),
            offsetDays = 1,
        )

        assertEquals("sub-99", data.getString(SubscriptionReminderWorker.KEY_SUBSCRIPTION_ID))
        assertEquals("2026-06-15", data.getString(SubscriptionReminderWorker.KEY_EXPECTED_PAID_UNTIL))
        assertEquals(1, data.getInt(SubscriptionReminderWorker.KEY_OFFSET_DAYS, -1))
    }

    private fun sampleSubscription(
        id: String,
        paidUntil: LocalDate,
        remind3Days: Boolean = true,
        remind1Day: Boolean = true,
        remindOnDueDate: Boolean = true,
    ) = Subscription(
        id = id,
        preset = ServicePreset.CLAUDE,
        name = "Claude",
        planName = "Pro",
        amountMinor = 220_000L,
        currency = CurrencyCode.RUB,
        billingPeriod = BillingPeriod.MONTHLY,
        cycleStartDate = paidUntil.minusMonths(1),
        paidUntil = paidUntil,
        billingAnchorDay = paidUntil.dayOfMonth,
        recipientNote = "",
        remind3Days = remind3Days,
        remind1Day = remind1Day,
        remindOnDueDate = remindOnDueDate,
        createdAtEpochMillis = 1_700_000_000_000L,
    )

    private class FakeNotificationDisplayer : SubscriptionNotificationDisplayer {
        val cancelledIds = mutableListOf<String>()
        override fun createChannels() = Unit
        override fun showReminder(subscription: Subscription, offsetDays: Int): Boolean = true
        override fun showTestNotification(): Boolean = true
        override fun cancel(subscriptionId: String) {
            cancelledIds += subscriptionId
        }
        override fun hasPermission(): Boolean = true
    }
}
