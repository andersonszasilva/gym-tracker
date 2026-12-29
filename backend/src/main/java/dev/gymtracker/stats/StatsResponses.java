package dev.gymtracker.stats;

import dev.gymtracker.exercise.Equipment;
import dev.gymtracker.exercise.MuscleGroup;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Respostas do dashboard (F5). Só treinos finalizados; séries de aquecimento fora (regra 1). */
final class StatsResponses {

	private StatsResponses() {
	}

	/** F5.1: totais do período (e o total geral de treinos). */
	record Summary(
			LocalDate from,
			LocalDate to,
			int sessions,
			int totalSessions,
			/** Dias distintos com treino no período. */
			int activeDays,
			int sets,
			int reps,
			BigDecimal volumeKg,
			/** Nulo sem treinos no período. */
			Long averageDurationSeconds) {
	}

	/** Um período (semana ISO, começando na segunda, ou mês) com o dia em que começa. */
	record PeriodPoint(LocalDate periodStart, int sessions, int sets, BigDecimal volumeKg) {
	}

	/** F5.2 / F5.3: série com todos os períodos do intervalo, inclusive os sem treino. */
	record PeriodSeries(Granularity granularity, LocalDate from, LocalDate to, List<PeriodPoint> points) {
	}

	/** F5.5. */
	record MuscleGroupShare(MuscleGroup muscleGroup, String label, int sets, BigDecimal volumeKg) {
	}

	record ExerciseRef(UUID id, String name, MuscleGroup muscleGroup, Equipment equipment) {
	}

	/** Melhor marca do exercício num treino (data local do início). */
	record ProgressionPoint(LocalDate date, UUID sessionId, BigDecimal maxWeightKg, BigDecimal bestEstimated1rmKg) {
	}

	/** F5.4: evolução de um exercício no período; `sessions` = treinos em que ele teve séries. */
	record ExerciseProgression(ExerciseRef exercise, int sessions, List<ProgressionPoint> points) {
	}

}
