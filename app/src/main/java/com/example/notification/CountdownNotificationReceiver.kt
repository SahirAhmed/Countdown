package com.example.notification

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CountdownCalculator
import com.example.widget.WidgetSnapshotStore

class CountdownNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val events = WidgetSnapshotStore.loadEventsSnapshot(context)
                CountdownNotificationScheduler.syncAllReminders(context, events)
            }

            CountdownNotificationScheduler.ACTION_EVENT_REMINDER -> {
                val eventId = intent.getStringExtra(CountdownNotificationScheduler.EXTRA_EVENT_ID)
                    ?: return
                val title = intent.getStringExtra(CountdownNotificationScheduler.EXTRA_EVENT_TITLE)
                    ?: context.getString(R.string.app_name)
                val offsetMinutes = intent.getLongExtra(
                    CountdownNotificationScheduler.EXTRA_REMINDER_OFFSET,
                    0L
                )
                val targetMillis = intent.getLongExtra(
                    CountdownNotificationScheduler.EXTRA_TARGET_MILLIS,
                    System.currentTimeMillis()
                )

                showNotification(
                    context = context,
                    eventId = eventId,
                    title = title,
                    offsetMinutes = offsetMinutes,
                    targetMillis = targetMillis
                )

                // Re-schedule next occurrence if this is a recurring event
                val savedEvents = WidgetSnapshotStore.loadEventsSnapshot(context)
                val matching = savedEvents.firstOrNull { it.id == eventId }
                if (matching != null) {
                    CountdownNotificationScheduler.scheduleForEvent(
                        context = context,
                        event = matching,
                        nowMillis = System.currentTimeMillis() + 5_000L
                    )
                }
            }
        }
    }

    private fun showNotification(
        context: Context,
        eventId: String,
        title: String,
        offsetMinutes: Long,
        targetMillis: Long
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        CountdownNotificationScheduler.ensureNotificationChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_EVENT_ID, eventId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            eventId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (offsetMinutes <= 0L) {
            "Happening now · ${CountdownCalculator.formatDateTime(targetMillis)}"
        } else {
            val lead = CountdownNotificationScheduler.formatOffsetDescription(offsetMinutes)
            "$lead · ${CountdownCalculator.formatDateTime(targetMillis)}"
        }

        val notification = NotificationCompat.Builder(context, CountdownNotificationScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_countdown_logo)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(eventId.hashCode(), notification)
    }
}
