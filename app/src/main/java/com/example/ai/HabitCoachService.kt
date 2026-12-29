package com.example.ai

import android.util.Log
import com.example.data.HabitCategory
import com.example.data.HabitColor
import com.example.data.HabitDraft
import com.example.data.TimeOfDaySlot
import com.example.ui.DailyOverview
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "HabitCoachService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class HabitCoachService {

    private val coachSystemInstruction = content {
        text(
            "You are a calm, practical, encouraging daily habit coach inside the Better Everyday app. " +
                "Give concise, actionable advice tailored to the user's real habit data and streaks. " +
                "Keep replies warm, grounded, and easy to scan (short paragraphs or 2-4 crisp bullet points). " +
                "Avoid hype, guilt, or medical diagnoses."
        )
    }

    private fun createCoachingModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coachSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryCoachingModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        createCoachingModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackCoachingModel by lazy {
        createCoachingModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val suggestionsSchema = Schema.obj(
        properties = mapOf(
            "habits" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short habit name under 50 characters"),
                        "category" to Schema.enumeration(
                            values = HabitCategory.entries.map { it.name },
                            description = "Habit category",
                        ),
                        "timeOfDay" to Schema.enumeration(
                            values = TimeOfDaySlot.entries.map { it.name },
                            description = "Best time of day",
                        ),
                        "targetCount" to Schema.integer(description = "Daily target count between 1 and 12"),
                        "unit" to Schema.string(description = "Short unit like min, pages, glasses, walk"),
                        "reminderNote" to Schema.string(description = "Short cue under 80 characters"),
                        "colorKey" to Schema.enumeration(
                            values = HabitColor.entries.map { it.name },
                            description = "Accent color token",
                        ),
                    ),
                ),
                description = "3 practical, personalized daily habits",
            ),
        ),
    )

    private fun createSuggestionsModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coachSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = suggestionsSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primarySuggestionsModel by lazy {
        createSuggestionsModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackSuggestionsModel by lazy {
        createSuggestionsModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamCoachingAdvice(
        userPrompt: String,
        overview: DailyOverview,
        selectedDateKey: String,
        onChunk: (String) -> Unit,
    ): String {
        val contextSummary = buildOverviewContext(overview, selectedDateKey)
        val fullPrompt = "$contextSummary\n\nUser question: $userPrompt"

        return runWithFallback(
            primary = primaryCoachingModel,
            fallback = fallbackCoachingModel,
        ) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun suggestHabits(
        focusGoal: String,
        overview: DailyOverview,
        selectedDateKey: String,
    ): List<HabitDraft> {
        val contextSummary = buildOverviewContext(overview, selectedDateKey)
        val goalText = focusGoal.trim().ifEmpty { "build balanced daily energy, focus, and calm" }
        val prompt = "$contextSummary\n\nSuggest 3 new practical daily habits (not duplicates of existing ones) to help the user: $goalText"

        val jsonString = runWithFallback(
            primary = primarySuggestionsModel,
            fallback = fallbackSuggestionsModel,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty suggestion list.")
        }

        val root = JSONObject(jsonString)
        val habitsArray = root.getJSONArray("habits")
        return (0 until habitsArray.length()).map { index ->
            val obj = habitsArray.getJSONObject(index)
            HabitDraft(
                title = obj.getString("title").trim().take(80),
                category = HabitCategory.safeParse(obj.optString("category", HabitCategory.ROUTINE.name)),
                timeOfDay = TimeOfDaySlot.safeParse(obj.optString("timeOfDay", TimeOfDaySlot.ANYTIME.name)),
                targetCount = obj.optInt("targetCount", 1).coerceIn(1, 50),
                unit = obj.optString("unit", "").trim().take(20),
                reminderNote = obj.optString("reminderNote", "").trim().take(160).takeIf { it.isNotEmpty() },
                color = HabitColor.safeParse(obj.optString("colorKey", HabitColor.SAGE.name)),
            )
        }
    }

    private fun buildOverviewContext(overview: DailyOverview, dateKey: String): String {
        val active = overview.activeHabits
        val doneToday = overview.completedCountForDate(dateKey)
        val ratePct = (overview.sevenDayConsistencyRate() * 100).toInt()
        val reflection = overview.reflectionFor(dateKey)

        val habitsText = if (active.isEmpty()) {
            "None yet."
        } else {
            active.joinToString("\n") { h ->
                val log = overview.logFor(h.id, dateKey)
                val status = if (log?.completed == true) "done" else "pending (${log?.countInt ?: 0}/${h.targetInt})"
                "- ${h.title} [${h.parsedCategory.label}, ${h.parsedTimeOfDay.label}, streak: ${h.currentStreak}d, today: $status]"
            }
        }

        val reflectionLine = reflection?.let {
            "Today's reflection mood: ${it.parsedMood.label}, small win: \"${it.winText}\""
        } ?: "No reflection logged yet today."

        return """
            |User habit snapshot ($dateKey):
            |Completed today: $doneToday / ${active.size}
            |7-day consistency rate: $ratePct%
            |Best streak: ${overview.bestStreakAcrossHabits} days
            |Total check-ins: ${overview.totalCompletedCheckIns}
            |Active habits:
            |$habitsText
            |$reflectionLine
        """.trimMargin()
    }
}
