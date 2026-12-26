package ru.subtrack.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import ru.subtrack.app.R
import ru.subtrack.app.model.DeepLinks
import ru.subtrack.app.model.Formatting
import ru.subtrack.app.model.Subscription
import java.time.LocalDate

object SubscriptionNotifications {
    const val CHANNEL_ID = "subscription_reminders"
    const val CHANNEL_NAME = "Напоминания об оплате"
    const val TEST_NOTIFICATION_ID = 900_001

    fun notificationIdFor(subscriptionId: String): Int {
        val hash = subscriptionId.hashCode()
        return if (hash == TEST_NOTIFICATION_ID) hash + 1 else hash
    }

    fun formatTitle(subscriptionName: String, offsetDays: Int): String = when (offsetDays) {
        ReminderPlanner.OFFSET_3_DAYS -> "Через 3 дня оплата $subscriptionName"
        ReminderPlanner.OFFSET_1_DAY -> "Завтра оплата $subscriptionName"
        ReminderPlanner.OFFSET_DUE_DATE -> "Сегодня оплата $subscriptionName"
        else -> "Скоро оплата $subscriptionName"
    }

    fun formatBody(subscription: Subscription, currentYear: Int): String {
        val money = Formatting.formatMoney(subscription.amountMinor, subscription.currency)
        val date = Formatting.formatShortDate(subscription.paidUntil, currentYear)
        val note = subscription.recipientNote.trim()
        return if (note.isNotEmpty()) {
            "$money · до $date · $note"
        } else {
            "$money · до $date"
        }
    }
}

interface SubscriptionNotificationDisplayer {
    fun createChannels()
    fun showReminder(subscription: Subscription, offsetDays: Int): Boolean
    fun showTestNotification(): Boolean
    fun cancel(subscriptionId: String)
    fun hasPermission(): Boolean
}

class AndroidSubscriptionNotificationDisplayer(
    context: Context,
    private val currentYear: () -> Int = { LocalDate.now().year },
) : SubscriptionNotificationDisplayer {

    private val appContext: Context = context.applicationContext

    override fun createChannels() {
        val channel = NotificationChannel(
            SubscriptionNotifications.CHANNEL_ID,
            SubscriptionNotifications.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        appContext.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    override fun hasPermission(): Boolean {
        val notificationsEnabled = NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        if (!notificationsEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    override fun showReminder(subscription: Subscription, offsetDays: Int): Boolean {
        if (!hasPermission()) return false
        createChannels()

        val notificationId = SubscriptionNotifications.notificationIdFor(subscription.id)
        val intent = Intent(
            Intent.ACTION_VIEW,
            DeepLinks.subscriptionUri(subscription.id).toUri(),
        )
            .setPackage(appContext.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        val contentIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(appContext, SubscriptionNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_subtrack)
            .setContentTitle(SubscriptionNotifications.formatTitle(subscription.name, offsetDays))
            .setContentText(SubscriptionNotifications.formatBody(subscription, currentYear()))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    override fun showTestNotification(): Boolean {
        if (!hasPermission()) return false
        createChannels()

        val notification = NotificationCompat.Builder(appContext, SubscriptionNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_subtrack)
            .setContentTitle("Тестовое уведомление")
            .setContentText("Напоминания об оплате работают")
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return try {
            NotificationManagerCompat.from(appContext)
                .notify(SubscriptionNotifications.TEST_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancel(subscriptionId: String) {
        NotificationManagerCompat.from(appContext)
            .cancel(SubscriptionNotifications.notificationIdFor(subscriptionId))
    }
}
