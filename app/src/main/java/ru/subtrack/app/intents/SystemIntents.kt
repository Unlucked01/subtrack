package ru.subtrack.app.intents

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.Subscription
import java.time.Duration
import java.time.ZoneId

interface ExternalAppLauncher {
    fun addToCalendar(
        subscription: Subscription,
        reminderHour: Int,
        reminderMinute: Int,
    ): Boolean

    fun openNotificationSettings(): Boolean
}

class AndroidExternalAppLauncher(
    private val context: Context,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : ExternalAppLauncher {

    override fun addToCalendar(
        subscription: Subscription,
        reminderHour: Int,
        reminderMinute: Int,
    ): Boolean = SystemIntents.addToCalendar(
        context = context,
        subscription = subscription,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        zoneId = zoneId(),
    )

    override fun openNotificationSettings(): Boolean =
        SystemIntents.openNotificationSettings(context)
}

object SystemIntents {

    const val GOOGLE_CALENDAR_PACKAGE: String = "com.google.android.calendar"

    private val EVENT_DURATION_MILLIS: Long = Duration.ofMinutes(30).toMillis()

    fun calendarInsertIntent(
        subscription: Subscription,
        reminderHour: Int,
        reminderMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Intent {
        val beginMillis = subscription.paidUntil
            .atTime(reminderHour, reminderMinute)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val endMillis = beginMillis + EVENT_DURATION_MILLIS

        val title = formatCalendarTitle(subscription)
        val description = formatCalendarDescription(subscription)

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.EVENT_TIMEZONE, zoneId.id)
            putExtra(CalendarContract.Events.RRULE, "FREQ=${subscription.billingPeriod.rruleFreq}")
        }
    }

    fun addToCalendar(
        context: Context,
        subscription: Subscription,
        reminderHour: Int,
        reminderMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val baseIntent = calendarInsertIntent(
            subscription = subscription,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            zoneId = zoneId,
        )
        if (!isActivityContext(context)) {
            baseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val googleCalendarIntent = Intent(baseIntent).setPackage(GOOGLE_CALENDAR_PACKAGE)
        if (tryStartActivity(context, googleCalendarIntent)) {
            return true
        }

        val fallbackIntent = Intent(baseIntent).setPackage(null)
        return tryStartActivity(context, fallbackIntent)
    }

    fun openNotificationSettings(context: Context): Boolean {
        val notificationSettingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            if (!isActivityContext(context)) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (tryStartActivity(context, notificationSettingsIntent)) {
            return true
        }

        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            if (!isActivityContext(context)) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return tryStartActivity(context, appDetailsIntent)
    }

    private fun formatCalendarTitle(subscription: Subscription): String {
        val trimmedName = subscription.name.trim()
        val trimmedPlan = subscription.planName.trim()
        val displayName = if (
            trimmedPlan.isBlank() ||
            trimmedName.equals(trimmedPlan, ignoreCase = true) ||
            trimmedName.endsWith(" $trimmedPlan", ignoreCase = true)
        ) {
            trimmedName
        } else {
            "$trimmedName $trimmedPlan"
        }
        val amount = Formatting.formatMoney(subscription.amountMinor, subscription.currency)
        return "Оплатить $displayName — $amount"
    }

    private fun formatCalendarDescription(subscription: Subscription): String {
        val trimmedRecipient = subscription.recipientNote.trim()
        return if (trimmedRecipient.isNotEmpty()) {
            "Кому переводить: $trimmedRecipient\nНапоминание из SubTrack."
        } else {
            "Напоминание из SubTrack."
        }
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean =
        try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

    private fun isActivityContext(context: Context): Boolean {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return true
            current = current.baseContext
        }
        return current is Activity
    }
}
