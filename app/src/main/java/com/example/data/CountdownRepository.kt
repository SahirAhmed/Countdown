package com.example.data

import android.content.Context
import com.example.R
import com.example.data.local.CountdownDatabase
import com.example.data.local.LocalCountdownDao
import com.example.data.local.LocalCountdownEventEntity
import com.example.notification.CountdownNotificationScheduler
import com.example.widget.WidgetSnapshotStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CountdownRepository(
    private val db: FirebaseFirestore,
    private val localDao: LocalCountdownDao,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDao = CountdownDatabase.getInstance(context.applicationContext).localCountdownDao(),
        appContext = context.applicationContext
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    /**
     * Observes countdowns either from local Room SQLite (when userId == null)
     * or from Firebase Cloud Firestore (when userId != null).
     */
    fun observeEvents(userId: String?): Flow<List<CountdownEvent>> =
        if (userId.isNullOrBlank()) {
            localDao.observeAll()
                .map { entities -> entities.map { it.toCountdownEvent() } }
                .onEach { events ->
                    WidgetSnapshotStore.saveEventsSnapshot(appContext, events)
                    WidgetSnapshotStore.triggerAllWidgetUpdates(appContext)
                    CountdownNotificationScheduler.syncAllReminders(appContext, events)
                }
        } else {
            flow {
                val path = "users/$userId/events"
                emitAll(
                    db.collection("users")
                        .document(userId)
                        .collection("events")
                        .snapshots()
                        .map { snapshot ->
                            snapshot.documents.mapNotNull { doc ->
                                doc.toObject(
                                    CountdownEvent::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )?.copy(id = doc.id)
                            }
                        }
                        .onEach { events ->
                            WidgetSnapshotStore.saveEventsSnapshot(appContext, events)
                            WidgetSnapshotStore.triggerAllWidgetUpdates(appContext)
                            CountdownNotificationScheduler.syncAllReminders(appContext, events)
                        }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val exceptionToLog = firestoreError ?: (error as? Exception)
                            if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                                handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                            }
                            throw error
                        }
                )
            }
        }

    suspend fun addEvent(
        isLocalMode: Boolean,
        title: String,
        targetEpochMillis: Long,
        iconOption: EventIconOption,
        recurrence: RecurrenceType,
        reminderOffsetMinutes: Long?,
        notes: String?
    ): Result<String> {
        val cleanTitle = title.trim()
        val cleanReminder = reminderOffsetMinutes?.takeIf { it >= 0L }
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }

        return try {
            validateFields(cleanTitle, targetEpochMillis, cleanReminder, cleanNotes)

            if (isLocalMode) {
                val newId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                localDao.upsert(
                    LocalCountdownEventEntity(
                        id = newId,
                        title = cleanTitle,
                        targetEpochMillis = targetEpochMillis,
                        iconKey = iconOption.key,
                        recurrence = recurrence.key,
                        reminderOffsetMinutes = cleanReminder,
                        notes = cleanNotes,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
                return Result.success(newId)
            }

            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("events")
                .document()

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "targetEpochMillis" to targetEpochMillis,
                "iconKey" to iconOption.key,
                "recurrence" to recurrence.key,
                "reminderOffsetMinutes" to cleanReminder,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isLocalMode) {
                handleFirestoreError(
                    e,
                    OperationType.CREATE,
                    "users/${auth.currentUser?.uid ?: "unauthenticated"}/events"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun updateEvent(
        isLocalMode: Boolean,
        eventId: String,
        title: String,
        targetEpochMillis: Long,
        iconOption: EventIconOption,
        recurrence: RecurrenceType,
        reminderOffsetMinutes: Long?,
        notes: String?
    ): Result<Unit> {
        val cleanTitle = title.trim()
        val cleanReminder = reminderOffsetMinutes?.takeIf { it >= 0L }
        val cleanNotes = notes?.trim() ?: ""

        return try {
            require(eventId.isNotBlank()) { "Event ID must not be blank." }
            validateFields(
                cleanTitle,
                targetEpochMillis,
                cleanReminder,
                cleanNotes.takeIf { it.isNotEmpty() }
            )

            if (isLocalMode) {
                val existing = localDao.getById(eventId)
                val now = System.currentTimeMillis()
                localDao.upsert(
                    LocalCountdownEventEntity(
                        id = eventId,
                        title = cleanTitle,
                        targetEpochMillis = targetEpochMillis,
                        iconKey = iconOption.key,
                        recurrence = recurrence.key,
                        reminderOffsetMinutes = cleanReminder,
                        notes = cleanNotes.takeIf { it.isNotEmpty() },
                        createdAtMillis = existing?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                )
                return Result.success(Unit)
            }

            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("events")
                .document(eventId)

            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "targetEpochMillis" to targetEpochMillis,
                "iconKey" to iconOption.key,
                "recurrence" to recurrence.key,
                "reminderOffsetMinutes" to (cleanReminder ?: FieldValue.delete()),
                "notes" to if (cleanNotes.isEmpty()) FieldValue.delete() else cleanNotes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isLocalMode) {
                handleFirestoreError(
                    e,
                    OperationType.UPDATE,
                    "users/${auth.currentUser?.uid ?: "unauthenticated"}/events/$eventId"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(isLocalMode: Boolean, eventId: String): Result<Unit> {
        return try {
            require(eventId.isNotBlank()) { "Event ID must not be blank." }
            if (isLocalMode) {
                localDao.deleteById(eventId)
                CountdownNotificationScheduler.cancelForEventId(appContext, eventId)
                return Result.success(Unit)
            }

            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("events")
                .document(eventId)
            docRef.delete().await()
            CountdownNotificationScheduler.cancelForEventId(appContext, eventId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isLocalMode) {
                handleFirestoreError(
                    e,
                    OperationType.DELETE,
                    "users/${auth.currentUser?.uid ?: "unauthenticated"}/events/$eventId"
                )
            }
            Result.failure(e)
        }
    }

    /**
     * Copies current cloud events into local Room SQLite so the user keeps all of their
     * countdowns when switching from Cloud Sync to Local Only mode.
     */
    suspend fun saveEventsToLocalDatabase(events: List<CountdownEvent>) {
        if (events.isEmpty()) return
        val now = System.currentTimeMillis()
        localDao.upsertAll(events.map { LocalCountdownEventEntity.fromCountdownEvent(it, now) })
    }

    /**
     * Migrates any locally created Room events up to the signed-in user's Firestore collection,
     * preserving exact event IDs so pinned home screen widgets remain linked seamlessly.
     */
    suspend fun migrateLocalEventsToCloud(userId: String): Result<Int> {
        return try {
            val uid = requireUserId()
            require(uid == userId) { "Authenticated user mismatch during cloud migration." }
            val localEvents = localDao.getAllOnce()
            if (localEvents.isEmpty()) return Result.success(0)

            var uploadedCount = 0
            val eventsCol = db.collection("users").document(uid).collection("events")
            for (entity in localEvents) {
                val safeId = entity.id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                    .take(128)
                    .ifBlank { UUID.randomUUID().toString() }
                val docRef = eventsCol.document(safeId)
                val existingDoc = docRef.get().await()
                if (!existingDoc.exists()) {
                    val payload = mapOf(
                        "userId" to uid,
                        "title" to entity.title.trim().take(80).ifBlank { "Event" },
                        "targetEpochMillis" to entity.targetEpochMillis.coerceIn(0L, 4102444800000L),
                        "iconKey" to EventIconOption.fromKey(entity.iconKey).key,
                        "recurrence" to RecurrenceType.fromKey(entity.recurrence).key,
                        "reminderOffsetMinutes" to entity.reminderOffsetMinutes?.takeIf { it in 0L..525600L },
                        "notes" to entity.notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    docRef.set(payload).await()
                    uploadedCount++
                }
            }
            localDao.deleteAll()
            Result.success(uploadedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/events")
            Result.failure(e)
        }
    }

    fun triggerWidgetRefresh() {
        WidgetSnapshotStore.triggerAllWidgetUpdates(appContext)
    }

    private fun validateFields(
        cleanTitle: String,
        targetEpochMillis: Long,
        cleanReminder: Long?,
        cleanNotes: String?
    ) {
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= 80) {
            "Title must be between 1 and 80 characters."
        }
        require(targetEpochMillis in 0L..4102444800000L) {
            "Target date is out of supported range."
        }
        if (cleanReminder != null) {
            require(cleanReminder in 0L..525600L) {
                "Reminder offset must be between 0 minutes and 1 year."
            }
        }
        if (cleanNotes != null) {
            require(cleanNotes.length <= 300) { "Notes must be 300 characters or fewer." }
        }
    }
}
