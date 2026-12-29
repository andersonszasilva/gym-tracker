package dev.gymtracker.session;

import dev.gymtracker.exercise.Equipment;
import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.exercise.MuscleGroup;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Respostas da API de sessões. */
final class SessionResponses {

	private SessionResponses() {
	}

	record SessionDetail(
			UUID id,
			UUID planId,
			String title,
			SessionStatus status,
			Instant startedAt,
			Instant finishedAt,
			/** Só em sessões encerradas; no andamento o cliente conta a partir de startedAt. */
			Long durationSeconds,
			/** Regra 5: em andamento há mais de 12 h. */
			boolean stale,
			String notes,
			BigDecimal volumeKg,
			List<ExerciseEntry> exercises) {

		static SessionDetail from(WorkoutSession s, Instant now, Map<UUID, ExerciseHistory.Previous> previous) {
			Long duration = s.getFinishedAt() == null ? null
					: Duration.between(s.getStartedAt(), s.getFinishedAt()).toSeconds();
			return new SessionDetail(s.getId(), s.getPlanId(), s.getTitle(), s.getStatus(), s.getStartedAt(),
					s.getFinishedAt(), duration, s.isStale(now), s.getNotes(), s.volume(),
					s.getExercises().stream()
						.map(e -> ExerciseEntry.from(e, previous.get(e.getExercise().getId())))
						.toList());
		}

	}

	record ExerciseEntry(
			UUID id,
			int position,
			ExerciseRef exercise,
			UUID planItemId,
			Integer targetSets,
			Integer targetRepsMin,
			Integer targetRepsMax,
			int restSeconds,
			/** Observação do item da ficha (ex.: "última série até a falha"). */
			String planNotes,
			String notes,
			BigDecimal volumeKg,
			List<SetEntry> sets,
			/** F3.5: séries da última sessão finalizada com este exercício (nulo se nunca feito). */
			ExerciseHistory.Previous previous) {

		static ExerciseEntry from(SessionExercise e, ExerciseHistory.Previous previous) {
			return new ExerciseEntry(e.getId(), e.getPosition(), ExerciseRef.from(e.getExercise()), e.getPlanItemId(),
					e.getTargetSets(), e.getTargetRepsMin(), e.getTargetRepsMax(), e.getRestSeconds(), e.getPlanNotes(),
					e.getNotes(),
					e.volume(), e.getSets().stream().map(SetEntry::from).toList(), previous);
		}

	}

	record ExerciseRef(UUID id, String name, MuscleGroup muscleGroup, Equipment equipment, boolean active) {

		static ExerciseRef from(Exercise e) {
			return new ExerciseRef(e.getId(), e.getName(), e.getMuscleGroup(), e.getEquipment(), e.isActive());
		}

	}

	record SetEntry(UUID id, int setNumber, BigDecimal weightKg, int reps, boolean warmup, Instant completedAt) {

		static SetEntry from(SetLog s) {
			return new SetEntry(s.getId(), s.getSetNumber(), s.getWeightKg(), s.getReps(), s.isWarmup(),
					s.getCompletedAt());
		}

	}

	/** Série registrada, com o descanso a cronometrar e os recordes batidos. */
	record SetResult(
			UUID id,
			int setNumber,
			BigDecimal weightKg,
			int reps,
			boolean warmup,
			Instant completedAt,
			int restSeconds,
			List<RecordType> newRecords) {

		static SetResult from(SetLog s, int restSeconds, List<RecordType> records) {
			return new SetResult(s.getId(), s.getSetNumber(), s.getWeightKg(), s.getReps(), s.isWarmup(),
					s.getCompletedAt(), restSeconds, records);
		}

	}

}
