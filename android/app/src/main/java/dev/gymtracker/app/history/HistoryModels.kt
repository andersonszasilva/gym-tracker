package dev.gymtracker.app.history

import dev.gymtracker.app.plan.ExerciseRef
import dev.gymtracker.app.workout.PreviousSet
import kotlinx.serialization.Serializable

/** Linha do histórico de treinos (F4.1). Volume e séries sem aquecimento. */
@Serializable
data class SessionSummary(
    val id: String,
    val planId: String? = null,
    val title: String,
    val status: String,
    val startedAt: String,
    val finishedAt: String? = null,
    val durationSeconds: Long? = null,
    val exerciseCount: Int = 0,
    val setCount: Int = 0,
    val volumeKg: Double = 0.0,
    val muscleGroups: List<String> = emptyList(),
)

/** Uma sessão no histórico do exercício (F1.5 / F4.3). */
@Serializable
data class ExerciseHistoryPoint(
    val sessionId: String,
    val title: String,
    val finishedAt: String,
    val maxWeightKg: Double? = null,
    val bestEstimated1rmKg: Double? = null,
    val volumeKg: Double = 0.0,
    val totalReps: Int = 0,
    val sets: List<PreviousSet> = emptyList(),
)

/** Marca pessoal: `value` é a métrica (kg ou reps); `weightKg`/`reps` a série que a gerou. */
@Serializable
data class RecordMark(
    val value: Double,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val sessionId: String,
    val achievedAt: String,
)

@Serializable
data class ExerciseRecords(
    val exerciseId: String,
    val maxWeight: RecordMark? = null,
    val maxEstimated1rm: RecordMark? = null,
    val maxSessionVolume: RecordMark? = null,
    val repsAtWeight: List<RecordMark> = emptyList(),
) {
    val isEmpty: Boolean get() = maxWeight == null && maxSessionVolume == null && repsAtWeight.isEmpty()
}

@Serializable
data class ExerciseMetrics(
    val maxWeightKg: Double? = null,
    val volumeKg: Double = 0.0,
    val setCount: Int = 0,
    val totalReps: Int = 0,
)

@Serializable
data class ExerciseComparison(
    val exercise: ExerciseRef,
    val current: ExerciseMetrics,
    val previous: ExerciseMetrics? = null,
    val maxWeightDeltaKg: Double? = null,
    val volumeDeltaKg: Double? = null,
)

/** Comparação com a sessão anterior da mesma ficha (F4.4); `previous*` nulos se não houver. */
@Serializable
data class SessionComparison(
    val sessionId: String,
    val previousSessionId: String? = null,
    val previousFinishedAt: String? = null,
    val volumeKg: Double = 0.0,
    val previousVolumeKg: Double? = null,
    val volumeDeltaKg: Double? = null,
    val durationSeconds: Long? = null,
    val previousDurationSeconds: Long? = null,
    val exercises: List<ExerciseComparison> = emptyList(),
    val missing: List<ExerciseRef> = emptyList(),
) {
    fun forExercise(exerciseId: String): ExerciseComparison? = exercises.find { it.exercise.id == exerciseId }
}
