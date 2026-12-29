package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentOcean
import com.example.ui.theme.AccentPlum
import com.example.ui.theme.AccentSage
import com.example.ui.theme.AccentSlate
import com.example.ui.theme.AccentTerracotta
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class HabitCategory(val label: String) {
    HEALTH("Health"),
    MIND("Mind"),
    FOCUS("Focus"),
    FITNESS("Fitness"),
    ROUTINE("Routine");

    companion object {
        fun safeParse(raw: String): HabitCategory =
            entries.firstOrNull { it.name == raw } ?: ROUTINE
    }
}

enum class TimeOfDaySlot(val label: String, val sortOrder: Int) {
    MORNING("Morning", 0),
    AFTERNOON("Afternoon", 1),
    EVENING("Evening", 2),
    ANYTIME("Anytime", 3);

    companion object {
        fun safeParse(raw: String): TimeOfDaySlot =
            entries.firstOrNull { it.name == raw } ?: ANYTIME
    }
}

enum class HabitColor(val label: String, val color: Color) {
    SAGE("Sage", AccentSage),
    TERRACOTTA("Terracotta", AccentTerracotta),
    SLATE("Slate", AccentSlate),
    OCEAN("Ocean", AccentOcean),
    PLUM("Plum", AccentPlum),
    AMBER("Amber", AccentAmber);

    companion object {
        fun safeParse(raw: String): HabitColor =
            entries.firstOrNull { it.name == raw } ?: SAGE
    }
}

enum class MoodLevel(val label: String, val shortTag: String) {
    GREAT("Great", "Energized"),
    GOOD("Good", "Calm"),
    STEADY("Steady", "Focused"),
    LOW("Low", "Restful");

    companion object {
        fun safeParse(raw: String): MoodLevel =
            entries.firstOrNull { it.name == raw } ?: GOOD
    }
}

@Keep
@IgnoreExtraProperties
data class Habit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = HabitCategory.ROUTINE.name,
    val timeOfDay: String = TimeOfDaySlot.ANYTIME.name,
    val targetCount: Long = 1L,
    val unit: String = "",
    val reminderNote: String? = null,
    val colorKey: String = HabitColor.SAGE.name,
    val archived: Boolean = false,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: HabitCategory get() = HabitCategory.safeParse(category)
    val parsedTimeOfDay: TimeOfDaySlot get() = TimeOfDaySlot.safeParse(timeOfDay)
    val parsedColor: HabitColor get() = HabitColor.safeParse(colorKey)
    val targetInt: Int get() = targetCount.toInt().coerceIn(1, 50)
}

@Keep
@IgnoreExtraProperties
data class HabitLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val habitId: String = "",
    val dateKey: String = "",
    val completedCount: Long = 0L,
    val targetCount: Long = 1L,
    val completed: Boolean = false,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val countInt: Int get() = completedCount.toInt().coerceAtLeast(0)
    val targetInt: Int get() = targetCount.toInt().coerceIn(1, 50)
}

@Keep
@IgnoreExtraProperties
data class DailyReflection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val mood: String = MoodLevel.GOOD.name,
    val winText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedMood: MoodLevel get() = MoodLevel.safeParse(mood)
}

data class HabitDraft(
    val title: String,
    val category: HabitCategory,
    val timeOfDay: TimeOfDaySlot,
    val targetCount: Int,
    val unit: String,
    val reminderNote: String?,
    val color: HabitColor,
)

val STARTER_HABITS = listOf(
    HabitDraft(
        title = "Drink morning water",
        category = HabitCategory.HEALTH,
        timeOfDay = TimeOfDaySlot.MORNING,
        targetCount = 4,
        unit = "glasses",
        reminderNote = "Start with one full glass after waking",
        color = HabitColor.OCEAN,
    ),
    HabitDraft(
        title = "15-minute outdoor walk",
        category = HabitCategory.FITNESS,
        timeOfDay = TimeOfDaySlot.MORNING,
        targetCount = 1,
        unit = "walk",
        reminderNote = "Fresh air and sunlight before checking email",
        color = HabitColor.SAGE,
    ),
    HabitDraft(
        title = "Deep focus session",
        category = HabitCategory.FOCUS,
        timeOfDay = TimeOfDaySlot.AFTERNOON,
        targetCount = 2,
        unit = "blocks",
        reminderNote = "25 minutes distraction-free",
        color = HabitColor.TERRACOTTA,
    ),
    HabitDraft(
        title = "Read 10 pages",
        category = HabitCategory.MIND,
        timeOfDay = TimeOfDaySlot.EVENING,
        targetCount = 1,
        unit = "session",
        reminderNote = "Keep a book on the nightstand",
        color = HabitColor.PLUM,
    ),
)
