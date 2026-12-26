package ru.subtrack.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.subtrack.app.data.local.SubTrackDatabase
import ru.subtrack.app.data.repository.RoomSubscriptionRepository
import ru.subtrack.app.data.repository.SettingsRepository
import ru.subtrack.app.model.AppSettings
import ru.subtrack.app.model.BillingPeriod
import ru.subtrack.app.model.CurrencyCode
import ru.subtrack.app.model.ServicePreset
import ru.subtrack.app.model.Subscription
import ru.subtrack.app.model.ThemeMode
import ru.subtrack.app.notifications.ReminderScheduler
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubscriptionRepositoryTest {

    private lateinit var database: SubTrackDatabase
    private lateinit var fakeSettings: FakeSettingsRepository
    private lateinit var fakeScheduler: FakeReminderScheduler
    private lateinit var repository: RoomSubscriptionRepository

    private var nowInstant: Instant = Instant.parse("2026-01-20T09:00:00Z")
    private val nextGeneratedId = AtomicInteger(1)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SubTrackDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()

        fakeSettings = FakeSettingsRepository(
            AppSettings(
                themeMode = ThemeMode.SYSTEM,
                reminderHour = 9,
                reminderMinute = 30,
                notificationPermissionRequested = false,
            ),
        )
        fakeScheduler = FakeReminderScheduler()

        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = nowInstant
        }

        repository = RoomSubscriptionRepository(
            dao = database.subscriptionDao(),
            settingsRepository = fakeSettings,
            reminderScheduler = fakeScheduler,
            clock = clock,
            idGenerator = { "event-${nextGeneratedId.getAndIncrement()}" },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeAll_sortsByPaidUntilAscThenNameCaseInsensitiveAsc() = runTest {
        repository.save(
            sampleSubscription(
                id = "sub-late",
                name = "Alpha",
                paidUntil = LocalDate.of(2026, 3, 10),
            ),
        )
        repository.save(
            sampleSubscription(
                id = "sub-b",
                name = "gemini",
                paidUntil = LocalDate.of(2026, 2, 5),
            ),
        )
        repository.save(
            sampleSubscription(
                id = "sub-a",
                name = "Claude",
                paidUntil = LocalDate.of(2026, 2, 5),
            ),
        )

        val all = repository.observeAll().first()
        assertEquals(listOf("sub-a", "sub-b", "sub-late"), all.map { it.id })
    }

    @Test
    fun save_marksOnlyFirstSubscriptionAndSchedulesReminder() = runTest {
        val first = sampleSubscription(id = "sub-1", name = "Claude")
        val second = sampleSubscription(id = "sub-2", name = "ChatGPT")

        val firstResult = repository.save(first)
        val secondResult = repository.save(second)
        val updateResult = repository.save(first.copy(planName = "Max"))

        assertTrue(firstResult.isFirstSubscription)
        assertFalse(secondResult.isFirstSubscription)
        assertFalse(updateResult.isFirstSubscription)

        assertEquals(3, fakeScheduler.scheduledCalls.size)
        assertEquals("sub-1", fakeScheduler.scheduledCalls[0].subscription.id)
        assertEquals(9, fakeScheduler.scheduledCalls[0].hour)
        assertEquals(30, fakeScheduler.scheduledCalls[0].minute)
        assertEquals("Max", fakeScheduler.scheduledCalls[2].subscription.planName)
    }

    @Test
    fun delete_cascadesPaymentEventsAndCancelsReminders() = runTest {
        val sub = sampleSubscription(
            id = "sub-del",
            cycleStartDate = LocalDate.of(2026, 1, 1),
            paidUntil = LocalDate.of(2026, 2, 1),
            billingAnchorDay = 1,
        )
        repository.save(sub)
        val receipt = repository.renew(sub.id)
        assertNotNull(receipt)
        assertEquals(1, repository.observePayments(sub.id).first().size)

        repository.delete(sub.id)

        assertNull(repository.getById(sub.id))
        assertTrue(repository.observePayments(sub.id).first().isEmpty())
        assertEquals(listOf(sub.id), fakeScheduler.cancelledIds)
    }

    @Test
    fun renew_atomicallyAdvancesDatesPreservesAnchorCreatesPaymentAndReschedules() = runTest {
        nowInstant = Instant.parse("2026-01-31T12:00:00Z")
        val sub = sampleSubscription(
            id = "sub-anchor",
            cycleStartDate = LocalDate.of(2025, 12, 31),
            paidUntil = LocalDate.of(2026, 1, 31),
            billingAnchorDay = 31,
            amountMinor = 220_000L,
            currency = CurrencyCode.RUB,
        )
        repository.save(sub)
        fakeScheduler.scheduledCalls.clear()

        val firstReceipt = repository.renew(sub.id)
        assertNotNull(firstReceipt)
        firstReceipt!!

        assertEquals(LocalDate.of(2025, 12, 31), firstReceipt.previousCycleStart)
        assertEquals(LocalDate.of(2026, 1, 31), firstReceipt.previousPaidUntil)
        assertEquals(LocalDate.of(2026, 2, 28), firstReceipt.newPaidUntil)

        val afterFirst = repository.getById(sub.id)!!
        assertEquals(LocalDate.of(2026, 1, 31), afterFirst.cycleStartDate)
        assertEquals(LocalDate.of(2026, 2, 28), afterFirst.paidUntil)
        assertEquals(31, afterFirst.billingAnchorDay)

        val payments = repository.observePayments(sub.id).first()
        assertEquals(1, payments.size)
        assertEquals(firstReceipt.paymentEventId, payments[0].id)
        assertEquals(220_000L, payments[0].amountMinor)
        assertEquals(CurrencyCode.RUB, payments[0].currency)
        assertEquals(LocalDate.of(2026, 1, 31), payments[0].periodStart)
        assertEquals(LocalDate.of(2026, 2, 28), payments[0].periodEnd)

        assertEquals(1, fakeScheduler.scheduledCalls.size)
        assertEquals(LocalDate.of(2026, 2, 28), fakeScheduler.scheduledCalls[0].subscription.paidUntil)

        // Second renewal should snap back to day 31 in March because anchorDay == 31 was preserved
        nowInstant = Instant.parse("2026-02-28T12:00:00Z")
        val secondReceipt = repository.renew(sub.id)!!
        assertEquals(LocalDate.of(2026, 3, 31), secondReceipt.newPaidUntil)
        assertEquals(31, repository.getById(sub.id)!!.billingAnchorDay)
        assertEquals(2, repository.observePayments(sub.id).first().size)
    }

    @Test
    fun renew_returnsNullForUnknownSubscription() = runTest {
        assertNull(repository.renew("missing-id"))
        assertTrue(fakeScheduler.scheduledCalls.isEmpty())
    }

    @Test
    fun renew_concurrentCallsAreSerializedAtomicallyWithoutDuplicatePeriods() = runBlocking {
        nowInstant = Instant.parse("2026-01-31T12:00:00Z")
        val sub = sampleSubscription(
            id = "sub-concurrent",
            cycleStartDate = LocalDate.of(2025, 12, 31),
            paidUntil = LocalDate.of(2026, 1, 31),
            billingAnchorDay = 31,
        )
        repository.save(sub)

        val receipts = listOf(
            async(Dispatchers.IO) { repository.renew(sub.id) },
            async(Dispatchers.IO) { repository.renew(sub.id) },
        ).awaitAll().filterNotNull()

        assertEquals(2, receipts.size)
        val payments = repository.observePayments(sub.id).first()
        assertEquals(2, payments.size)

        val periods = payments.map { it.periodStart to it.periodEnd }.toSet()
        assertEquals(
            setOf(
                LocalDate.of(2026, 1, 31) to LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 2, 28) to LocalDate.of(2026, 3, 31),
            ),
            periods,
        )
        assertEquals(LocalDate.of(2026, 3, 31), repository.getById(sub.id)!!.paidUntil)
    }

    @Test
    fun undoRenewal_revertsDatesDeletesPaymentReschedulesAndIsIdempotent() = runTest {
        nowInstant = Instant.parse("2026-01-31T12:00:00Z")
        val sub = sampleSubscription(
            id = "sub-undo",
            cycleStartDate = LocalDate.of(2025, 12, 31),
            paidUntil = LocalDate.of(2026, 1, 31),
            billingAnchorDay = 31,
        )
        repository.save(sub)
        val receipt = repository.renew(sub.id)!!
        fakeScheduler.scheduledCalls.clear()

        val firstUndo = repository.undoRenewal(receipt)
        assertTrue(firstUndo)

        val restored = repository.getById(sub.id)!!
        assertEquals(LocalDate.of(2025, 12, 31), restored.cycleStartDate)
        assertEquals(LocalDate.of(2026, 1, 31), restored.paidUntil)
        assertEquals(31, restored.billingAnchorDay)
        assertTrue(repository.observePayments(sub.id).first().isEmpty())
        assertEquals(1, fakeScheduler.scheduledCalls.size)
        assertEquals(LocalDate.of(2026, 1, 31), fakeScheduler.scheduledCalls[0].subscription.paidUntil)

        // Modify subscription dates after undo to ensure a repeated undo does NOT corrupt them
        val manuallyEdited = restored.copy(paidUntil = LocalDate.of(2026, 4, 15))
        repository.save(manuallyEdited)
        fakeScheduler.scheduledCalls.clear()

        val secondUndo = repository.undoRenewal(receipt)
        assertFalse(secondUndo)
        assertEquals(LocalDate.of(2026, 4, 15), repository.getById(sub.id)!!.paidUntil)
        assertTrue(fakeScheduler.scheduledCalls.isEmpty())
    }

    @Test
    fun manualPaidUntilEditViaSave_updatesBillingAnchorDayAndPreservesPaymentHistory() = runTest {
        nowInstant = Instant.parse("2026-01-31T12:00:00Z")
        val sub = sampleSubscription(
            id = "sub-edit",
            cycleStartDate = LocalDate.of(2025, 12, 31),
            paidUntil = LocalDate.of(2026, 1, 31),
            billingAnchorDay = 31,
        )
        repository.save(sub)
        val receipt = repository.renew(sub.id)!!

        val current = repository.getById(sub.id)!!
        val edited = current.copy(paidUntil = LocalDate.of(2026, 3, 12))
        val saveResult = repository.save(edited)

        assertEquals(12, saveResult.subscription.billingAnchorDay)
        val reloaded = repository.getById(sub.id)!!
        assertEquals(LocalDate.of(2026, 3, 12), reloaded.paidUntil)
        assertEquals(12, reloaded.billingAnchorDay)

        val payments = repository.observePayments(sub.id).first()
        assertEquals(1, payments.size)
        assertEquals(receipt.paymentEventId, payments[0].id)
    }

    private fun sampleSubscription(
        id: String,
        name: String = "Claude",
        planName: String = "Pro",
        amountMinor: Long = 220_000L,
        currency: CurrencyCode = CurrencyCode.RUB,
        billingPeriod: BillingPeriod = BillingPeriod.MONTHLY,
        cycleStartDate: LocalDate = LocalDate.of(2026, 1, 10),
        paidUntil: LocalDate = LocalDate.of(2026, 2, 10),
        billingAnchorDay: Int = paidUntil.dayOfMonth,
    ) = Subscription(
        id = id,
        preset = ServicePreset.CLAUDE,
        name = name,
        planName = planName,
        amountMinor = amountMinor,
        currency = currency,
        billingPeriod = billingPeriod,
        cycleStartDate = cycleStartDate,
        paidUntil = paidUntil,
        billingAnchorDay = billingAnchorDay,
        recipientNote = "Self",
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = true,
        createdAtEpochMillis = 1_700_000_000_000L,
    )

    private class FakeSettingsRepository(
        initial: AppSettings,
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
        override suspend fun markNotificationPermissionRequested() {
            state.value = state.value.copy(notificationPermissionRequested = true)
        }
    }

    private data class ScheduledCall(
        val subscription: Subscription,
        val hour: Int,
        val minute: Int,
    )

    private class FakeReminderScheduler : ReminderScheduler {
        val scheduledCalls: MutableList<ScheduledCall> =
            java.util.Collections.synchronizedList(mutableListOf())
        val cancelledIds: MutableList<String> =
            java.util.Collections.synchronizedList(mutableListOf())

        override fun schedule(subscription: Subscription, hour: Int, minute: Int) {
            scheduledCalls += ScheduledCall(subscription, hour, minute)
        }

        override fun cancel(subscriptionId: String) {
            cancelledIds += subscriptionId
        }

        override suspend fun rescheduleAll(subscriptions: List<Subscription>, hour: Int, minute: Int) {
            subscriptions.forEach { schedule(it, hour, minute) }
        }
    }
}
