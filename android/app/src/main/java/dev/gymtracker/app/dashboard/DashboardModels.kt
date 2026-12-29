package dev.gymtracker.app.dashboard

import dev.gymtracker.app.history.ExerciseHistoryPoint
import kotlinx.serialization.Serializable

/** F5.1. Datas `from`/`to` são dias locais (aaaa-mm-dd). */
@Serializable
data class StatsSummary(
    val from: String,
    val to: String,
    val sessions: Int = 0,
    val totalSessions: Int = 0,
    val activeDays: Int = 0,
    val sets: Int = 0,
    val reps: Int = 0,
    val volumeKg: Double = 0.0,
    val averageDurationSeconds: Long? = null,
)

/** Uma semana (começa na segunda) ou mês. */
@Serializable
data class PeriodPoint(val periodStart: String, val sessions: Int = 0, val sets: Int = 0, val volumeKg: Double = 0.0)

@Serializable
data class PeriodSeries(val granularity: String, val from: String, val to: String, val points: List<PeriodPoint> = emptyList())

@Serializable
data class MuscleGroupShare(val muscleGroup: String, val label: String, val sets: Int, val volumeKg: Double = 0.0)

@Serializable
data class StatsExerciseRef(val id: String, val name: String, val muscleGroup: String, val equipment: String)

@Serializable
data class ProgressionPoint(
    val date: String,
    val sessionId: String,
    val maxWeightKg: Double? = null,
    val bestEstimated1rmKg: Double? = null,
)

@Serializable
data class ExerciseProgression(val exercise: StatsExerciseRef, val sessions: Int = 0, val points: List<ProgressionPoint> = emptyList()) {

    /** Mesmo formato do histórico do exercício, para reaproveitar o gráfico (meio-dia local evita trocar o dia). */
    fun asHistoryPoints(): List<ExerciseHistoryPoint> = points.map {
        ExerciseHistoryPoint(
            sessionId = it.sessionId,
            title = exercise.name,
            finishedAt = java.time.LocalDate.parse(it.date).atTime(12, 0)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toString(),
            maxWeightKg = it.maxWeightKg,
            bestEstimated1rmKg = it.bestEstimated1rmKg,
        )
    }
}
