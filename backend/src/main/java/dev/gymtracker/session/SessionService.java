package dev.gymtracker.session;

import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.exercise.ExerciseService;
import dev.gymtracker.plan.PlanService;
import dev.gymtracker.session.SessionRequests.AddExercise;
import dev.gymtracker.session.SessionRequests.SetInput;
import dev.gymtracker.session.SessionRequests.UpdateExercise;
import dev.gymtracker.session.SessionResponses.SessionDetail;
import dev.gymtracker.session.SessionResponses.SetResult;
import dev.gymtracker.shared.error.BusinessRuleException;
import dev.gymtracker.shared.error.NotFoundException;
import dev.gymtracker.shared.user.CurrentUser;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Execução dos treinos (F3). As respostas são montadas aqui, dentro da transação (as séries vêm sob demanda). */
@Service
@Transactional
public class SessionService {

	static final String FREE_TITLE = "Treino livre";

	static final int DEFAULT_REST_SECONDS = 90;

	private final WorkoutSessionRepository sessions;

	private final PlanService plans;

	private final ExerciseService exercises;

	private final ExerciseHistory history;

	private final PersonalRecords records;

	private final CurrentUser currentUser;

	private final Clock clock;

	SessionService(WorkoutSessionRepository sessions, PlanService plans, ExerciseService exercises,
			ExerciseHistory history, PersonalRecords records, CurrentUser currentUser, Clock clock) {
		this.sessions = sessions;
		this.plans = plans;
		this.exercises = exercises;
		this.history = history;
		this.records = records;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** F3.1 / F3.2: inicia a partir de uma ficha (copiando os itens) ou livre. */
	public SessionDetail start(UUID planId) {
		sessions.findFirstByUserIdAndStatus(currentUser.id(), SessionStatus.IN_PROGRESS).ifPresent(s -> {
			throw new BusinessRuleException("session-in-progress",
					"Já existe um treino em andamento (%s); finalize-o ou cancele-o antes".formatted(s.getTitle()));
		});
		var now = clock.instant();
		WorkoutSession session;
		if (planId == null) {
			session = new WorkoutSession(currentUser.id(), null, FREE_TITLE, now);
		}
		else {
			var plan = plans.get(planId);
			if (!plan.isActive()) {
				throw new BusinessRuleException("plan-archived",
						"A ficha '%s' está arquivada; restaure-a para treinar com ela".formatted(plan.getName()));
			}
			session = new WorkoutSession(currentUser.id(), plan.getId(), plan.getName(), now);
			for (var item : plan.getItems()) {
				var targets = new SessionExercise.Targets(item.getSets(), item.getRepsMin(), item.getRepsMax(),
						item.getNotes());
				session.addExercise(item.getExercise(), item.getId(), targets, item.getRestSeconds(), null);
			}
		}
		return detail(sessions.saveAndFlush(session));
	}

	/** Sessão em andamento, se houver (A2: o app volta direto para ela). */
	@Transactional(readOnly = true)
	public Optional<SessionDetail> current() {
		return sessions.findFirstByUserIdAndStatus(currentUser.id(), SessionStatus.IN_PROGRESS)
			.map(s -> detail(load(s.getId())));
	}

	@Transactional(readOnly = true)
	public SessionDetail get(UUID id) {
		return detail(load(id));
	}

	public SessionDetail updateNotes(UUID id, String notes) {
		var session = load(id);
		session.setNotes(blankToNull(notes));
		return detail(session);
	}

	public SessionDetail finish(UUID id) {
		var session = load(id);
		session.finish(clock.instant());
		return detail(session);
	}

	public SessionDetail cancel(UUID id) {
		var session = load(id);
		session.cancel(clock.instant());
		return detail(session);
	}

	// ---------- exercícios da sessão (F3.4) ----------

	public SessionDetail addExercise(UUID id, AddExercise request) {
		var session = load(id);
		session.requireInProgress();
		var exercise = activeExercise(request.exerciseId());
		int rest = request.restSeconds() != null ? request.restSeconds() : DEFAULT_REST_SECONDS;
		session.addExercise(exercise, null, SessionExercise.Targets.NONE, rest, null);
		sessions.flush(); // gera o id para a resposta
		return detail(session);
	}

	public SessionDetail updateExercise(UUID id, UUID sessionExerciseId, UpdateExercise request) {
		var session = load(id);
		session.requireNotCancelled();
		var entry = session.exercise(sessionExerciseId);
		if (request.exerciseId() != null && !request.exerciseId().equals(entry.getExercise().getId())) {
			session.requireInProgress();
			if (!entry.getSets().isEmpty()) {
				throw new BusinessRuleException("exercise-has-sets",
						"Já há séries registradas neste exercício; exclua-as ou adicione o outro exercício");
			}
			entry.replaceExercise(activeExercise(request.exerciseId()));
		}
		if (request.restSeconds() != null) {
			entry.setRestSeconds(request.restSeconds());
		}
		if (request.notes() != null) {
			entry.setNotes(blankToNull(request.notes()));
		}
		return detail(session);
	}

	public SessionDetail removeExercise(UUID id, UUID sessionExerciseId) {
		var session = load(id);
		session.requireInProgress();
		session.removeExercise(sessionExerciseId);
		return detail(session);
	}

	// ---------- séries (F3.3 / F3.9) ----------

	public SetResult addSet(UUID id, UUID sessionExerciseId, SetInput input) {
		var session = load(id);
		session.requireNotCancelled();
		var entry = session.exercise(sessionExerciseId);
		var set = entry.addSet(input.weightKg(), input.reps(), input.isWarmup(), clock.instant());
		sessions.flush();
		// Correções depois de finalizar não disparam avisos de recorde
		List<RecordType> newRecords = session.getStatus() == SessionStatus.IN_PROGRESS
				? records.detect(session, entry, set) : List.of();
		return SetResult.from(set, entry.getRestSeconds(), newRecords);
	}

	public SessionDetail updateSet(UUID id, UUID sessionExerciseId, UUID setId, SetInput input) {
		var session = load(id);
		session.requireNotCancelled();
		session.exercise(sessionExerciseId).set(setId).update(input.weightKg(), input.reps(), input.isWarmup());
		return detail(session);
	}

	public SessionDetail removeSet(UUID id, UUID sessionExerciseId, UUID setId) {
		var session = load(id);
		session.requireNotCancelled();
		session.exercise(sessionExerciseId).removeSet(setId);
		return detail(session);
	}

	/** F3.5: séries da última sessão finalizada com o exercício. */
	@Transactional(readOnly = true)
	public Optional<ExerciseHistory.Previous> lastPerformance(UUID exerciseId) {
		exercises.get(exerciseId); // 404 se não existir
		return Optional.ofNullable(history.lastPerformance(currentUser.id(), exerciseId, null));
	}

	private WorkoutSession load(UUID id) {
		return sessions.findByIdAndUserId(id, currentUser.id())
			.orElseThrow(() -> new NotFoundException("Treino", id));
	}

	private Exercise activeExercise(UUID exerciseId) {
		var exercise = exercises.get(exerciseId);
		if (!exercise.isActive()) {
			throw new BusinessRuleException("exercise-archived",
					"O exercício '%s' está arquivado; restaure-o para usá-lo".formatted(exercise.getName()));
		}
		return exercise;
	}

	private SessionDetail detail(WorkoutSession session) {
		var previous = new HashMap<UUID, ExerciseHistory.Previous>();
		for (var entry : session.getExercises()) {
			UUID exerciseId = entry.getExercise().getId();
			if (!previous.containsKey(exerciseId)) {
				previous.put(exerciseId, history.lastPerformance(currentUser.id(), exerciseId, session.getId(),
						session.getStartedAt()));
			}
		}
		return SessionDetail.from(session, clock.instant(), previous);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
