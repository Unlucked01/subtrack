package ru.subtrack.app.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import ru.subtrack.app.data.repository.RenewalReceipt
import ru.subtrack.app.data.repository.SaveSubscriptionResult
import ru.subtrack.app.data.repository.SubscriptionRepository
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.DeepLinks
import ru.subtrack.app.model.PaymentEvent
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubscriptionReminderWorkerTest {

    private lateinit var context: Context
    private lateinit var fakeRepo: InMemorySubscriptionRepository
    private lateinit var fakeDisplayer: RecordingNotificationDisplayer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fakeRepo = InMemorySubscriptionRepository()
        fakeDisplayer = RecordingNotificationDisplayer()
    }

    @Test
    fun doWork_showsReminderWhenSubscriptionMatchesAndFlagEnabled() = runTest {
        val sub = sampleSubscription(
            id = "sub-1",
            paidUntil = LocalDate.of(2026, 5, 20),
        )
        fakeRepo.put(sub)

        val result = runWorker(
            subscriptionId = sub.id,
            expectedPaidUntil = "2026-05-20",
            offsetDays = 3,
        )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(sub.id to 3), fakeDisplayer.shownReminders)
    }

    @Test
    fun doWork_skipsGhostPushWhenSubscriptionDeleted() = runTest {
        val result = runWorker(
            subscriptionId = "deleted-id",
            expectedPaidUntil = "2026-05-20",
            offsetDays = 1,
        )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(fakeDisplayer.shownReminders.isEmpty())
    }

    @Test
    fun doWork_skipsGhostPushWhenPaidUntilAlreadyRenewed() = runTest {
        val renewed = sampleSubscription(
            id = "sub-renewed",
            paidUntil = LocalDate.of(2026, 6, 20),
        )
        fakeRepo.put(renewed)

        val result = runWorker(
            subscriptionId = renewed.id,
            expectedPaidUntil = "2026-05-20",
            offsetDays = 0,
        )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(fakeDisplayer.shownReminders.isEmpty())
    }

    @Test
    fun doWork_skipsGhostPushWhenCorrespondingFlagDisabled() = runTest {
        val sub = sampleSubscription(
            id = "sub-flags",
            paidUntil = LocalDate.of(2026, 5, 20),
            remind3Days = false,
            remind1Day = false,
            remindOnDueDate = false,
        )
        fakeRepo.put(sub)

        listOf(3, 1, 0).forEach { offset ->
            val result = runWorker(
                subscriptionId = sub.id,
                expectedPaidUntil = "2026-05-20",
                offsetDays = offset,
            )
            assertEquals(ListenableWorker.Result.success(), result)
        }

        assertTrue(fakeDisplayer.shownReminders.isEmpty())
    }

    @Test
    @Config(sdk = [33])
    fun androidDisplayer_returnsFalseWithoutSecurityExceptionWhenPermissionDeniedOnApi33() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val displayer = AndroidSubscriptionNotificationDisplayer(app)
        val sub = sampleSubscription(id = "sub-perm", paidUntil = LocalDate.of(2026, 5, 20))

        assertFalse(displayer.hasPermission())
        assertFalse(displayer.showReminder(sub, offsetDays = 1))
        assertFalse(displayer.showTestNotification())

        val manager = app.getSystemService(NotificationManager::class.java)
        assertTrue(Shadows.shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [33])
    fun androidDisplayer_postsFormattedNotificationWithDeepLinkWhenPermissionGranted() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val displayer = AndroidSubscriptionNotificationDisplayer(
            context = app,
            currentYear = { 2026 },
        )
        val sub = sampleSubscription(
            id = "sub-live",
            name = "Claude",
            amountMinor = 220_000L,
            currency = CurrencyCode.RUB,
            paidUntil = LocalDate.of(2026, 12, 28),
            recipientNote = "Егор · СБП",
        )

        assertTrue(displayer.hasPermission())
        assertTrue(displayer.showReminder(sub, offsetDays = 3))

        val manager = app.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(SubscriptionNotifications.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals("Напоминания об оплате", channel.name.toString())

        val posted = Shadows.shadowOf(manager).allNotifications
        assertEquals(1, posted.size)
        val notification = posted.single()
        assertEquals(
            "Через 3 дня оплата Claude",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        assertEquals(
            "2\u00A0200 ₽ · до 28 декабря · Егор · СБП",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )

        val shadowPendingIntent = Shadows.shadowOf(notification.contentIntent)
        val launchIntent = shadowPendingIntent.savedIntent
        assertEquals(DeepLinks.subscriptionUri("sub-live"), launchIntent.dataString)
        assertEquals(app.packageName, launchIntent.`package`)

        // Verify 1-day and due-date titles, body without recipientNote, test notification, and cancel
        assertEquals("Завтра оплата Claude", SubscriptionNotifications.formatTitle("Claude", 1))
        assertEquals("Сегодня оплата Claude", SubscriptionNotifications.formatTitle("Claude", 0))
        assertEquals(
            "2\u00A0200 ₽ · до 28 декабря",
            SubscriptionNotifications.formatBody(sub.copy(recipientNote = "   "), 2026),
        )

        assertTrue(displayer.showTestNotification())
        assertEquals(2, Shadows.shadowOf(manager).allNotifications.size)

        displayer.cancel("sub-live")
        assertEquals(1, Shadows.shadowOf(manager).allNotifications.size)
    }

    private suspend fun runWorker(
        subscriptionId: String,
        expectedPaidUntil: String,
        offsetDays: Int,
    ): ListenableWorker.Result {
        val deps = object : ReminderWorkerDependencies {
            override val subscriptionRepository: SubscriptionRepository = fakeRepo
            override val notificationDisplayer: SubscriptionNotificationDisplayer = fakeDisplayer
        }
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = SubscriptionReminderWorker(
                appContext = appContext,
                params = workerParameters,
                dependenciesOverride = deps,
            )
        }
        val worker = TestListenableWorkerBuilder<SubscriptionReminderWorker>(context)
            .setInputData(
                workDataOf(
                    SubscriptionReminderWorker.KEY_SUBSCRIPTION_ID to subscriptionId,
                    SubscriptionReminderWorker.KEY_EXPECTED_PAID_UNTIL to expectedPaidUntil,
                    SubscriptionReminderWorker.KEY_OFFSET_DAYS to offsetDays,
                ),
            )
            .setWorkerFactory(factory)
            .build()
        return worker.doWork()
    }

    private fun sampleSubscription(
        id: String,
        name: String = "Claude",
        amountMinor: Long = 220_000L,
        currency: CurrencyCode = CurrencyCode.RUB,
        paidUntil: LocalDate,
        recipientNote: String = "",
        remind3Days: Boolean = true,
        remind1Day: Boolean = true,
        remindOnDueDate: Boolean = true,
    ) = Subscription(
        id = id,
        preset = ServicePreset.CLAUDE,
        name = name,
        planName = "Pro",
        amountMinor = amountMinor,
        currency = currency,
        billingPeriod = BillingPeriod.MONTHLY,
        cycleStartDate = paidUntil.minusMonths(1),
        paidUntil = paidUntil,
        billingAnchorDay = paidUntil.dayOfMonth,
        recipientNote = recipientNote,
        remind3Days = remind3Days,
        remind1Day = remind1Day,
        remindOnDueDate = remindOnDueDate,
        createdAtEpochMillis = 1_700_000_000_000L,
    )

    private class RecordingNotificationDisplayer : SubscriptionNotificationDisplayer {
        val shownReminders = mutableListOf<Pair<String, Int>>()
        override fun createChannels() = Unit
        override fun showReminder(subscription: Subscription, offsetDays: Int): Boolean {
            shownReminders += subscription.id to offsetDays
            return true
        }
        override fun showTestNotification(): Boolean = true
        override fun cancel(subscriptionId: String) = Unit
        override fun hasPermission(): Boolean = true
    }

    private class InMemorySubscriptionRepository : SubscriptionRepository {
        private val items = MutableStateFlow<Map<String, Subscription>>(emptyMap())

        fun put(subscription: Subscription) {
            items.value = items.value + (subscription.id to subscription)
        }

        override fun observeAll(): Flow<List<Subscription>> = items.map { it.values.toList() }
        override fun observeById(id: String): Flow<Subscription?> = items.map { it[id] }
        override fun observePayments(subscriptionId: String): Flow<List<PaymentEvent>> =
            MutableStateFlow(emptyList())
        override suspend fun getAll(): List<Subscription> = items.value.values.toList()
        override suspend fun getById(id: String): Subscription? = items.value[id]
        override suspend fun save(subscription: Subscription): SaveSubscriptionResult {
            val isFirst = items.value.isEmpty()
            put(subscription)
            return SaveSubscriptionResult(subscription, isFirst)
        }
        override suspend fun delete(subscriptionId: String) {
            items.value = items.value - subscriptionId
        }
        override suspend fun renew(subscriptionId: String): RenewalReceipt? = null
        override suspend fun undoRenewal(receipt: RenewalReceipt): Boolean = false
    }
}
