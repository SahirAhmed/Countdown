package com.example.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.MainActivity
import com.example.R
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent

class CountdownListWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return CountdownListRemoteViewsFactory(applicationContext)
    }
}

private class CountdownListRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var events: List<CountdownEvent> = emptyList()

    override fun onCreate() {
        events = WidgetSnapshotStore.loadSortedUpcomingFirst(context)
    }

    override fun onDataSetChanged() {
        events = WidgetSnapshotStore.loadSortedUpcomingFirst(context)
    }

    override fun onDestroy() {
        events = emptyList()
    }

    override fun getCount(): Int = events.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_countdown_list_item)
        val event = events.getOrNull(position) ?: return views

        val resolved = CountdownCalculator.resolve(event, System.currentTimeMillis())

        views.setImageViewResource(R.id.widget_item_icon, event.iconOption.drawableRes)
        views.setTextViewText(R.id.widget_item_title, event.title)
        views.setTextViewText(R.id.widget_item_date, resolved.formattedTargetDateTime)
        views.setTextViewText(
            R.id.widget_item_days,
            "${resolved.days}${resolved.directionArrow}"
        )
        views.setTextColor(
            R.id.widget_item_days,
            com.example.ui.theme.countdownStatusColorInt(resolved, onDarkSurface = false)
        )
        views.setTextViewText(R.id.widget_item_hhmm, resolved.formattedHhMm)

        val fillInIntent = Intent().apply {
            putExtra(MainActivity.EXTRA_EVENT_ID, event.id)
        }
        views.setOnClickFillInIntent(R.id.widget_item_container, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long =
        events.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
