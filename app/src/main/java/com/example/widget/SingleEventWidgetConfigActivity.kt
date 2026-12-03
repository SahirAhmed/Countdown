package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.R
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.ui.theme.CountdownTheme
import com.example.ui.theme.Obsidian
import com.example.ui.theme.PureWhite
import com.example.ui.theme.countdownStatusColor

class SingleEventWidgetConfigActivity : ComponentActivity() {

    private val appWidgetIdState = androidx.compose.runtime.mutableIntStateOf(
        AppWidgetManager.INVALID_APPWIDGET_ID
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        val incomingId = extractAppWidgetId(intent)
        if (incomingId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        appWidgetIdState.intValue = incomingId

        val events = WidgetSnapshotStore.loadSortedUpcomingFirst(this)

        setContent {
            val activeWidgetId = appWidgetIdState.intValue
            val currentBoundId = remember(activeWidgetId) {
                WidgetSnapshotStore.getBoundEventId(this, activeWidgetId)
            }
            CountdownTheme(darkTheme = false) {
                WidgetConfigPickerScreen(
                    events = events,
                    currentBoundEventId = currentBoundId,
                    onSelectEvent = { selected ->
                        WidgetSnapshotStore.bindSingleWidgetToEvent(
                            context = this,
                            appWidgetId = activeWidgetId,
                            eventId = selected.id
                        )
                        SingleEventWidgetProvider.updateSingleWidget(
                            context = this,
                            appWidgetManager = AppWidgetManager.getInstance(this),
                            appWidgetId = activeWidgetId
                        )
                        val resultIntent = Intent().putExtra(
                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                            activeWidgetId
                        )
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    },
                    onOpenApp = {
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    },
                    onCancel = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val incomingId = extractAppWidgetId(intent)
        if (incomingId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appWidgetIdState.intValue = incomingId
        }
    }

    private fun extractAppWidgetId(intent: Intent?): Int =
        intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigPickerScreen(
    events: List<CountdownEvent>,
    currentBoundEventId: String?,
    onSelectEvent: (CountdownEvent) -> Unit,
    onOpenApp: () -> Unit,
    onCancel: () -> Unit
) {
    val nowMillis = remember { System.currentTimeMillis() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.widget_select_event_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("widget_config_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Obsidian,
                    titleContentColor = PureWhite,
                    navigationIconContentColor = PureWhite
                )
            )
        }
    ) { innerPadding ->
        if (events.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "No synced events yet",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Open Countdown, sign in, and add an event first to pin it to your home screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onOpenApp,
                        modifier = Modifier.testTag("widget_config_open_app")
                    ) {
                        Text("Open Countdown")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = stringResource(R.string.widget_select_event_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                items(events, key = { it.id }) { event ->
                    val resolved = remember(event, nowMillis) {
                        CountdownCalculator.resolve(event, nowMillis)
                    }
                    val isCurrentlyBound = event.id == currentBoundEventId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isCurrentlyBound) 2.dp else 1.dp,
                            color = if (isCurrentlyBound) Obsidian else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectEvent(event) }
                            .testTag("widget_pick_event_${event.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = PureWhite,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(id = event.iconOption.drawableRes),
                                        contentDescription = null,
                                        tint = Obsidian,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = resolved.formattedTargetDateTime,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${resolved.days}${resolved.directionArrow}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = countdownStatusColor(resolved, onDarkSurface = false)
                                )
                                Text(
                                    text = resolved.formattedHhMm,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
