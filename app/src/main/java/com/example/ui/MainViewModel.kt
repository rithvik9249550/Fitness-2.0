package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DailyReflection
import com.example.data.DateUtils
import com.example.data.Habit
import com.example.data.HabitDraft
import com.example.data.HabitLog
import com.example.data.HabitRepository
import com.example.data.MoodLevel
import com.example.data.STARTER_HABITS
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DailyOverview(
    val habits: List<Habit>,
    val logs: List<HabitLog>,
    val reflections: List<DailyReflection>,
) {
    val activeHabits: List<Habit>
        get() = habits.filter { !it.archived }
            .sortedWith(compareBy({ it.parsedTimeOfDay.sortOrder }, { it.title.lowercase() }))

    val archivedHabits: List<Habit>
        get() = habits.filter { it.archived }.sortedBy { it.title.lowercase() }

    fun logFor(habitId: String, dateKey: String): HabitLog? =
        logs.firstOrNull { it.habitId == habitId && it.dateKey == dateKey }

    fun logsForHabit(habitId: String): List<HabitLog> =
        logs.filter { it.habitId == habitId }

    fun reflectionFor(dateKey: String): DailyReflection? =
        reflections.firstOrNull { it.dateKey == dateKey }

    fun completedCountForDate(dateKey: String): Int {
        val activeIds = activeHabits.map { it.id }.toSet()
        return logs.count { it.dateKey == dateKey && it.completed && it.habitId in activeIds }
    }

    fun completionRatioForDate(dateKey: String): Float {
        val total = activeHabits.size
        if (total == 0) return 0f
        return (completedCountForDate(dateKey).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    val bestStreakAcrossHabits: Long
        get() = habits.maxOfOrNull { maxOf(it.currentStreak, it.bestStreak) } ?: 0L

    val totalCompletedCheckIns: Int
        get() = logs.count { it.completed }

    fun sevenDayConsistencyRate(): Float {
        val active = activeHabits
        if (active.isEmpty()) return 0f
        val days = DateUtils.lastNDaysKeys(7)
        val totalPossible = active.size * days.size
        val activeIds = active.map { it.id }.toSet()
        val done = logs.count { it.dateKey in days && it.completed && it.habitId in activeIds }
        return (done.toFloat() / totalPossible.toFloat()).coerceIn(0f, 1f)
    }
}

class MainViewModel(
    private val repository: HabitRepository,
    val currentUserId: String,
) : ViewModel() {

    private val _selectedDateKey = MutableStateFlow(DateUtils.todayKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val overviewState: StateFlow<UiState<DailyOverview>> = combine(
        repository.observeHabits(currentUserId),
        repository.observeHabitLogs(currentUserId),
        repository.observeReflections(currentUserId),
    ) { habits, logs, reflections ->
        DailyOverview(habits = habits, logs = logs, reflections = reflections)
    }
        .map<DailyOverview, UiState<DailyOverview>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing habits overview", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Couldn't load your habits right now."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun addHabit(draft: HabitDraft, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addHabit(currentUserId, draft)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Added \"${draft.title.trim()}\"")
                onComplete(true)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't add habit. Please try again.")
                onComplete(false)
            }
        }
    }

    fun addStarterHabits() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addStarterHabits(currentUserId, STARTER_HABITS)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Added 4 starter habits")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't add starter habits.")
            }
        }
    }

    fun updateHabit(
        habitId: String,
        draft: HabitDraft,
        archived: Boolean,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateHabit(currentUserId, habitId, draft, archived)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Updated \"${draft.title.trim()}\"")
                onComplete(true)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't save changes.")
                onComplete(false)
            }
        }
    }

    fun setHabitArchived(habit: Habit, archived: Boolean) {
        viewModelScope.launch {
            val result = repository.setHabitArchived(currentUserId, habit.id, archived)
            result.onSuccess {
                _messages.tryEmit(
                    if (archived) "Archived \"${habit.title}\"" else "Restored \"${habit.title}\""
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't update habit.")
            }
        }
    }

    fun deleteHabit(habit: Habit) {
        viewModelScope.launch {
            val result = repository.deleteHabit(currentUserId, habit.id)
            result.onSuccess {
                _messages.tryEmit("Deleted \"${habit.title}\"")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't delete habit.")
            }
        }
    }

    fun incrementHabit(habit: Habit, dateKey: String, existingLogs: List<HabitLog>) {
        val current = existingLogs.firstOrNull { it.dateKey == dateKey }?.countInt ?: 0
        val next = (current + 1).coerceAtMost(500)
        updateLogCount(habit, dateKey, next, existingLogs)
    }

    fun decrementHabit(habit: Habit, dateKey: String, existingLogs: List<HabitLog>) {
        val current = existingLogs.firstOrNull { it.dateKey == dateKey }?.countInt ?: 0
        val next = (current - 1).coerceAtLeast(0)
        updateLogCount(habit, dateKey, next, existingLogs)
    }

    fun toggleSingleHabit(habit: Habit, dateKey: String, existingLogs: List<HabitLog>) {
        val currentLog = existingLogs.firstOrNull { it.dateKey == dateKey }
        val isDone = currentLog?.completed == true
        val nextCount = if (isDone) 0 else habit.targetInt
        updateLogCount(habit, dateKey, nextCount, existingLogs)
    }

    private fun updateLogCount(
        habit: Habit,
        dateKey: String,
        newCount: Int,
        existingLogsForHabit: List<HabitLog>,
    ) {
        viewModelScope.launch {
            val result = repository.setHabitLogCount(
                userId = currentUserId,
                habit = habit,
                dateKey = dateKey,
                newCount = newCount,
                existingLogsForHabit = existingLogsForHabit,
            )
            result.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't update progress.")
            }
        }
    }

    fun saveReflection(dateKey: String, mood: MoodLevel, winText: String) {
        viewModelScope.launch {
            val result = repository.saveReflection(currentUserId, dateKey, mood, winText)
            result.onSuccess {
                _messages.tryEmit("Daily reflection saved")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Couldn't save reflection.")
            }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
