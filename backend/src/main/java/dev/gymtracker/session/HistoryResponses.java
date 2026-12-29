package dev.gymtracker.session;

import dev.gymtracker.exercise.MuscleGroup;
import dev.gymtracker.session.SessionResponses.ExerciseRef;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Respostas do histórico e da evolução (F4). Métricas ignoram séries de aquecimento (regra 1). */
final class HistoryResponses {

	private HistoryResponses() {
	}

	/** Linha do histórico de treinos (F4.1). */
	record SessionSummary(
			UUID id,
			UUID planId,
			String title,
			SessionStatus status,
			Instant startedAt,
			Instant finishedAt,
			Long durationSeconds,
			int exerciseCount,
			int setCount,
			BigDecimal volumeKg,
			List<MuscleGroup> muscleGroups) {
	}

	/** Uma sessão no histórico do exercício (F1.5 / F4.3). */
	record ExerciseHistoryPoint(
			UUID sessionId,
			String title,
			Instant finishedAt,
			/** Nulos quando só houve aquecimento ou séries de 0 repetições. */
			BigDecimal maxWeightKg,
			BigDecimal bestEstimated1rmKg,
			BigDecimal volumeKg,
			int totalReps,
			List<ExerciseHistory.PreviousSet> sets) {
	}

	/** Uma marca pessoal: valor, série que a gerou e quando (primeira vez que foi atingida). */
	record RecordMark(BigDecimal value, BigDecimal weightKg, Integer reps, UUID sessionId, Instant achievedAt) {
	}

	/** Recordes pessoais do exercício (F4.6); marcas nulas se nunca foi feito. */
	record ExerciseRecords(
			UUID exerciseId,
			RecordMark maxWeight,
			RecordMark maxEstimated1rm,
			RecordMark maxSessionVolume,
			/** Mais repetições com cada carga, da maior carga para a menor. */
			List<RecordMark> repsAtWeight) {
	}

	/** Métricas de um exercício numa sessão (todas as ocorrências somadas). */
	record ExerciseMetrics(BigDecimal maxWeightKg, BigDecimal volumeKg, int setCount, int totalReps) {
	}

	/** Exercício na comparação; `previous` nulo se não foi feito na sessão anterior. */
	record ExerciseComparison(
			ExerciseRef exercise,
			ExerciseMetrics current,
			ExerciseMetrics previous,
			BigDecimal maxWeightDeltaKg,
			BigDecimal volumeDeltaKg) {
	}

	/**
	 * Comparação com a sessão finalizada anterior da mesma ficha (F4.4). Sem ficha ou sem sessão
	 * anterior, os campos `previous*` e os deltas vêm nulos.
	 */
	record SessionComparison(
			UUID sessionId,
			UUID previousSessionId,
			Instant previousFinishedAt,
			BigDecimal volumeKg,
			BigDecimal previousVolumeKg,
			BigDecimal volumeDeltaKg,
			Long durationSeconds,
			Long previousDurationSeconds,
			List<ExerciseComparison> exercises,
			/** Feitos na anterior e não nesta. */
			List<ExerciseRef> missing) {
	}

}
