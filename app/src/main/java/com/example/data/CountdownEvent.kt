package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CountdownEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val targetEpochMillis: Long = 0L,
    val iconKey: String = EventIconOption.CALENDAR.key,
    val recurrence: String = RecurrenceType.NONE.key,
    val reminderOffsetMinutes: Long? = null,
    val notes: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val recurrenceType: RecurrenceType
        get() = RecurrenceType.fromKey(recurrence)

    val iconOption: EventIconOption
        get() = EventIconOption.fromKey(iconKey)

    val hasReminder: Boolean
        get() = reminderOffsetMinutes != null && reminderOffsetMinutes >= 0L
}

enum class ReminderPreset(val label: String, val offsetMinutes: Long?) {
    NONE("No reminder", null),
    AT_TIME("At event time", 0L),
    MIN_15("15 min before", 15L),
    HOUR_1("1 hour before", 60L),
    DAY_1("1 day before", 1_440L),
    DAYS_3("3 days before", 4_320L),
    WEEK_1("1 week before", 10_080L)
}

enum class RecurrenceType(val key: String, val label: String, val shortBadge: String) {
    NONE("none", "Does not repeat", ""),
    DAILY("daily", "Daily", "DAILY"),
    WEEKLY("weekly", "Weekly", "WEEKLY"),
    BIWEEKLY("biweekly", "Every 2 weeks", "2 WEEKS"),
    MONTHLY("monthly", "Monthly", "MONTHLY"),
    YEARLY("yearly", "Yearly", "YEARLY");

    companion object {
        fun fromKey(raw: String?): RecurrenceType =
            entries.firstOrNull { it.key == raw } ?: NONE
    }
}

enum class EventIconOption(
    val key: String,
    val label: String,
    @DrawableRes val drawableRes: Int
) {
    PAYDAY("payday", "Payday", R.drawable.ic_event_payday),
    BILL("bill", "Bills", R.drawable.ic_event_bill),
    CAR("car", "Vehicle", R.drawable.ic_event_car),
    WRENCH("wrench", "Service", R.drawable.ic_event_wrench),
    CRESCENT("crescent", "Crescent", R.drawable.ic_event_crescent),
    SHIELD("shield", "Renewal", R.drawable.ic_event_shield),
    CELEBRATION("celebration", "Party", R.drawable.ic_event_celebration),
    TRAVEL("travel", "Travel", R.drawable.ic_event_travel),
    WORK("work", "Work", R.drawable.ic_event_work),
    HOME("home", "Home", R.drawable.ic_event_home),
    CALENDAR("calendar", "Date", R.drawable.ic_event_calendar),
    BELL("bell", "Alert", R.drawable.ic_event_bell),
    FITNESS("fitness", "Fitness", R.drawable.ic_event_fitness),
    TROPHY("trophy", "Sports", R.drawable.ic_event_trophy),
    EDUCATION("education", "Study", R.drawable.ic_event_education),
    BOOK("book", "Reading", R.drawable.ic_event_book),
    STAR("star", "Milestone", R.drawable.ic_event_star),
    GIFT("gift", "Birthday", R.drawable.ic_event_gift),
    HEART("heart", "Anniversary", R.drawable.ic_event_heart),
    MUSIC("music", "Concert", R.drawable.ic_event_music),
    COFFEE("coffee", "Coffee", R.drawable.ic_event_coffee),
    GAME("game", "Gaming", R.drawable.ic_event_game),
    BAG("bag", "Bag", R.drawable.ic_event_bag),
    PET("pet", "Pets", R.drawable.ic_event_pet),
    LAPTOP("laptop", "Tech", R.drawable.ic_event_laptop),
    PHONE("phone", "Phone", R.drawable.ic_event_phone),
    CAMERA("camera", "Photo", R.drawable.ic_event_camera),
    MEDICAL("medical", "Health", R.drawable.ic_event_medical);

    companion object {
        fun fromKey(raw: String?): EventIconOption =
            entries.firstOrNull { it.key == raw } ?: CALENDAR
    }
}

enum class SortOption(val key: String, val label: String) {
    SOONEST("soonest", "Soonest first"),
    FURTHEST("furthest", "Furthest first"),
    TITLE_ASC("title_asc", "Name (A–Z)");

    companion object {
        fun fromKey(raw: String?): SortOption =
            entries.firstOrNull { it.key == raw } ?: SOONEST
    }
}

enum class FilterOption(val key: String, val label: String) {
    ALL("all", "All events"),
    UPCOMING("upcoming", "Upcoming only"),
    RECURRING("recurring", "Recurring only"),
    PAST("past", "Past count-ups");

    companion object {
        fun fromKey(raw: String?): FilterOption =
            entries.firstOrNull { it.key == raw } ?: ALL
    }
}
