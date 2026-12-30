package com.meetingalert.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meetingalert.app.MainActivity
import com.meetingalert.app.R
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.MentionEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun createChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .build()

        val criticalChannel = NotificationChannel(
            CHANNEL_CRITICAL,
            context.getString(R.string.channel_alerts_critical_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alerts_critical_desc)
            enableVibration(true)
            setSound(alarmSound, audioAttributes)
        }

        val standardChannel = NotificationChannel(
            CHANNEL_STANDARD,
            context.getString(R.string.channel_alerts_standard_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_alerts_standard_desc)
        }

        val syncChannel = NotificationChannel(
            CHANNEL_SYNC,
            context.getString(R.string.channel_sync_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_sync_desc)
        }

        manager.createNotificationChannels(listOf(criticalChannel, standardChannel, syncChannel))
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showMentionAlert(event: MentionEvent, settings: AlertSettings, attempt: Int = 1) {
        if (!hasNotificationPermission()) return
        if (isInQuietHours(settings) && event.priority != AlertPriority.CRITICAL) return

        val channelId = if (event.priority == AlertPriority.CRITICAL || event.priority == AlertPriority.HIGH) {
            CHANNEL_CRITICAL
        } else {
            CHANNEL_STANDARD
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EVENT_ID, event.eventId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            event.eventId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackIntent = actionPendingIntent(event.eventId, ACTION_ACKNOWLEDGE, 1)
        val snoozeIntent = actionPendingIntent(event.eventId, ACTION_SNOOZE, 2)
        val dismissIntent = actionPendingIntent(event.eventId, ACTION_DISMISS, 3)

        val prefix = if (attempt > 1) "[Reminder #$attempt] " else ""
        val title = "$prefix${event.priority.name}: \"${event.matchedKeyword}\" mentioned"
        val body = event.captionContext?.takeIf { it.isNotBlank() }
            ?: "Category: ${event.category.name.replace('_', ' ')} • Confidence ${event.confidenceScore}%"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(false)
            .setOngoing(event.priority == AlertPriority.CRITICAL)
            .setPriority(
                if (event.priority == AlertPriority.CRITICAL || event.priority == AlertPriority.HIGH) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .addAction(0, "Acknowledge", ackIntent)
            .addAction(0, "Snooze 2m", snoozeIntent)
            .addAction(0, "Dismiss", dismissIntent)

        if (!settings.soundEnabled) {
            builder.setSilent(true)
        }
        if (!settings.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0L))
        }

        notifySafely(event.eventId.hashCode(), builder.build())
    }

    fun showTestNotification() {
        if (!hasNotificationPermission()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_CRITICAL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Meeting Alert Test Notification")
            .setContentText("Smart alert channel is active and ready.")
            .setAutoCancel(true)
            .build()
        notifySafely(TEST_NOTIFICATION_ID, notification)
    }

    private fun notifySafely(id: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun cancelAlertNotification(eventId: String) {
        NotificationManagerCompat.from(context).cancel(eventId.hashCode())
    }

    private fun actionPendingIntent(eventId: String, action: String, salt: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_EVENT_ID, eventId)
        }
        return PendingIntent.getBroadcast(
            context,
            eventId.hashCode() + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun isInQuietHours(settings: AlertSettings): Boolean {
        if (!settings.quietHoursEnabled) return false
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = settings.quietHoursStartMinutes
        val end = settings.quietHoursEndMinutes
        return if (start <= end) {
            nowMinutes in start..end
        } else {
            nowMinutes >= start || nowMinutes <= end
        }
    }

    companion object {
        const val CHANNEL_CRITICAL = "meeting_alert_critical"
        const val CHANNEL_STANDARD = "meeting_alert_standard"
        const val CHANNEL_SYNC = "meeting_alert_sync"
        const val EXTRA_EVENT_ID = "extra_event_id"
        const val ACTION_ACKNOWLEDGE = "com.meetingalert.app.ACTION_ACKNOWLEDGE"
        const val ACTION_SNOOZE = "com.meetingalert.app.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.meetingalert.app.ACTION_DISMISS"
        private const val TEST_NOTIFICATION_ID = 9001
    }
}
