package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.data.CountdownEvent
import com.example.data.FilterOption
import com.example.ui.theme.Obsidian
import com.example.ui.theme.PureWhite
import com.example.widget.SingleEventWidgetProvider
import kotlinx.coroutines.launch

@Composable
fun CountdownMainShell(
    viewModel: CountdownViewModel,
    isCloudSynced: Boolean,
    userDisplayName: String?,
    userEmail: String?,
    pendingEventId: String?,
    onConsumePendingEventId: () -> Unit,
    onCloudSignInSuccess: () -> Unit,
    onFullSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showEditorSheet by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CountdownEvent?>(null) }
    var prefilledDateMillis by remember { mutableStateOf<Long?>(null) }
    var detailEventId by remember { mutableStateOf<String?>(null) }

    var showSortFilterSheet by remember { mutableStateOf(false) }
    var showSyncStatusSheet by remember { mutableStateOf(false) }
    var showWidgetsHubSheet by remember { mutableStateOf(false) }
    var showSupportScreen by remember { mutableStateOf(false) }

    fun launchCloudSignIn() {
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                onCloudSignInSuccess()
            },
            onAuthError = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val allEvents = (eventsState as? UiState.Success)?.data ?: emptyList()

    // Open event detail automatically if launched from a home screen widget tap
    LaunchedEffect(pendingEventId, allEvents) {
        if (!pendingEventId.isNullOrBlank() && allEvents.any { it.id == pendingEventId }) {
            detailEventId = pendingEventId
            onConsumePendingEventId()
        }
    }

    val resolvedSortedEvents = remember(
        allEvents,
        nowMillis / 1000L, // ticks smoothly every second
        preferences.sortOption,
        preferences.filterOption
    ) {
        viewModel.resolveAndSortEvents(
            events = allEvents,
            nowMillis = nowMillis,
            sortOption = preferences.sortOption,
            filterOption = preferences.filterOption
        )
    }

    val activeDetailEvent = remember(allEvents, detailEventId) {
        detailEventId?.let { id -> allEvents.firstOrNull { it.id == id } }
    }

    BackHandler(enabled = !showEditorSheet && !showSupportScreen && (drawerState.isOpen || selectedTab != MainTab.EVENTS)) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else if (selectedTab != MainTab.EVENTS) {
            viewModel.selectTab(MainTab.EVENTS)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Obsidian)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HourglassTop,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite
                        )
                    }
                    if (isCloudSynced) {
                        if (!userDisplayName.isNullOrBlank()) {
                            Text(
                                text = userDisplayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PureWhite.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "Local Mode",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite.copy(alpha = 0.9f)
                        )
                        Text(
                            text = "Stored on this device · Cloud sync off",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.65f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                NavigationDrawerItem(
                    label = { Text("Events") },
                    selected = selectedTab == MainTab.EVENTS,
                    onClick = {
                        viewModel.selectTab(MainTab.EVENTS)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Filled.FormatListBulleted, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_events_item")
                )

                NavigationDrawerItem(
                    label = { Text("Calendar") },
                    selected = selectedTab == MainTab.CALENDAR,
                    onClick = {
                        viewModel.selectTab(MainTab.CALENDAR)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_calendar_item")
                )

                NavigationDrawerItem(
                    label = { Text("Home Screen Widgets") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showWidgetsHubSheet = true
                    },
                    icon = { Icon(Icons.Filled.Widgets, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_widgets_item")
                )

                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.support_title)) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showSupportScreen = true
                    },
                    icon = { Icon(Icons.Filled.SupportAgent, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_support_item")
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp)
                )

                NavigationDrawerItem(
                    label = {
                        Text(if (preferences.darkMode) "Switch to Light Mode" else "Switch to Dark Mode")
                    },
                    selected = false,
                    onClick = {
                        viewModel.toggleDarkMode()
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Filled.Contrast, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_theme_item")
                )

                NavigationDrawerItem(
                    label = { Text("Refresh Widgets") },
                    selected = false,
                    onClick = {
                        viewModel.refreshWidgets()
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_refresh_widgets_item")
                )

                Spacer(modifier = Modifier.weight(1f))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                if (isCloudSynced) {
                    NavigationDrawerItem(
                        label = { Text("Sign Out") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            signOutUser(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                clearWidgetSnapshot = true,
                                onSignOutComplete = onFullSignOut
                            )
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                            .testTag("drawer_sign_out_item")
                    )
                } else {
                    NavigationDrawerItem(
                        label = { Text("Enable Cloud Sync") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            launchCloudSignIn()
                        },
                        icon = { Icon(Icons.Filled.CloudUpload, contentDescription = null) },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                            .testTag("drawer_enable_cloud_item")
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CountdownTopHeader(
                    selectedTab = selectedTab,
                    showCloudActiveIcon = isCloudSynced && eventsState !is UiState.Error,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onCloudClick = { showSyncStatusSheet = true },
                    onThemeToggleClick = { viewModel.toggleDarkMode() },
                    onSortFilterClick = { showSortFilterSheet = true },
                    onSelectTab = { viewModel.selectTab(it) }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingEvent = null
                        prefilledDateMillis = null
                        showEditorSheet = true
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .size(58.dp)
                        .testTag("add_event_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_add_event),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (val state = eventsState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onBackground,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Cloud Sync Unavailable",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        when (selectedTab) {
                            MainTab.EVENTS -> {
                                EventsTabScreen(
                                    items = resolvedSortedEvents,
                                    totalCount = allEvents.size,
                                    sortOption = preferences.sortOption,
                                    filterOption = preferences.filterOption,
                                    onResetFilter = { viewModel.setFilterOption(FilterOption.ALL) },
                                    onEventClick = { resolved -> detailEventId = resolved.event.id },
                                    onAddFirstEvent = {
                                        editingEvent = null
                                        prefilledDateMillis = null
                                        showEditorSheet = true
                                    }
                                )
                            }

                            MainTab.CALENDAR -> {
                                CalendarTabScreen(
                                    events = allEvents,
                                    nowMillis = nowMillis,
                                    onEventClick = { resolved -> detailEventId = resolved.event.id },
                                    onAddEventForDate = { dateMillis ->
                                        editingEvent = null
                                        prefilledDateMillis = dateMillis
                                        showEditorSheet = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        EventEditorSheet(
            editingEvent = editingEvent,
            prefilledDateMillis = prefilledDateMillis,
            isSaving = isSaving,
            onDismiss = { showEditorSheet = false },
            onSave = { existingId, title, targetMillis, icon, recurrence, reminderOffsetMinutes, notes ->
                viewModel.saveEvent(
                    existingEventId = existingId,
                    title = title,
                    targetEpochMillis = targetMillis,
                    iconOption = icon,
                    recurrence = recurrence,
                    reminderOffsetMinutes = reminderOffsetMinutes,
                    notes = notes,
                    onComplete = { showEditorSheet = false }
                )
            }
        )
    }

    if (showSupportScreen) {
        SupportScreen(
            isCloudSynced = isCloudSynced,
            defaultSenderName = userDisplayName,
            defaultContactInfo = userEmail,
            onClose = { showSupportScreen = false }
        )
    }
    }

    if (activeDetailEvent != null) {
        EventDetailSheet(
            event = activeDetailEvent,
            nowMillis = nowMillis,
            onDismiss = { detailEventId = null },
            onEdit = {
                editingEvent = activeDetailEvent
                prefilledDateMillis = null
                detailEventId = null
                showEditorSheet = true
            },
            onDelete = {
                val target = activeDetailEvent
                detailEventId = null
                viewModel.deleteEvent(target)
            },
            onPinWidget = {
                val pinned = SingleEventWidgetProvider.requestPinSingleEventWidget(
                    context = context,
                    eventId = activeDetailEvent.id
                )
                detailEventId = null
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (pinned) {
                            "Follow the prompt to place \"${activeDetailEvent.title}\" on your home screen."
                        } else {
                            "Long-press your home screen → Widgets → Countdown Tile to add this widget."
                        }
                    )
                }
            }
        )
    }

    if (showSortFilterSheet) {
        SortFilterSheet(
            currentSort = preferences.sortOption,
            currentFilter = preferences.filterOption,
            onSelectSort = { viewModel.setSortOption(it) },
            onSelectFilter = { viewModel.setFilterOption(it) },
            onDismiss = { showSortFilterSheet = false }
        )
    }

    if (showSyncStatusSheet) {
        SyncStatusSheet(
            isCloudSynced = isCloudSynced,
            userEmail = userEmail,
            eventCount = allEvents.size,
            onEnableCloudSync = { launchCloudSignIn() },
            onSwitchToLocalOnly = {
                viewModel.prepareSwitchToLocalMode {
                    signOutUser(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        clearWidgetSnapshot = false
                    )
                }
            },
            onRefreshWidgets = { viewModel.refreshWidgets() },
            onDismiss = { showSyncStatusSheet = false }
        )
    }

    if (showWidgetsHubSheet) {
        WidgetsHubSheet(
            resolvedEvents = resolvedSortedEvents,
            onPinListWidget = {
                val pinned = SingleEventWidgetProvider.requestPinListWidget(context)
                showWidgetsHubSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (pinned) {
                            "Follow the prompt to add the Countdown List widget."
                        } else {
                            "Long-press your home screen → Widgets → Countdown List to add."
                        }
                    )
                }
            },
            onPinSingleWidget = { event ->
                val pinned = SingleEventWidgetProvider.requestPinSingleEventWidget(
                    context = context,
                    eventId = event.id
                )
                showWidgetsHubSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (pinned) {
                            "Follow the prompt to pin \"${event.title}\" to your home screen."
                        } else {
                            "Long-press your home screen → Widgets → Countdown Tile to add."
                        }
                    )
                }
            },
            onDismiss = { showWidgetsHubSheet = false }
        )
    }
}

@Composable
private fun CountdownTopHeader(
    selectedTab: MainTab,
    showCloudActiveIcon: Boolean,
    onMenuClick: () -> Unit,
    onCloudClick: () -> Unit,
    onThemeToggleClick: () -> Unit,
    onSortFilterClick: () -> Unit,
    onSelectTab: (MainTab) -> Unit
) {
    Surface(
        color = Obsidian,
        contentColor = PureWhite,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.testTag("top_bar_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(R.string.cd_open_menu),
                        tint = PureWhite
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = PureWhite,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onCloudClick,
                    modifier = Modifier.testTag("top_bar_cloud_button")
                ) {
                    Icon(
                        imageVector = if (showCloudActiveIcon) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                        contentDescription = stringResource(R.string.cd_cloud_sync),
                        tint = if (showCloudActiveIcon) PureWhite else PureWhite.copy(alpha = 0.65f)
                    )
                }

                IconButton(
                    onClick = onThemeToggleClick,
                    modifier = Modifier.testTag("top_bar_theme_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Contrast,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = PureWhite
                    )
                }

                IconButton(
                    onClick = onSortFilterClick,
                    modifier = Modifier.testTag("top_bar_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.cd_sort_filter),
                        tint = PureWhite
                    )
                }
            }

            // EVENTS / CALENDAR minimal centered monochrome tab strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeaderTabButton(
                    title = stringResource(R.string.tab_events),
                    selected = selectedTab == MainTab.EVENTS,
                    onClick = { onSelectTab(MainTab.EVENTS) },
                    tag = "tab_events_button"
                )
                Spacer(modifier = Modifier.width(24.dp))
                HeaderTabButton(
                    title = stringResource(R.string.tab_calendar),
                    selected = selectedTab == MainTab.CALENDAR,
                    onClick = { onSelectTab(MainTab.CALENDAR) },
                    tag = "tab_calendar_button"
                )
            }
        }
    }
}

@Composable
private fun HeaderTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.58f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(68.dp)
                .height(2.5.dp)
                .background(if (selected) PureWhite else Obsidian)
        )
    }
}
