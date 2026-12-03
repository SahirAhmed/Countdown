package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.CountdownEvent
import com.example.data.EventIconOption
import com.example.data.RecurrenceType

@Entity(tableName = "local_countdown_events")
data class LocalCountdownEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val targetEpochMillis: Long,
    val iconKey: String,
    val recurrence: String,
    val reminderOffsetMinutes: Long?,
    val notes: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toCountdownEvent(): CountdownEvent = CountdownEvent(
        id = id,
        userId = LOCAL_USER_ID,
        title = title,
        targetEpochMillis = targetEpochMillis,
        iconKey = EventIconOption.fromKey(iconKey).key,
        recurrence = RecurrenceType.fromKey(recurrence).key,
        reminderOffsetMinutes = reminderOffsetMinutes?.takeIf { it >= 0L },
        notes = notes?.takeIf { it.isNotBlank() }
    )

    companion object {
        const val LOCAL_USER_ID = "local_device"

        fun fromCountdownEvent(
            event: CountdownEvent,
            nowMillis: Long = System.currentTimeMillis()
        ): LocalCountdownEventEntity = LocalCountdownEventEntity(
            id = event.id,
            title = event.title,
            targetEpochMillis = event.targetEpochMillis,
            iconKey = event.iconOption.key,
            recurrence = event.recurrenceType.key,
            reminderOffsetMinutes = event.reminderOffsetMinutes?.takeIf { it >= 0L },
            notes = event.notes?.takeIf { it.isNotBlank() },
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }
}
