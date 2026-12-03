package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.data.CountdownRepository
import com.example.data.EventIconOption
import com.example.data.FilterOption
import com.example.data.PreferencesRepository
import com.example.data.RecurrenceType
import com.example.data.ResolvedCountdown
import com.example.data.SortOption
import com.example.data.UserPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MainTab {
    EVENTS,
    CALENDAR
}

class CountdownViewModel(
    private val repository: CountdownRepository,
    private val preferencesRepository: PreferencesRepository,
    private val currentUserId: String?
) : ViewModel() {

    val isLocalMode: Boolean
        get() = currentUserId.isNullOrBlank()

    val eventsState: StateFlow<UiState<List<CountdownEvent>>> =
        repository.observeEvents(currentUserId)
            .map<List<CountdownEvent>, UiState<List<CountdownEvent>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing countdown events", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load events."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val preferences: StateFlow<UserPreferences> =
        preferencesRepository.preferencesFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UserPreferences()
            )

    // Live 1-second clock ticker for real-time HH:MM and event detail SS updates
    val nowMillis: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = System.currentTimeMillis()
    )

    private val _selectedTab = MutableStateFlow(MainTab.EVENTS)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    init {
        // When entering Cloud Sync mode, automatically upload any previously created local events
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                val result = repository.migrateLocalEventsToCloud(currentUserId)
                result.onSuccess { count ->
                    if (count > 0) {
                        _snackbarMessages.tryEmit(
                            "Synced $count local countdown${if (count == 1) "" else "s"} to cloud"
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            preferencesRepository.setDarkMode(!preferences.value.darkMode)
        }
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch {
            preferencesRepository.setSortOption(option)
        }
    }

    fun setFilterOption(option: FilterOption) {
        viewModelScope.launch {
            preferencesRepository.setFilterOption(option)
        }
    }

    fun saveEvent(
        existingEventId: String?,
        title: String,
        targetEpochMillis: Long,
        iconOption: EventIconOption,
        recurrence: RecurrenceType,
        reminderOffsetMinutes: Long?,
        notes: String?,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingEventId.isNullOrBlank()) {
                repository.addEvent(
                    isLocalMode = isLocalMode,
                    title = title,
                    targetEpochMillis = targetEpochMillis,
                    iconOption = iconOption,
                    recurrence = recurrence,
                    reminderOffsetMinutes = reminderOffsetMinutes,
                    notes = notes
                ).map { Unit }
            } else {
                repository.updateEvent(
                    isLocalMode = isLocalMode,
                    eventId = existingEventId,
                    title = title,
                    targetEpochMillis = targetEpochMillis,
                    iconOption = iconOption,
                    recurrence = recurrence,
                    reminderOffsetMinutes = reminderOffsetMinutes,
                    notes = notes
                )
            }
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit(
                        if (existingEventId.isNullOrBlank()) "Event added" else "Event updated"
                    )
                    onComplete()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Unable to save event.")
                }
            )
        }
    }

    fun deleteEvent(event: CountdownEvent, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteEvent(isLocalMode = isLocalMode, eventId = event.id)
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Deleted \"${event.title}\"")
                    onDeleted()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Unable to delete event.")
                }
            )
        }
    }

    fun prepareSwitchToLocalMode(onReadyToSignOut: () -> Unit) {
        viewModelScope.launch {
            val currentEvents = (eventsState.value as? UiState.Success)?.data ?: emptyList()
            repository.saveEventsToLocalDatabase(currentEvents)
            preferencesRepository.setUseLocalMode(true)
            onReadyToSignOut()
        }
    }

    fun refreshWidgets() {
        repository.triggerWidgetRefresh()
        _snackbarMessages.tryEmit("Home screen widgets refreshed")
    }

    fun resolveAndSortEvents(
        events: List<CountdownEvent>,
        nowMillis: Long,
        sortOption: SortOption,
        filterOption: FilterOption
    ): List<ResolvedCountdown> {
        val resolved = events.map { CountdownCalculator.resolve(it, nowMillis) }
        val filtered = when (filterOption) {
            FilterOption.ALL -> resolved
            FilterOption.UPCOMING -> resolved.filter { !it.isPast }
            FilterOption.RECURRING -> resolved.filter { it.event.recurrenceType != RecurrenceType.NONE }
            FilterOption.PAST -> resolved.filter { it.isPast }
        }
        return when (sortOption) {
            SortOption.SOONEST -> filtered.sortedWith(
                compareBy<ResolvedCountdown> { if (it.isPast) 1 else 0 }
                    .thenBy { if (it.isPast) -it.effectiveTargetMillis else it.effectiveTargetMillis }
            )
            SortOption.FURTHEST -> filtered.sortedWith(
                compareBy<ResolvedCountdown> { if (it.isPast) 1 else 0 }
                    .thenByDescending { it.effectiveTargetMillis }
            )
            SortOption.TITLE_ASC -> filtered.sortedBy { it.event.title.lowercase() }
        }
    }

    private companion object {
        const val TAG = "CountdownVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
