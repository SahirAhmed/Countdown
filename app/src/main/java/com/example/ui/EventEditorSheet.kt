package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.data.EventIconOption
import com.example.data.RecurrenceType
import com.example.data.ReminderPreset
import com.example.notification.CountdownNotificationScheduler
import com.example.ui.theme.Obsidian
import com.example.ui.theme.PureWhite
import java.util.Calendar
import java.util.TimeZone

private enum class CustomReminderUnit(val label: String, val multiplierMinutes: Long) {
    MINUTES("Minutes", 1L),
    HOURS("Hours", 60L),
    DAYS("Days", 1_440L),
    WEEKS("Weeks", 10_080L)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    editingEvent: CountdownEvent?,
    prefilledDateMillis: Long?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        targetEpochMillis: Long,
        iconOption: EventIconOption,
        recurrence: RecurrenceType,
        reminderOffsetMinutes: Long?,
        notes: String?
    ) -> Unit
) {
    val context = LocalContext.current

    // Default to today's date (next clean hour today) when creating a brand new countdown
    val initialCal = remember(editingEvent, prefilledDateMillis) {
        Calendar.getInstance().apply {
            when {
                editingEvent != null -> timeInMillis = editingEvent.targetEpochMillis
                prefilledDateMillis != null -> timeInMillis = prefilledDateMillis
                else -> {
                    val currentHour = get(Calendar.HOUR_OF_DAY)
                    if (currentHour < 23) {
                        set(Calendar.HOUR_OF_DAY, currentHour + 1)
                        set(Calendar.MINUTE, 0)
                    } else {
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                    }
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            }
        }
    }

    val initialTargetMillis = remember(initialCal) { initialCal.timeInMillis }
    val initialTitle = remember(editingEvent) { editingEvent?.title ?: "" }
    val initialNotes = remember(editingEvent) { editingEvent?.notes ?: "" }
    val initialIcon = remember(editingEvent) { editingEvent?.iconOption ?: EventIconOption.PAYDAY }
    val initialRecurrence = remember(editingEvent) { editingEvent?.recurrenceType ?: RecurrenceType.NONE }
    val initialReminder = remember(editingEvent) { editingEvent?.reminderOffsetMinutes }

    var title by remember(editingEvent) { mutableStateOf(initialTitle) }
    var notes by remember(editingEvent) { mutableStateOf(initialNotes) }
    var selectedIcon by remember(editingEvent) { mutableStateOf(initialIcon) }
    var selectedRecurrence by remember(editingEvent) { mutableStateOf(initialRecurrence) }
    var selectedReminderOffset by remember(editingEvent) { mutableStateOf(initialReminder) }

    var year by remember(initialCal) { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var month by remember(initialCal) { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var day by remember(initialCal) { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember(initialCal) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember(initialCal) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCustomReminderDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf<String?>(null) }
    var notificationPermissionDenied by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionDenied = !granted
    }

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                notificationPermissionDenied = false
            }
        }
    }

    val targetEpochMillis = remember(year, month, day, hour, minute) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val hasUnsavedChanges = title != initialTitle ||
        notes != initialNotes ||
        selectedIcon != initialIcon ||
        selectedRecurrence != initialRecurrence ||
        selectedReminderOffset != initialReminder ||
        targetEpochMillis != initialTargetMillis

    fun requestClose() {
        if (isSaving) return
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    fun submitSave() {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            titleError = "Please enter an event title"
        } else {
            onSave(
                editingEvent?.id,
                trimmed,
                targetEpochMillis,
                selectedIcon,
                selectedRecurrence,
                selectedReminderOffset,
                notes.trim().takeIf { it.isNotEmpty() }
            )
        }
    }

    val isCustomReminderSelected = selectedReminderOffset != null &&
        ReminderPreset.entries.none { it.offsetMinutes == selectedReminderOffset }

    // Full-screen in-window overlay prevents accidental slide-down/back data loss and
    // inherits accurate Activity WindowInsets (status bar, 3-button navbar, and IME).
    BackHandler {
        requestClose()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                Surface(
                    color = Obsidian,
                    contentColor = PureWhite
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { requestClose() },
                            modifier = Modifier.testTag("editor_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = PureWhite
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (editingEvent == null) "New Countdown" else "Edit Countdown",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { submitSave() },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("editor_top_save_button")
                        ) {
                            Text(
                                text = "SAVE",
                                style = MaterialTheme.typography.labelLarge,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Title input
                OutlinedTextField(
                    value = title,
                    onValueChange = { next ->
                        if (next.length <= 80) {
                            title = next
                            titleError = null
                        }
                    },
                    label = { Text("Event title") },
                    placeholder = { Text("e.g., Vacation, Birthday, Renewal") },
                    singleLine = true,
                    isError = titleError != null,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(titleError ?: "")
                            Text("${title.length}/80")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                // Date & Time picker tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1.3f)
                            .clickable { showDatePicker = true }
                            .testTag("editor_date_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarToday,
                                contentDescription = "Select date",
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "DATE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CountdownCalculator.formatDateOnly(targetEpochMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(0.9f)
                            .clickable { showTimePicker = true }
                            .testTag("editor_time_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessTime,
                                contentDescription = "Select time",
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "TIME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CountdownCalculator.formatTimeOnly(targetEpochMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Recurrence selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "REPEAT SCHEDULE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurrenceType.entries.forEach { recurrence ->
                            val selected = selectedRecurrence == recurrence
                            FilterChip(
                                selected = selected,
                                onClick = { selectedRecurrence = recurrence },
                                label = {
                                    Text(
                                        text = recurrence.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("editor_recurrence_${recurrence.key}")
                            )
                        }
                    }
                    if (selectedRecurrence != RecurrenceType.NONE) {
                        Text(
                            text = "Automatically rolls forward to the next occurrence once this date passes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Notification reminder selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "NOTIFICATION REMINDER",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReminderPreset.entries.forEach { preset ->
                            val selected = selectedReminderOffset == preset.offsetMinutes
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedReminderOffset = preset.offsetMinutes
                                    if (preset.offsetMinutes != null) {
                                        ensureNotificationPermissionIfNeeded()
                                    }
                                },
                                label = {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("editor_reminder_${preset.name.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = isCustomReminderSelected,
                            onClick = { showCustomReminderDialog = true },
                            label = {
                                Text(
                                    text = if (isCustomReminderSelected && selectedReminderOffset != null) {
                                        "Custom: ${CountdownNotificationScheduler.formatOffsetDescription(selectedReminderOffset!!)}"
                                    } else {
                                        "Custom…"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCustomReminderSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("editor_reminder_custom")
                        )
                    }

                    if (selectedReminderOffset != null) {
                        Text(
                            text = "Alert scheduled: ${CountdownNotificationScheduler.formatOffsetDescription(selectedReminderOffset!!)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (notificationPermissionDenied) {
                        Text(
                            text = "Notifications are currently disabled in system settings. Enable them to receive reminder alerts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Expanded Monochrome Icon Grid Picker (28 icons: 7 rows x 4 cols, icon-only tiles)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ICON",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val rows = EventIconOption.entries.chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowIcons ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowIcons.forEach { option ->
                                    val isSelected = selectedIcon == option
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else PureWhite,
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .clickable { selectedIcon = option }
                                            .testTag("editor_icon_${option.key}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(id = option.drawableRes),
                                                contentDescription = option.label,
                                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else Obsidian,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Policy number, reference, or reminder details") },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text("${notes.length}/300")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_notes_input")
                )

                // Primary Save CTA
                Button(
                    onClick = { submitSave() },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("editor_save_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (editingEvent == null) "Save Countdown" else "Update Countdown",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("You have unsaved edits for this countdown. Are you sure you want to leave?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.testTag("editor_confirm_discard")
                ) {
                    Text("Discard", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag("editor_keep_editing")
                ) {
                    Text("Keep editing")
                }
            }
        )
    }

    if (showCustomReminderDialog) {
        CustomReminderDialog(
            initialOffsetMinutes = selectedReminderOffset ?: 120L,
            onDismiss = { showCustomReminderDialog = false },
            onConfirm = { offsetMinutes ->
                selectedReminderOffset = offsetMinutes
                showCustomReminderDialog = false
                ensureNotificationPermissionIfNeeded()
            }
        )
    }

    if (showDatePicker) {
        val utcMillis = remember(year, month, day) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            year = utcCal.get(Calendar.YEAR)
                            month = utcCal.get(Calendar.MONTH)
                            day = utcCal.get(Calendar.DAY_OF_MONTH)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        hour = timePickerState.hour
                        minute = timePickerState.minute
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CustomReminderDialog(
    initialOffsetMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val defaultUnit = when {
        initialOffsetMinutes >= 10_080L && initialOffsetMinutes % 10_080L == 0L -> CustomReminderUnit.WEEKS
        initialOffsetMinutes >= 1_440L && initialOffsetMinutes % 1_440L == 0L -> CustomReminderUnit.DAYS
        initialOffsetMinutes >= 60L && initialOffsetMinutes % 60L == 0L -> CustomReminderUnit.HOURS
        else -> CustomReminderUnit.MINUTES
    }
    val defaultAmount = maxOf(1L, initialOffsetMinutes / defaultUnit.multiplierMinutes).toString()

    var amountText by remember { mutableStateOf(defaultAmount) }
    var selectedUnit by remember { mutableStateOf(defaultUnit) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Notify me before the event:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        amountText = digits
                        errorText = null
                    },
                    label = { Text("Amount") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = { if (errorText != null) Text(errorText!!) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_reminder_amount_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CustomReminderUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = {
                                selectedUnit = unit
                                errorText = null
                            },
                            label = { Text(unit.label, style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = amountText.toLongOrNull()
                    if (value == null || value < 0L) {
                        errorText = "Enter a valid number"
                        return@TextButton
                    }
                    val totalMinutes = value * selectedUnit.multiplierMinutes
                    if (totalMinutes > 525_600L) {
                        errorText = "Maximum lead time is 1 year"
                        return@TextButton
                    }
                    onConfirm(totalMinutes)
                },
                modifier = Modifier.testTag("custom_reminder_confirm")
            ) {
                Text("Set Reminder", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
