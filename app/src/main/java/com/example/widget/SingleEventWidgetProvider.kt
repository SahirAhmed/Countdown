package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.CountdownCalculator
import java.util.concurrent.atomic.AtomicInteger

class SingleEventWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val optionEventId = newOptions.getString(EXTRA_PIN_EVENT_ID)
        if (!optionEventId.isNullOrBlank() &&
            WidgetSnapshotStore.getBoundEventId(context, appWidgetId).isNullOrBlank()
        ) {
            WidgetSnapshotStore.bindSingleWidgetToEvent(context, appWidgetId, optionEventId)
            WidgetSnapshotStore.clearPendingPinIfMatching(context, optionEventId)
        }
        updateSingleWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        WidgetSnapshotStore.migrateSingleWidgetBindings(context, oldWidgetIds, newWidgetIds)
        val manager = AppWidgetManager.getInstance(context)
        for (newId in newWidgetIds) {
            updateSingleWidget(context, manager, newId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            WidgetSnapshotStore.removeSingleWidgetBinding(context, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PINNED_EVENT_CALLBACK -> {
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val eventId = intent.getStringExtra(EXTRA_PIN_EVENT_ID)
                if (!eventId.isNullOrBlank()) {
                    val manager = AppWidgetManager.getInstance(context)
                    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        WidgetSnapshotStore.bindSingleWidgetToEvent(context, appWidgetId, eventId)
                        WidgetSnapshotStore.clearPendingPinIfMatching(context, eventId)
                        updateSingleWidget(context, manager, appWidgetId)
                    } else {
                        val resolvedWidgetId = WidgetSnapshotStore.bindNewlyPinnedWidgetIfNeeded(
                            context = context,
                            eventId = eventId
                        )
                        if (resolvedWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            updateSingleWidget(context, manager, resolvedWidgetId)
                        }
                    }
                }
            }
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, SingleEventWidgetProvider::class.java)
                )
                if (ids.isNotEmpty()) {
                    onUpdate(context, manager, ids)
                }
            }
        }
    }

    companion object {
        const val ACTION_PINNED_EVENT_CALLBACK = "com.example.widget.ACTION_PINNED_EVENT_CALLBACK"
        const val EXTRA_PIN_EVENT_ID = "extra_pin_event_id"
        private val pinRequestCounter = AtomicInteger(1)

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_single_event)
            val boundEventId = WidgetSnapshotStore.getBoundEventId(context, appWidgetId)
                ?: WidgetSnapshotStore.consumePendingPinForNewWidget(context, appWidgetId)
            val event = WidgetSnapshotStore.getEventById(context, boundEventId)

            if (event != null) {
                val resolved = CountdownCalculator.resolve(event, System.currentTimeMillis())
                views.setImageViewResource(R.id.widget_single_icon, event.iconOption.drawableRes)
                views.setTextViewText(R.id.widget_single_days, resolved.compactTileDaysNumber)
                views.setTextColor(
                    R.id.widget_single_days,
                    com.example.ui.theme.countdownStatusColorInt(resolved, onDarkSurface = true)
                )
                views.setTextViewText(R.id.widget_single_unit, resolved.compactTileUnitLabel)
                views.setTextViewText(R.id.widget_single_title, event.title)

                val clickIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    data = Uri.parse("countdown://widget/single/$appWidgetId/${event.id}")
                    putExtra(MainActivity.EXTRA_EVENT_ID, event.id)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId + 20_000,
                    clickIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_single_root, pendingIntent)
            } else {
                val hasAnyEvents = WidgetSnapshotStore.loadEventsSnapshot(context).isNotEmpty()
                views.setImageViewResource(R.id.widget_single_icon, R.drawable.ic_event_calendar)
                views.setTextViewText(R.id.widget_single_days, "--")
                views.setTextColor(R.id.widget_single_days, 0xFFD4D4D4.toInt())

                if (hasAnyEvents) {
                    views.setTextViewText(
                        R.id.widget_single_unit,
                        if (boundEventId == null) context.getString(R.string.widget_unconfigured) else "removed"
                    )
                    views.setTextViewText(R.id.widget_single_title, "Tap to choose")

                    val configIntent = Intent(context, SingleEventWidgetConfigActivity::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                        data = Uri.parse("countdown://widget/configure/$appWidgetId")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        appWidgetId + 30_000,
                        configIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_single_root, pendingIntent)
                } else {
                    views.setTextViewText(R.id.widget_single_unit, context.getString(R.string.widget_unconfigured))
                    views.setTextViewText(R.id.widget_single_title, context.getString(R.string.app_name))

                    val openAppIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        data = Uri.parse("countdown://widget/open/$appWidgetId")
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        appWidgetId + 30_000,
                        openAppIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_single_root, pendingIntent)
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun requestPinListWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, CountdownListWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        fun requestPinSingleEventWidget(context: Context, eventId: String): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(appContext, SingleEventWidgetProvider::class.java)

            // Snapshot existing widget IDs before pinning so we can identify the newly created tile
            val existingIds = manager.getAppWidgetIds(provider)
            WidgetSnapshotStore.savePendingPinEvent(appContext, eventId, existingIds)

            val extras = Bundle().apply {
                putString(EXTRA_PIN_EVENT_ID, eventId)
            }

            val uniqueNonce = pinRequestCounter.getAndIncrement()
            val callbackIntent = Intent(appContext, SingleEventWidgetProvider::class.java).apply {
                action = ACTION_PINNED_EVENT_CALLBACK
                data = Uri.parse("countdown://pin/$eventId/$uniqueNonce")
                putExtra(EXTRA_PIN_EVENT_ID, eventId)
            }
            val successCallback = PendingIntent.getBroadcast(
                appContext,
                (eventId.hashCode() * 31) + uniqueNonce,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            return manager.requestPinAppWidget(provider, extras, successCallback)
        }
    }
}
