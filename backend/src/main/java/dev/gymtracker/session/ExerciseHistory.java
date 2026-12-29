package dev.gymtracker.session;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas sobre o histórico de um exercício: última execução (F3.5) e recordes (F4.6).
 * Só contam sessões FINISHED e séries válidas (sem aquecimento, com repetições) — regra 1;
 * a sessão atual fica de fora da base histórica — regra 2.
 */
@Component
@Transactional(readOnly = true)
public class ExerciseHistory {

	/** Série da última execução, para pré-preencher o registro. */
	public record PreviousSet(int setNumber, BigDecimal weightKg, int reps, boolean warmup) {
	}

	public record Previous(UUID sessionId, Instant finishedAt, List<PreviousSet> sets) {
	}

	private final EntityManager em;

	ExerciseHistory(EntityManager em) {
		this.em = em;
	}

	/**
	 * Séries da última sessão finalizada em que o exercício teve séries (todas as ocorrências dele,
	 * na ordem), ou nulo. Sessões em que ele entrou mas ficou sem séries são ignoradas.
	 */
	public Previous lastPerformance(UUID userId, UUID exerciseId, UUID excludeSessionId) {
		return lastPerformance(userId, exerciseId, excludeSessionId, null);
	}

	/** Como {@link #lastPerformance(UUID, UUID, UUID)}, só com sessões iniciadas antes de {@code before} (se dado). */
	Previous lastPerformance(UUID userId, UUID exerciseId, UUID excludeSessionId, Instant before) {
		var sessions = em.createQuery("""
				select ws from WorkoutSession ws
				where ws.userId = :user and ws.status = :finished and ws.id <> :exclude and ws.startedAt < :before
				  and exists (select 1 from SetLog s join s.sessionExercise se
				              where se.session = ws and se.exercise.id = :exercise)
				order by ws.finishedAt desc
				""", WorkoutSession.class)
			.setParameter("user", userId)
			.setParameter("finished", SessionStatus.FINISHED)
			.setParameter("exclude", nonNull(excludeSessionId))
			.setParameter("exercise", exerciseId)
			.setParameter("before", before != null ? before : Instant.parse("9999-12-31T00:00:00Z"))
			.setMaxResults(1)
			.getResultList();
		if (sessions.isEmpty()) {
			return null;
		}
		var session = sessions.getFirst();
		var sets = new ArrayList<PreviousSet>();
		session.getExercises().stream()
			.filter(se -> se.getExercise().getId().equals(exerciseId))
			.flatMap(se -> se.getSets().stream())
			.forEach(s -> sets.add(new PreviousSet(sets.size() + 1, s.getWeightKg(), s.getReps(), s.isWarmup())));
		return new Previous(session.getId(), session.getFinishedAt(), sets);
	}

	/** Melhores marcas históricas do exercício; tudo nulo se ele nunca foi feito. */
	record Baseline(BigDecimal maxWeight, Double maxEstimated1rm, BigDecimal maxSessionVolume) {

		static final Baseline EMPTY = new Baseline(null, null, null);

		boolean isEmpty() {
			return maxWeight == null;
		}

	}

	Baseline baseline(UUID userId, UUID exerciseId, UUID excludeSessionId) {
		Object[] row = em.createQuery("""
				select max(s.weightKg), max(s.weightKg * (1 + s.reps / 30.0))
				from SetLog s join s.sessionExercise se join se.session ws
				where ws.userId = :user and ws.status = :finished and ws.id <> :exclude
				  and se.exercise.id = :exercise and s.warmup = false and s.reps > 0
				""", Object[].class)
			.setParameter("user", userId)
			.setParameter("finished", SessionStatus.FINISHED)
			.setParameter("exclude", excludeSessionId)
			.setParameter("exercise", exerciseId)
			.getSingleResult();
		if (row[0] == null) {
			return Baseline.EMPTY;
		}
		var volumes = em.createQuery("""
				select sum(s.weightKg * s.reps)
				from SetLog s join s.sessionExercise se join se.session ws
				where ws.userId = :user and ws.status = :finished and ws.id <> :exclude
				  and se.exercise.id = :exercise and s.warmup = false
				group by ws.id
				""", BigDecimal.class)
			.setParameter("user", userId)
			.setParameter("finished", SessionStatus.FINISHED)
			.setParameter("exclude", excludeSessionId)
			.setParameter("exercise", exerciseId)
			.getResultList();
		var maxVolume = volumes.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
		return new Baseline((BigDecimal) row[0], ((Number) row[1]).doubleValue(), maxVolume);
	}

	/** Maior número de repetições já feito com exatamente essa carga, ou nulo. */
	Integer maxRepsAtWeight(UUID userId, UUID exerciseId, UUID excludeSessionId, BigDecimal weightKg) {
		return em.createQuery("""
				select max(s.reps)
				from SetLog s join s.sessionExercise se join se.session ws
				where ws.userId = :user and ws.status = :finished and ws.id <> :exclude
				  and se.exercise.id = :exercise and s.warmup = false and s.weightKg = :weight
				""", Integer.class)
			.setParameter("user", userId)
			.setParameter("finished", SessionStatus.FINISHED)
			.setParameter("exclude", excludeSessionId)
			.setParameter("exercise", exerciseId)
			.setParameter("weight", weightKg)
			.getSingleResult();
	}

	/** Epley: carga × (1 + reps/30). */
	static double estimated1rm(BigDecimal weightKg, int reps) {
		return weightKg.doubleValue() * (1 + reps / 30.0);
	}

	private static UUID nonNull(UUID id) {
		return id != null ? id : new UUID(0, 0);
	}

}
