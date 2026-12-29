package dev.gymtracker.app.workout

import dev.gymtracker.app.plan.ExerciseRef
import kotlinx.serialization.Serializable

/** Treino (sessão). Datas em ISO-8601 (UTC), como a API envia. */
@Serializable
data class SessionDetail(
    val id: String,
    val planId: String? = null,
    val title: String,
    val status: String,
    val startedAt: String,
    val finishedAt: String? = null,
    val durationSeconds: Long? = null,
    /** Em andamento há mais de 12 h: provavelmente esquecido aberto. */
    val stale: Boolean = false,
    val notes: String? = null,
    val volumeKg: Double = 0.0,
    val exercises: List<SessionEntry> = emptyList(),
) {
    val inProgress: Boolean get() = status == "IN_PROGRESS"
    val setCount: Int get() = exercises.sumOf { e -> e.sets.size }
}

/** Exercício dentro do treino. */
@Serializable
data class SessionEntry(
    val id: String,
    val position: Int,
    val exercise: ExerciseRef,
    val planItemId: String? = null,
    val targetSets: Int? = null,
    val targetRepsMin: Int? = null,
    val targetRepsMax: Int? = null,
    val restSeconds: Int,
    val planNotes: String? = null,
    val notes: String? = null,
    val volumeKg: Double = 0.0,
    val sets: List<SetEntry> = emptyList(),
    /** Última vez que o exercício foi feito (F3.5); nulo se nunca. */
    val previous: Previous? = null,
)

@Serializable
data class SetEntry(
    val id: String,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val warmup: Boolean = false,
    val completedAt: String? = null,
)

@Serializable
data class Previous(val sessionId: String, val finishedAt: String, val sets: List<PreviousSet>)

@Serializable
data class PreviousSet(val setNumber: Int, val weightKg: Double, val reps: Int, val warmup: Boolean = false)

/** Resposta do registro de série. */
@Serializable
data class SetResult(
    val id: String,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val warmup: Boolean = false,
    val restSeconds: Int,
    val newRecords: List<String> = emptyList(),
)

@Serializable
data class StartInput(val planId: String? = null)

@Serializable
data class SetInput(val weightKg: Double, val reps: Int, val warmup: Boolean)

@Serializable
data class AddExerciseInput(val exerciseId: String)

/** Campos nulos não mudam. */
@Serializable
data class UpdateEntryInput(val exerciseId: String? = null, val restSeconds: Int? = null, val notes: String? = null)

@Serializable
data class NotesInput(val notes: String)
