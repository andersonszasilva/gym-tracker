package dev.gymtracker.session;

import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.shared.error.BusinessRuleException;
import dev.gymtracker.shared.error.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Sessão de treino (F3): agregado com os exercícios executados e suas séries. */
@Entity
@Table(name = "workout_session")
public class WorkoutSession {

	/** Regra 5: sessão em andamento há mais que isso é sinalizada como esquecida. */
	static final Duration STALE_AFTER = Duration.ofHours(12);

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "plan_id", updatable = false)
	private UUID planId;

	@Column(nullable = false, length = 60, updatable = false)
	private String title;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private SessionStatus status = SessionStatus.IN_PROGRESS;

	@Column(name = "started_at", nullable = false, updatable = false)
	private Instant startedAt;

	@Column(name = "finished_at")
	private Instant finishedAt;

	private String notes;

	@OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<SessionExercise> exercises = new ArrayList<>();

	protected WorkoutSession() {
		// JPA
	}

	WorkoutSession(UUID userId, UUID planId, String title, Instant startedAt) {
		this.userId = userId;
		this.planId = planId;
		this.title = title;
		this.startedAt = startedAt;
	}

	SessionExercise addExercise(Exercise exercise, UUID planItemId, SessionExercise.Targets targets, int restSeconds,
			String notes) {
		var item = new SessionExercise(this, exercise, planItemId, exercises.size() + 1, targets, restSeconds, notes);
		exercises.add(item);
		return item;
	}

	SessionExercise exercise(UUID sessionExerciseId) {
		return exercises.stream()
			.filter(e -> e.getId().equals(sessionExerciseId))
			.findFirst()
			.orElseThrow(() -> new NotFoundException("Exercício da sessão", sessionExerciseId));
	}

	void removeExercise(UUID sessionExerciseId) {
		exercises.remove(exercise(sessionExerciseId));
		for (int i = 0; i < exercises.size(); i++) {
			exercises.get(i).setPosition(i + 1);
		}
	}

	void finish(Instant now) {
		requireInProgress();
		if (exercises.stream().allMatch(e -> e.getSets().isEmpty())) {
			throw new BusinessRuleException("session-empty",
					"Registre ao menos uma série para finalizar; para descartar o treino, cancele-o");
		}
		this.status = SessionStatus.FINISHED;
		this.finishedAt = now;
	}

	void cancel(Instant now) {
		requireInProgress();
		this.status = SessionStatus.CANCELLED;
		this.finishedAt = now;
	}

	void setNotes(String notes) {
		requireNotCancelled();
		this.notes = notes;
	}

	/** Montagem do treino (adicionar, remover, trocar exercício) só com a sessão em andamento (F3.4). */
	void requireInProgress() {
		if (status != SessionStatus.IN_PROGRESS) {
			throw new BusinessRuleException("session-not-in-progress", "O treino não está em andamento");
		}
	}

	/** Séries e observações podem ser corrigidas depois de finalizar (F3.9), mas não num treino cancelado. */
	void requireNotCancelled() {
		if (status == SessionStatus.CANCELLED) {
			throw new BusinessRuleException("session-cancelled", "O treino foi cancelado e não pode ser alterado");
		}
	}

	BigDecimal volume() {
		return exercises.stream().map(SessionExercise::volume).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	boolean isStale(Instant now) {
		return status == SessionStatus.IN_PROGRESS && startedAt.plus(STALE_AFTER).isBefore(now);
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public UUID getPlanId() {
		return planId;
	}

	public String getTitle() {
		return title;
	}

	public SessionStatus getStatus() {
		return status;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getFinishedAt() {
		return finishedAt;
	}

	public String getNotes() {
		return notes;
	}

	public List<SessionExercise> getExercises() {
		return Collections.unmodifiableList(exercises);
	}

}
