package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.HabitCoachService
import com.example.data.HabitDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CoachAdviceState {
    data object Idle : CoachAdviceState
    data object Loading : CoachAdviceState
    data class Streaming(val text: String) : CoachAdviceState
    data class Success(val text: String) : CoachAdviceState
    data class Error(val message: String) : CoachAdviceState
}

sealed interface CoachSuggestionsState {
    data object Idle : CoachSuggestionsState
    data object Loading : CoachSuggestionsState
    data class Success(val drafts: List<HabitDraft>) : CoachSuggestionsState
    data class Error(val message: String) : CoachSuggestionsState
}

class CoachViewModel(
    private val coachService: HabitCoachService = HabitCoachService(),
) : ViewModel() {

    private val _adviceState = MutableStateFlow<CoachAdviceState>(CoachAdviceState.Idle)
    val adviceState: StateFlow<CoachAdviceState> = _adviceState.asStateFlow()

    private val _suggestionsState = MutableStateFlow<CoachSuggestionsState>(CoachSuggestionsState.Idle)
    val suggestionsState: StateFlow<CoachSuggestionsState> = _suggestionsState.asStateFlow()

    private val _addedTitles = MutableStateFlow<Set<String>>(emptySet())
    val addedTitles: StateFlow<Set<String>> = _addedTitles.asStateFlow()

    private var adviceJob: Job? = null
    private var suggestionsJob: Job? = null

    fun askCoach(
        prompt: String,
        overview: DailyOverview,
        selectedDateKey: String,
    ) {
        val cleanedPrompt = prompt.trim()
        if (cleanedPrompt.isEmpty()) return

        adviceJob?.cancel()
        adviceJob = viewModelScope.launch {
            _adviceState.value = CoachAdviceState.Loading
            try {
                val fullText = coachService.streamCoachingAdvice(
                    userPrompt = cleanedPrompt,
                    overview = overview,
                    selectedDateKey = selectedDateKey,
                    onChunk = { partial ->
                        _adviceState.value = CoachAdviceState.Streaming(partial)
                    },
                )
                if (fullText.isNotBlank()) {
                    _adviceState.value = CoachAdviceState.Success(fullText)
                } else {
                    _adviceState.value = CoachAdviceState.Error(
                        "Coach returned an empty reply. Please try again."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Coach streaming timed out", e)
                _adviceState.value = CoachAdviceState.Error(
                    "The coach took too long to respond. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coach generation failed", e)
                _adviceState.value = CoachAdviceState.Error(
                    e.localizedMessage ?: "Couldn't reach the habit coach right now."
                )
            }
        }
    }

    fun generateHabitSuggestions(
        focusGoal: String,
        overview: DailyOverview,
        selectedDateKey: String,
    ) {
        suggestionsJob?.cancel()
        suggestionsJob = viewModelScope.launch {
            _suggestionsState.value = CoachSuggestionsState.Loading
            _addedTitles.value = emptySet()
            try {
                val drafts = coachService.suggestHabits(
                    focusGoal = focusGoal,
                    overview = overview,
                    selectedDateKey = selectedDateKey,
                )
                if (drafts.isNotEmpty()) {
                    _suggestionsState.value = CoachSuggestionsState.Success(drafts)
                } else {
                    _suggestionsState.value = CoachSuggestionsState.Error(
                        "No suggestions were generated. Try another goal."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Habit suggestions timed out", e)
                _suggestionsState.value = CoachSuggestionsState.Error(
                    "Suggestion request timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Habit suggestions failed", e)
                _suggestionsState.value = CoachSuggestionsState.Error(
                    e.localizedMessage ?: "Couldn't generate habit ideas right now."
                )
            }
        }
    }

    fun markSuggestionAdded(title: String) {
        _addedTitles.value = _addedTitles.value + title
    }

    private companion object {
        const val TAG = "CoachViewModel"
    }
}
