package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import com.example.R
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.data.EventIconOption
import com.example.data.RecurrenceType
import org.json.JSONArray
import org.json.JSONObject

object WidgetSnapshotStore {
    private const val PREFS_NAME = "countdown_widget_store"
    private const val KEY_EVENTS_JSON = "events_snapshot_json"
    private const val KEY_LAST_SYNCED = "last_synced_millis"
    private const val KEY_SINGLE_WIDGET_PREFIX = "single_widget_event_"
    private const val KEY_PENDING_PIN_EVENT_ID = "pending_pin_event_id"
    private const val KEY_PENDING_PIN_TIMESTAMP = "pending_pin_timestamp"
    private const val KEY_PENDING_PIN_EXISTING_IDS = "pending_pin_existing_ids"
    private const val PENDING_PIN_TTL_MILLIS = 120_000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveEventsSnapshot(context: Context, events: List<CountdownEvent>) {
        val jsonArray = JSONArray()
        events.forEach { event ->
            val obj = JSONObject().apply {
                put("id", event.id)
                put("title", event.title)
                put("targetEpochMillis", event.targetEpochMillis)
                put("iconKey", event.iconKey)
                put("recurrence", event.recurrence)
                if (event.reminderOffsetMinutes != null && event.reminderOffsetMinutes >= 0L) {
                    put("reminderOffsetMinutes", event.reminderOffsetMinutes)
                }
                if (!event.notes.isNullOrBlank()) {
                    put("notes", event.notes)
                }
            }
            jsonArray.put(obj)
        }
        prefs(context).edit()
            .putString(KEY_EVENTS_JSON, jsonArray.toString())
            .putLong(KEY_LAST_SYNCED, System.currentTimeMillis())
            .commit()
    }

    fun clearEventsSnapshot(context: Context) {
        prefs(context).edit()
            .remove(KEY_EVENTS_JSON)
            .commit()
        com.example.notification.CountdownNotificationScheduler.cancelAllReminders(context)
        triggerAllWidgetUpdates(context)
    }

