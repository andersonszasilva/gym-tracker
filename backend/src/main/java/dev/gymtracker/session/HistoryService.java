package dev.gymtracker.session;

import dev.gymtracker.exercise.ExerciseService;
import dev.gymtracker.session.HistoryResponses.ExerciseComparison;
import dev.gymtracker.session.HistoryResponses.ExerciseHistoryPoint;
import dev.gymtracker.session.HistoryResponses.ExerciseMetrics;
import dev.gymtracker.session.HistoryResponses.ExerciseRecords;
import dev.gymtracker.session.HistoryResponses.SessionComparison;
import dev.gymtracker.session.HistoryResponses.SessionSummary;
import dev.gymtracker.session.SessionResponses.ExerciseRef;
import dev.gymtracker.shared.error.BadRequestException;
import dev.gymtracker.shared.error.NotFoundException;
import dev.gymtracker.shared.user.CurrentUser;
import dev.gymtracker.shared.web.DateRange;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Histórico e evolução (F4): só leitura. */
@Service
@Transactional(readOnly = true)
public class HistoryService {

	private final HistoryQueries queries;

	private final WorkoutSessionRepository sessions;

	private final ExerciseService exercises;

	private final CurrentUser currentUser;

	HistoryService(HistoryQueries queries, WorkoutSessionRepository sessions, ExerciseService exercises,
			CurrentUser currentUser) {
		this.queries = queries;
		this.sessions = sessions;
		this.exercises = exercises;
		this.currentUser = currentUser;
	}

	/** F4.1 (padrão: finalizadas). */
	Page<SessionSummary> sessions(String status, LocalDate from, LocalDate to, UUID planId, Pageable pageable) {
		SessionStatus parsed;
		try {
			parsed = SessionStatus.valueOf(status.toUpperCase());
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("status deve ser FINISHED, CANCELLED ou IN_PROGRESS");
		}
		return queries.sessions(currentUser.id(), parsed, DateRange.of(from, to), planId, pageable);
	}

	/** F1.5 / F4.3. */
	List<ExerciseHistoryPoint> exerciseHistory(UUID exerciseId, LocalDate from, LocalDate to) {
		exercises.get(exerciseId); // 404 se não existir
		return queries.exerciseHistory(currentUser.id(), exerciseId, DateRange.of(from, to));
	}

	/** F4.6. */
	ExerciseRecords records(UUID exerciseId) {
		exercises.get(exerciseId);
		return queries.records(currentUser.id(), exerciseId);
	}

	/** F4.4: compara com a sessão finalizada anterior da mesma ficha. */
	SessionComparison comparison(UUID sessionId) {
		var session = sessions.findByIdAndUserId(sessionId, currentUser.id())
			.orElseThrow(() -> new NotFoundException("Treino", sessionId));
		var previous = session.getPlanId() == null ? null
				: sessions.findPreviousOfPlan(currentUser.id(), session.getPlanId(), session.getStartedAt(), session.getId(),
						Pageable.ofSize(1)).stream().findFirst().orElse(null);

		var current = metrics(session);
		var before = previous == null ? Map.<UUID, Metrics>of() : metrics(previous);
		var compared = new ArrayList<ExerciseComparison>();
		current.forEach((exerciseId, m) -> {
			var p = before.get(exerciseId);
			compared.add(new ExerciseComparison(m.ref, m.metrics(), p == null ? null : p.metrics(),
					p == null ? null : delta(m.maxWeight, p.maxWeight), p == null ? null : m.volume.subtract(p.volume)));
		});
		var missing = before.entrySet().stream()
			.filter(e -> !current.containsKey(e.getKey()))
			.map(e -> e.getValue().ref)
			.toList();
		return new SessionComparison(session.getId(), previous == null ? null : previous.getId(),
				previous == null ? null : previous.getFinishedAt(), session.volume(),
				previous == null ? null : previous.volume(),
				previous == null ? null : session.volume().subtract(previous.volume()), duration(session),
				previous == null ? null : duration(previous), compared, missing);
	}

	private static Long duration(WorkoutSession s) {
		return s.getFinishedAt() == null ? null : Duration.between(s.getStartedAt(), s.getFinishedAt()).toSeconds();
	}

	private static BigDecimal delta(BigDecimal current, BigDecimal previous) {
		return current == null || previous == null ? null : current.subtract(previous);
	}

	/** Métricas por exercício na ordem em que aparece; várias ocorrências do mesmo exercício somam. */
	private static Map<UUID, Metrics> metrics(WorkoutSession session) {
		var result = new LinkedHashMap<UUID, Metrics>();
		for (var entry : session.getExercises()) {
			var m = result.computeIfAbsent(entry.getExercise().getId(), k -> new Metrics(ExerciseRef.from(entry.getExercise())));
			entry.getSets().forEach(m::add);
		}
		return result;
	}

	private static final class Metrics {

		final ExerciseRef ref;

		BigDecimal maxWeight;

		BigDecimal volume = BigDecimal.ZERO;

		int sets;

		int reps;

		Metrics(ExerciseRef ref) {
			this.ref = ref;
		}

		void add(SetLog set) {
			if (set.isWarmup()) {
				return;
			}
			sets++;
			reps += set.getReps();
			volume = volume.add(set.volume());
			if (set.getReps() > 0) {
				maxWeight = maxWeight == null ? set.getWeightKg() : maxWeight.max(set.getWeightKg());
			}
		}

		ExerciseMetrics metrics() {
			return new ExerciseMetrics(maxWeight, volume, sets, reps);
		}

	}

}
