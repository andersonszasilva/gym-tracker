package dev.gymtracker.session;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Indica quais recordes uma série recém-registrada bate (F4.6).
 * <p>
 * A base é o histórico finalizado mais as séries anteriores da própria sessão, para não repetir o
 * aviso a cada série. Na primeira vez que o exercício é feito não há recorde (nada a comparar).
 */
@Component
class PersonalRecords {

	private static final double EPSILON = 1e-9;

	private final ExerciseHistory history;

	PersonalRecords(ExerciseHistory history) {
		this.history = history;
	}

	List<RecordType> detect(WorkoutSession session, SessionExercise target, SetLog set) {
		if (set.isWarmup() || set.getReps() == 0) {
			return List.of();
		}
		UUID exerciseId = target.getExercise().getId();
		var base = history.baseline(session.getUserId(), exerciseId, session.getId());
		if (base.isEmpty()) {
			return List.of();
		}

		// Séries anteriores deste exercício na sessão (ele pode aparecer mais de uma vez)
		var earlier = session.getExercises().stream()
			.filter(se -> se.getExercise().getId().equals(exerciseId))
			.flatMap(se -> se.getSets().stream())
			.filter(s -> s != set && !s.isWarmup() && s.getReps() > 0)
			.toList();

		BigDecimal maxWeight = earlier.stream().map(SetLog::getWeightKg).reduce(base.maxWeight(), BigDecimal::max);
		double max1rm = earlier.stream()
			.mapToDouble(s -> ExerciseHistory.estimated1rm(s.getWeightKg(), s.getReps()))
			.reduce(base.maxEstimated1rm(), Math::max);
		Integer repsAtWeight = history.maxRepsAtWeight(session.getUserId(), exerciseId, session.getId(),
				set.getWeightKg());
		for (var s : earlier) {
			if (s.getWeightKg().compareTo(set.getWeightKg()) == 0) {
				repsAtWeight = repsAtWeight == null ? s.getReps() : Math.max(repsAtWeight, s.getReps());
			}
		}

		var records = new ArrayList<RecordType>();
		boolean loaded = set.getWeightKg().signum() > 0;
		if (loaded && set.getWeightKg().compareTo(maxWeight) > 0) {
			records.add(RecordType.MAX_WEIGHT);
		}
		if (loaded && ExerciseHistory.estimated1rm(set.getWeightKg(), set.getReps()) > max1rm + EPSILON) {
			records.add(RecordType.MAX_ESTIMATED_1RM);
		}
		var volumeAfter = earlier.stream().map(SetLog::volume).reduce(set.volume(), BigDecimal::add);
		var volumeBefore = volumeAfter.subtract(set.volume());
		if (loaded && volumeBefore.compareTo(base.maxSessionVolume()) <= 0
				&& volumeAfter.compareTo(base.maxSessionVolume()) > 0) {
			records.add(RecordType.MAX_SESSION_VOLUME);
		}
		if (repsAtWeight != null && set.getReps() > repsAtWeight) {
			records.add(RecordType.MAX_REPS_AT_WEIGHT);
		}
		return records;
	}

}