    fun loadEventsSnapshot(context: Context): List<CountdownEvent> {
        val raw = prefs(context).getString(KEY_EVENTS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val list = ArrayList<CountdownEvent>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val reminderOffset = if (obj.has("reminderOffsetMinutes")) {
                    obj.optLong("reminderOffsetMinutes", -1L).takeIf { it >= 0L }
                } else null
                list.add(
                    CountdownEvent(
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        targetEpochMillis = obj.optLong("targetEpochMillis", 0L),
                        iconKey = EventIconOption.fromKey(obj.optString("iconKey", "calendar")).key,
                        recurrence = RecurrenceType.fromKey(obj.optString("recurrence", "none")).key,
                        reminderOffsetMinutes = reminderOffset,
                        notes = obj.optString("notes", "").takeIf { it.isNotBlank() }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadSortedUpcomingFirst(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CountdownEvent> {
        val events = loadEventsSnapshot(context)
        return events.sortedWith(
            compareBy<CountdownEvent> {
                val resolved = CountdownCalculator.resolve(it, nowMillis)
                if (resolved.isPast) 1 else 0
            }.thenBy {
                val resolved = CountdownCalculator.resolve(it, nowMillis)
                if (resolved.isPast) -resolved.effectiveTargetMillis else resolved.effectiveTargetMillis
            }
        )
    }

    /**
     * Persists a single-event widget binding synchronously to BOTH SharedPreferences
     * and Android's AppWidgetManager per-widget options Bundle so each widget ID stays
     * permanently pinned to its own event across process kills and updates.
     */
    fun bindSingleWidgetToEvent(context: Context, appWidgetId: Int, eventId: String) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || eventId.isBlank()) return
        val appContext = context.applicationContext
        prefs(appContext).edit()
            .putString("$KEY_SINGLE_WIDGET_PREFIX$appWidgetId", eventId)
            .commit()

        runCatching {
            val manager = AppWidgetManager.getInstance(appContext)
            val options = Bundle(manager.getAppWidgetOptions(appWidgetId) ?: Bundle())
            options.putString(SingleEventWidgetProvider.EXTRA_PIN_EVENT_ID, eventId)
            manager.updateAppWidgetOptions(appWidgetId, options)
        }
    }

    fun getBoundEventId(context: Context, appWidgetId: Int): String? {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val appContext = context.applicationContext
        val stored = prefs(appContext).getString("$KEY_SINGLE_WIDGET_PREFIX$appWidgetId", null)
        if (!stored.isNullOrBlank()) return stored

        // Fallback recovery from system AppWidgetOptions for this specific widget ID
        val fromOptions = runCatching {
            AppWidgetManager.getInstance(appContext)
                .getAppWidgetOptions(appWidgetId)
                ?.getString(SingleEventWidgetProvider.EXTRA_PIN_EVENT_ID)
        }.getOrNull()

        if (!fromOptions.isNullOrBlank()) {
            prefs(appContext).edit()
                .putString("$KEY_SINGLE_WIDGET_PREFIX$appWidgetId", fromOptions)
                .commit()
            return fromOptions
        }
        return null
    }

    fun removeSingleWidgetBinding(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs(context).edit()
            .remove("$KEY_SINGLE_WIDGET_PREFIX$appWidgetId")
            .commit()
    }

    /**
     * Migrates per-widget bindings when the launcher restores or reassigns widget IDs.
     */
    fun migrateSingleWidgetBindings(
        context: Context,
        oldWidgetIds: IntArray,
        newWidgetIds: IntArray
    ) {
        val count = minOf(oldWidgetIds.size, newWidgetIds.size)
        if (count == 0) return

        // Snapshot all old bindings before writing so overlapping IDs cannot clobber each other
        val migratedPairs = ArrayList<Pair<Int, String>>(count)
        for (i in 0 until count) {
            val oldId = oldWidgetIds[i]
            val newId = newWidgetIds[i]
            val eventId = getBoundEventId(context, oldId)
            if (!eventId.isNullOrBlank()) {
                migratedPairs.add(newId to eventId)
            }
        }
        val oldSet = oldWidgetIds.toSet()
        val newSet = newWidgetIds.toSet()
        for (oldId in oldSet) {
            if (oldId !in newSet) {
                removeSingleWidgetBinding(context, oldId)
            }
        }
        for ((newId, eventId) in migratedPairs) {
            bindSingleWidgetToEvent(context, newId, eventId)
        }
    }

    /**
     * Records an in-flight in-app widget pin request along with currently active widget IDs.
     * This ensures that even on launchers that omit EXTRA_APPWIDGET_ID in the pin callback,
     * the newly created widget ID is reliably bound to the requested eventId.
     */
    fun savePendingPinEvent(context: Context, eventId: String, existingWidgetIds: IntArray) {
        val idsCsv = existingWidgetIds.joinToString(",")
        prefs(context).edit()
            .putString(KEY_PENDING_PIN_EVENT_ID, eventId)
            .putLong(KEY_PENDING_PIN_TIMESTAMP, System.currentTimeMillis())
            .putString(KEY_PENDING_PIN_EXISTING_IDS, idsCsv)
            .commit()
    }

    fun clearPendingPinIfMatching(context: Context, eventId: String) {
        val p = prefs(context)
        if (p.getString(KEY_PENDING_PIN_EVENT_ID, null) == eventId) {
            p.edit()
                .remove(KEY_PENDING_PIN_EVENT_ID)
                .remove(KEY_PENDING_PIN_TIMESTAMP)
                .remove(KEY_PENDING_PIN_EXISTING_IDS)
                .commit()
        }
    }

    /**
     * If a brand-new widget ID appears right after an in-app pin request and wasn't bound via
     * callback yet, consumes the pending pin and binds this exact widget ID to it.
     */
    fun consumePendingPinForNewWidget(context: Context, appWidgetId: Int): String? {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val p = prefs(context)
        val pendingEventId = p.getString(KEY_PENDING_PIN_EVENT_ID, null) ?: return null
        val savedAt = p.getLong(KEY_PENDING_PIN_TIMESTAMP, 0L)
        if (System.currentTimeMillis() - savedAt > PENDING_PIN_TTL_MILLIS) {
            clearPendingPinIfMatching(context, pendingEventId)
            return null
        }

        val existingIds = parseIdSet(p.getString(KEY_PENDING_PIN_EXISTING_IDS, null))
        if (appWidgetId in existingIds) {
            return null
        }

        bindSingleWidgetToEvent(context, appWidgetId, pendingEventId)
        clearPendingPinIfMatching(context, pendingEventId)
        return pendingEventId
    }

    /**
     * Fallback when a launcher fires the pin callback without attaching EXTRA_APPWIDGET_ID:
     * locates the newly added, unbound widget ID and binds it to eventId.
     */
    fun bindNewlyPinnedWidgetIfNeeded(context: Context, eventId: String): Int {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val currentIds = manager.getAppWidgetIds(
            ComponentName(appContext, SingleEventWidgetProvider::class.java)
        )
        val existingIds = parseIdSet(prefs(appContext).getString(KEY_PENDING_PIN_EXISTING_IDS, null))

        // Prefer a brand-new widget ID that did not exist before the pin request
        val targetId = currentIds.firstOrNull { id ->
            id !in existingIds && getBoundEventId(appContext, id).isNullOrBlank()
        } ?: currentIds.firstOrNull { id ->
            getBoundEventId(appContext, id).isNullOrBlank()
        } ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (targetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            bindSingleWidgetToEvent(appContext, targetId, eventId)
            clearPendingPinIfMatching(appContext, eventId)
        }
        return targetId
    }

    private fun parseIdSet(csv: String?): Set<Int> {
        if (csv.isNullOrBlank()) return emptySet()
        return csv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    /**
     * Strict lookup by event ID. Never silently substitutes a different event when an ID is
     * missing or unbound, preventing multiple single-event widgets from collapsing to the same event.
     */
    fun getEventById(context: Context, eventId: String?): CountdownEvent? {
        if (eventId.isNullOrBlank()) return null
        val events = loadEventsSnapshot(context)
        return events.firstOrNull { it.id == eventId }
    }

    fun triggerAllWidgetUpdates(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val listComponent = ComponentName(appContext, CountdownListWidgetProvider::class.java)
        val listIds = manager.getAppWidgetIds(listComponent)
        if (listIds.isNotEmpty()) {
            for (widgetId in listIds) {
                CountdownListWidgetProvider.updateWidget(appContext, manager, widgetId)
            }
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(listIds, R.id.widget_event_list)
        }

        val singleComponent = ComponentName(appContext, SingleEventWidgetProvider::class.java)
        val singleIds = manager.getAppWidgetIds(singleComponent)
        if (singleIds.isNotEmpty()) {
            for (widgetId in singleIds) {
                SingleEventWidgetProvider.updateSingleWidget(appContext, manager, widgetId)
            }
        }
    }
}
