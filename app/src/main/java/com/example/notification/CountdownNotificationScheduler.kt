package com.example.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.data.RecurrenceType

object CountdownNotificationScheduler {
    const val CHANNEL_ID = "countdown_reminders"
    const val ACTION_EVENT_REMINDER = "com.example.ACTION_EVENT_REMINDER"
    const val EXTRA_EVENT_ID = "extra_notif_event_id"
    const val EXTRA_EVENT_TITLE = "extra_notif_event_title"
    const val EXTRA_REMINDER_OFFSET = "extra_notif_reminder_offset"
    const val EXTRA_TARGET_MILLIS = "extra_notif_target_millis"

    private const val PREFS_NAME = "countdown_scheduled_alarms"
    private const val KEY_ACTIVE_IDS = "active_alarm_event_ids"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Countdown Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Scheduled reminders for your upcoming countdown events."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun syncAllReminders(context: Context, events: List<CountdownEvent>) {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previouslyScheduled = prefs.getStringSet(KEY_ACTIVE_IDS, emptySet()) ?: emptySet()
        val nowMillis = System.currentTimeMillis()
        val newlyScheduled = mutableSetOf<String>()

        events.forEach { event ->
            val offset = event.reminderOffsetMinutes
            if (event.id.isNotBlank() && offset != null && offset >= 0L) {
                val scheduled = scheduleForEvent(appContext, event, nowMillis)
                if (scheduled) {
                    newlyScheduled.add(event.id)
                } else {
                    cancelForEventId(appContext, event.id)
                }
            } else if (event.id.isNotBlank()) {
                cancelForEventId(appContext, event.id)
            }
        }

        // Cancel alarms for deleted or disabled events
        previouslyScheduled.forEach { oldId ->
            if (oldId !in newlyScheduled) {
                cancelForEventId(appContext, oldId)
            }
        }

        prefs.edit().putStringSet(KEY_ACTIVE_IDS, newlyScheduled).apply()
    }

    fun cancelAllReminders(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet(KEY_ACTIVE_IDS, emptySet()) ?: emptySet()
        ids.forEach { cancelForEventId(appContext, it) }
        prefs.edit().remove(KEY_ACTIVE_IDS).apply()
    }

    fun scheduleForEvent(
        context: Context,
        event: CountdownEvent,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val offsetMinutes = event.reminderOffsetMinutes ?: return false
        if (offsetMinutes < 0L || event.id.isBlank()) return false

        val offsetMillis = offsetMinutes * 60_000L
        var targetMillis = CountdownCalculator.computeEffectiveTargetMillis(
            anchorMillis = event.targetEpochMillis,
            recurrence = event.recurrenceType,
            nowMillis = nowMillis
        )
        var triggerAtMillis = targetMillis - offsetMillis

        // If trigger time for the current occurrence already passed:
        // - For recurring events, pick the next occurrence whose reminder is in the future
        // - For non-recurring events, do not fire stale past reminders
        if (triggerAtMillis <= nowMillis + 2_000L) {
            if (event.recurrenceType != RecurrenceType.NONE) {
                val upcoming = CountdownCalculator.nextOccurrences(event, nowMillis, count = 4)
                val nextTarget = upcoming.firstOrNull { (it - offsetMillis) > nowMillis + 2_000L }
                    ?: return false
                targetMillis = nextTarget
                triggerAtMillis = nextTarget - offsetMillis
            } else {
                return false
            }
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(
            context = context,
            eventId = event.id,
            title = event.title,
            offsetMinutes = offsetMinutes,
            targetMillis = targetMillis
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
        return true
    }

    fun cancelForEventId(context: Context, eventId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, CountdownNotificationReceiver::class.java).apply {
            action = ACTION_EVENT_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            eventId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun buildPendingIntent(
        context: Context,
        eventId: String,
        title: String,
        offsetMinutes: Long,
        targetMillis: Long
    ): PendingIntent {
        val intent = Intent(context, CountdownNotificationReceiver::class.java).apply {
            action = ACTION_EVENT_REMINDER
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_EVENT_TITLE, title)
            putExtra(EXTRA_REMINDER_OFFSET, offsetMinutes)
            putExtra(EXTRA_TARGET_MILLIS, targetMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            eventId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun formatOffsetDescription(offsetMinutes: Long): String {
        if (offsetMinutes <= 0L) return "At event time"
        val days = offsetMinutes / 1440L
        val remAfterDays = offsetMinutes % 1440L
        val hours = remAfterDays / 60L
        val mins = remAfterDays % 60L

        return when {
            days > 0L && hours == 0L && mins == 0L ->
                if (days == 1L) "1 day before" else "$days days before"
            hours > 0L && days == 0L && mins == 0L ->
                if (hours == 1L) "1 hour before" else "$hours hours before"
            days == 0L && hours == 0L ->
                if (mins == 1L) "1 minute before" else "$mins minutes before"
            else -> {
                val parts = mutableListOf<String>()
                if (days > 0L) parts.add("${days}d")
                if (hours > 0L) parts.add("${hours}h")
                if (mins > 0L) parts.add("${mins}m")
                "${parts.joinToString(" ")} before"
            }
        }
    }
}
