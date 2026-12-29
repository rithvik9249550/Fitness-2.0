package com.example.data

import android.content.Context
import com.example.R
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
import kotlinx.coroutines.tasks.await

class HabitRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before syncing habits.")
        check(uid == expectedUserId) { "Signed-in account changed; action cancelled." }
        return uid
    }

    private fun habitsCollection(userId: String) =
        db.collection("users").document(userId).collection("habits")

    private fun logsCollection(userId: String) =
        db.collection("users").document(userId).collection("habit_logs")

    private fun reflectionsCollection(userId: String) =
        db.collection("users").document(userId).collection("reflections")

    fun observeHabits(userId: String): Flow<List<Habit>> = flow {
        requireUserId(userId)
        val path = "users/$userId/habits"
        emitAll(
            habitsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Habit::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val loggable = firestoreError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHabitLogs(userId: String): Flow<List<HabitLog>> = flow {
        requireUserId(userId)
        val path = "users/$userId/habit_logs"
        emitAll(
            logsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HabitLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val loggable = firestoreError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeReflections(userId: String): Flow<List<DailyReflection>> = flow {
        requireUserId(userId)
        val path = "users/$userId/reflections"
        emitAll(
            reflectionsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyReflection::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val loggable = firestoreError ?: (error as? Exception)
                    if (loggable != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(loggable, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addHabit(userId: String, draft: HabitDraft): Result<String> {
        var docPath = "users/$userId/habits"
        return try {
            val uid = requireUserId(userId)
            val title = draft.title.trim()
            require(title.isNotEmpty() && title.length <= 80) {
                "Habit name must be between 1 and 80 characters."
            }
            val unit = draft.unit.trim().take(20)
            val target = draft.targetCount.coerceIn(1, 50).toLong()
            val note = draft.reminderNote?.trim()?.take(160)?.takeIf { it.isNotEmpty() }

            val docRef = habitsCollection(uid).document()
            docPath = docRef.path

            @Suppress("UNCHECKED_CAST")
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to title,
                "category" to draft.category.name,
                "timeOfDay" to draft.timeOfDay.name,
                "targetCount" to target,
                "unit" to unit,
                "reminderNote" to note,
                "colorKey" to draft.color.name,
                "archived" to false,
                "currentStreak" to 0L,
                "bestStreak" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addStarterHabits(userId: String, templates: List<HabitDraft>): Result<Unit> {
        val batchPath = "users/$userId/habits"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            templates.forEach { draft ->
                val docRef = habitsCollection(uid).document()
                val note = draft.reminderNote?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
                @Suppress("UNCHECKED_CAST")
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "title" to draft.title.trim().take(80),
                    "category" to draft.category.name,
                    "timeOfDay" to draft.timeOfDay.name,
                    "targetCount" to draft.targetCount.coerceIn(1, 50).toLong(),
                    "unit" to draft.unit.trim().take(20),
                    "reminderNote" to note,
                    "colorKey" to draft.color.name,
                    "archived" to false,
                    "currentStreak" to 0L,
                    "bestStreak" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null } as Map<String, Any>
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, batchPath)
            Result.failure(e)
        }
    }

    suspend fun updateHabit(
        userId: String,
        habitId: String,
        draft: HabitDraft,
        archived: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUserId(userId)
            require(habitId.isNotBlank()) { "Invalid habit ID." }
            val title = draft.title.trim()
            require(title.isNotEmpty() && title.length <= 80) {
                "Habit name must be between 1 and 80 characters."
            }
            val unit = draft.unit.trim().take(20)
            val target = draft.targetCount.coerceIn(1, 50).toLong()
            val note = draft.reminderNote?.trim()?.take(160)?.takeIf { it.isNotEmpty() }

            val updates = mutableMapOf<String, Any>(
                "title" to title,
                "category" to draft.category.name,
                "timeOfDay" to draft.timeOfDay.name,
                "targetCount" to target,
                "unit" to unit,
                "colorKey" to draft.color.name,
                "archived" to archived,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (note != null) {
                updates["reminderNote"] = note
            } else {
                updates["reminderNote"] = FieldValue.delete()
            }

            habitsCollection(uid).document(habitId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setHabitArchived(
        userId: String,
        habitId: String,
        archived: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUserId(userId)
            require(habitId.isNotBlank()) { "Invalid habit ID." }
            habitsCollection(uid).document(habitId)
                .update(
                    mapOf(
                        "archived" to archived,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHabit(userId: String, habitId: String): Result<Unit> {
        val docPath = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUserId(userId)
            require(habitId.isNotBlank()) { "Invalid habit ID." }
            val matchingLogs = logsCollection(uid)
                .whereEqualTo("habitId", habitId)
                .get()
                .await()

            val batch = db.batch()
            matchingLogs.documents.forEach { batch.delete(it.reference) }
            batch.delete(habitsCollection(uid).document(habitId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setHabitLogCount(
        userId: String,
        habit: Habit,
        dateKey: String,
        newCount: Int,
        existingLogsForHabit: List<HabitLog>,
    ): Result<Unit> {
        val logId = DateUtils.logDocId(habit.id, dateKey)
        val docPath = "users/$userId/habit_logs/$logId"
        return try {
            val uid = requireUserId(userId)
            require(habit.id.isNotBlank()) { "Invalid habit ID." }
            val clampedCount = newCount.coerceIn(0, 500)
            val target = habit.targetInt
            val completed = clampedCount >= target

            val logRef = logsCollection(uid).document(logId)
            val existingDoc = logRef.get().await()

            if (existingDoc.exists()) {
                logRef.update(
                    mapOf(
                        "completedCount" to clampedCount.toLong(),
                        "targetCount" to target.toLong(),
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val payload = mapOf<String, Any>(
                    "userId" to uid,
                    "habitId" to habit.id,
                    "dateKey" to dateKey,
                    "completedCount" to clampedCount.toLong(),
                    "targetCount" to target.toLong(),
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                logRef.set(payload).await()
            }

            // Recompute streaks from known logs plus this updated date
            val completedDates = existingLogsForHabit
                .filter { it.dateKey != dateKey && it.completed }
                .map { it.dateKey }
                .toMutableSet()
            if (completed) {
                completedDates.add(dateKey)
            }
            val (currentStreak, bestStreak) = DateUtils.computeStreaks(completedDates)
            if (currentStreak != habit.currentStreak || bestStreak != habit.bestStreak) {
                habitsCollection(uid).document(habit.id)
                    .update(
                        mapOf(
                            "currentStreak" to currentStreak,
                            "bestStreak" to maxOf(bestStreak, habit.bestStreak),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveReflection(
        userId: String,
        dateKey: String,
        mood: MoodLevel,
        winText: String,
    ): Result<Unit> {
        val docPath = "users/$userId/reflections/$dateKey"
        return try {
            val uid = requireUserId(userId)
            val cleanedWin = winText.trim().take(280)
            val docRef = reflectionsCollection(uid).document(dateKey)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "mood" to mood.name,
                        "winText" to cleanedWin,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val payload = mapOf<String, Any>(
                    "userId" to uid,
                    "dateKey" to dateKey,
                    "mood" to mood.name,
                    "winText" to cleanedWin,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
