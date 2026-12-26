package ru.subtrack.app.intents

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemIntentsTest {

    private lateinit var baseContext: Context

    @Before
    fun setUp() {
        baseContext = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun calendarInsertIntent_fillsAllFieldsForMonthlySubscriptionWithPlanAndRecipient() {
        val zone = ZoneId.of("Europe/Moscow")
        val sub = sampleSubscription(
            name = "Claude",
            planName = "Pro",
            amountMinor = 220_000L,
            currency = CurrencyCode.RUB,
            billingPeriod = BillingPeriod.MONTHLY,
            paidUntil = LocalDate.of(2026, 12, 28),
            recipientNote = "Егор · СБП",
        )

        val intent = SystemIntents.calendarInsertIntent(
            subscription = sub,
            reminderHour = 10,
            reminderMinute = 30,
            zoneId = zone,
        )

        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
        assertEquals(
            "Оплатить Claude Pro — 2\u00A0200 ₽",
            intent.getStringExtra(CalendarContract.Events.TITLE),
        )
        assertEquals(
            "Кому переводить: Егор · СБП\nНапоминание из SubTrack.",
            intent.getStringExtra(CalendarContract.Events.DESCRIPTION),
        )

        val expectedBegin = LocalDate.of(2026, 12, 28)
            .atTime(10, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        val expectedEnd = expectedBegin + TimeUnit.MINUTES.toMillis(30)

        assertEquals(expectedBegin, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1L))
        assertEquals(expectedEnd, intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1L))
        assertEquals("Europe/Moscow", intent.getStringExtra(CalendarContract.Events.EVENT_TIMEZONE))
        assertEquals("FREQ=MONTHLY", intent.getStringExtra(CalendarContract.Events.RRULE))
    }

    @Test
    fun calendarInsertIntent_omitsPlanAndRecipientWhenBlankAndUsesYearlyRrule() {
        val zone = ZoneId.of("UTC")
        val sub = sampleSubscription(
            name = "Cursor",
            planName = "   ",
            amountMinor = 200_000L,
            currency = CurrencyCode.RUB,
            billingPeriod = BillingPeriod.YEARLY,
            paidUntil = LocalDate.of(2027, 1, 15),
            recipientNote = "   ",
        )

        val intent = SystemIntents.calendarInsertIntent(
            subscription = sub,
            reminderHour = 9,
            reminderMinute = 0,
            zoneId = zone,
        )

        assertEquals(
            "Оплатить Cursor — 2\u00A0000 ₽",
            intent.getStringExtra(CalendarContract.Events.TITLE),
        )
        assertEquals(
            "Напоминание из SubTrack.",
            intent.getStringExtra(CalendarContract.Events.DESCRIPTION),
        )
        assertEquals("UTC", intent.getStringExtra(CalendarContract.Events.EVENT_TIMEZONE))
        assertEquals("FREQ=YEARLY", intent.getStringExtra(CalendarContract.Events.RRULE))
    }

    @Test
    fun calendarInsertIntent_avoidsDuplicatingPlanNameWhenNameAlreadyEndsWithPlan() {
        val sub = sampleSubscription(
            name = "Claude Pro",
            planName = "Pro",
            amountMinor = 220_000L,
            currency = CurrencyCode.RUB,
            billingPeriod = BillingPeriod.MONTHLY,
            paidUntil = LocalDate.of(2026, 12, 28),
            recipientNote = "",
        )

        val intent = SystemIntents.calendarInsertIntent(
            subscription = sub,
            reminderHour = 10,
            reminderMinute = 0,
            zoneId = ZoneId.of("UTC"),
        )

        assertEquals(
            "Оплатить Claude Pro — 2\u00A0200 ₽",
            intent.getStringExtra(CalendarContract.Events.TITLE),
        )
    }

    @Test
    fun addToCalendar_launchesGoogleCalendarPackageFirstWhenAvailable() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
        }
        val sub = sampleSubscription(paidUntil = LocalDate.of(2026, 12, 28))

        val launched = SystemIntents.addToCalendar(
            context = context,
            subscription = sub,
            reminderHour = 10,
            reminderMinute = 0,
            zoneId = ZoneId.of("UTC"),
        )

        assertTrue(launched)
        assertEquals(1, started.size)
        assertEquals(SystemIntents.GOOGLE_CALENDAR_PACKAGE, started[0].`package`)
        assertEquals(Intent.ACTION_INSERT, started[0].action)
        assertEquals(CalendarContract.Events.CONTENT_URI, started[0].data)
    }

    @Test
    fun addToCalendar_fallsBackToSystemCalendarWhenGoogleCalendarMissing() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
            if (intent.`package` == SystemIntents.GOOGLE_CALENDAR_PACKAGE) {
                throw ActivityNotFoundException("Google Calendar not installed")
            }
        }
        val sub = sampleSubscription(paidUntil = LocalDate.of(2026, 12, 28))

        val launched = SystemIntents.addToCalendar(
            context = context,
            subscription = sub,
            reminderHour = 10,
            reminderMinute = 0,
            zoneId = ZoneId.of("UTC"),
        )

        assertTrue(launched)
        assertEquals(2, started.size)
        assertEquals(SystemIntents.GOOGLE_CALENDAR_PACKAGE, started[0].`package`)
        assertNull(started[1].`package`)
        assertEquals(Intent.ACTION_INSERT, started[1].action)
        assertEquals(CalendarContract.Events.CONTENT_URI, started[1].data)
    }

    @Test
    fun addToCalendar_returnsFalseWithoutThrowingWhenNoCalendarAppExists() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
            throw ActivityNotFoundException("No calendar app")
        }
        val sub = sampleSubscription(paidUntil = LocalDate.of(2026, 12, 28))

        val launched = SystemIntents.addToCalendar(
            context = context,
            subscription = sub,
            reminderHour = 10,
            reminderMinute = 0,
            zoneId = ZoneId.of("UTC"),
        )

        assertFalse(launched)
        assertEquals(2, started.size)
        assertEquals(SystemIntents.GOOGLE_CALENDAR_PACKAGE, started[0].`package`)
        assertNull(started[1].`package`)
    }

    @Test
    fun openNotificationSettings_launchesAppNotificationSettingsWithPackageExtra() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
        }

        val launched = SystemIntents.openNotificationSettings(context)

        assertTrue(launched)
        assertEquals(1, started.size)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started[0].action)
        assertEquals(baseContext.packageName, started[0].getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun openNotificationSettings_fallsBackToAppDetailsSettingsWhenNotificationSettingsUnavailable() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
            if (intent.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                throw ActivityNotFoundException("No notification settings")
            }
        }

        val launched = SystemIntents.openNotificationSettings(context)

        assertTrue(launched)
        assertEquals(2, started.size)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started[0].action)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started[1].action)
        assertEquals("package:${baseContext.packageName}", started[1].dataString)
    }

    @Test
    fun openNotificationSettings_returnsFalseWhenBothSettingsIntentsFail() {
        val context = FakeLauncherContext(baseContext) {
            throw ActivityNotFoundException("No settings app")
        }

        assertFalse(SystemIntents.openNotificationSettings(context))
    }

    @Test
    fun androidExternalAppLauncher_delegatesToSystemIntents() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
        }
        val launcher: ExternalAppLauncher = AndroidExternalAppLauncher(context)
        val sub = sampleSubscription(paidUntil = LocalDate.of(2026, 12, 28))

        assertTrue(launcher.addToCalendar(sub, reminderHour = 10, reminderMinute = 0))
        assertTrue(launcher.openNotificationSettings())

        assertEquals(2, started.size)
        assertEquals(Intent.ACTION_INSERT, started[0].action)
        assertEquals(SystemIntents.GOOGLE_CALENDAR_PACKAGE, started[0].`package`)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started[1].action)
    }

    @Test
    fun androidExternalAppLauncher_evaluatesZoneIdDynamicallyPerCall() {
        val started = mutableListOf<Intent>()
        val context = FakeLauncherContext(baseContext) { intent ->
            started += Intent(intent)
        }
        var currentZone = ZoneId.of("UTC")
        val launcher: ExternalAppLauncher = AndroidExternalAppLauncher(
            context = context,
            zoneId = { currentZone },
        )
        val sub = sampleSubscription(paidUntil = LocalDate.of(2026, 12, 28))

        assertTrue(launcher.addToCalendar(sub, reminderHour = 10, reminderMinute = 0))
        currentZone = ZoneId.of("Europe/Moscow")
        assertTrue(launcher.addToCalendar(sub, reminderHour = 10, reminderMinute = 0))

        assertEquals(2, started.size)
        assertEquals("UTC", started[0].getStringExtra(CalendarContract.Events.EVENT_TIMEZONE))
        assertEquals("Europe/Moscow", started[1].getStringExtra(CalendarContract.Events.EVENT_TIMEZONE))
    }

    private fun sampleSubscription(
        id: String = "sub-1",
        name: String = "Claude",
        planName: String = "Pro",
        amountMinor: Long = 220_000L,
        currency: CurrencyCode = CurrencyCode.RUB,
        billingPeriod: BillingPeriod = BillingPeriod.MONTHLY,
        paidUntil: LocalDate,
        recipientNote: String = "Егор · СБП",
    ) = Subscription(
        id = id,
        preset = ServicePreset.CLAUDE,
        name = name,
        planName = planName,
        amountMinor = amountMinor,
        currency = currency,
        billingPeriod = billingPeriod,
        cycleStartDate = paidUntil.minusMonths(1),
        paidUntil = paidUntil,
        billingAnchorDay = paidUntil.dayOfMonth,
        recipientNote = recipientNote,
        remind3Days = true,
        remind1Day = true,
        remindOnDueDate = true,
        createdAtEpochMillis = 1_700_000_000_000L,
    )

    private class FakeLauncherContext(
        base: Context,
        private val onStartActivity: (Intent) -> Unit,
    ) : ContextWrapper(base) {
        override fun startActivity(intent: Intent) {
            onStartActivity(intent)
        }
    }
}
