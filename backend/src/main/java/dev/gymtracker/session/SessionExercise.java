package dev.gymtracker.session;

import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.shared.error.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Exercício executado numa sessão; parte dos alvos copiados da ficha (regra 4). */
@Entity
@Table(name = "session_exercise")
public class SessionExercise {

	/** Alvos planejados; todos nulos no treino livre. */
	record Targets(Integer sets, Integer repsMin, Integer repsMax, String planNotes) {

		static final Targets NONE = new Targets(null, null, null, null);

	}

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_id", nullable = false, updatable = false)
	private WorkoutSession session;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "exercise_id", nullable = false)
	private Exercise exercise;

	@Column(name = "plan_exercise_id")
	private UUID planItemId;

	@Column(nullable = false)
	private int position;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "target_sets")
	private Integer targetSets;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "target_reps_min")
	private Integer targetRepsMin;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "target_reps_max")
	private Integer targetRepsMax;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "rest_seconds", nullable = false)
	private int restSeconds;

	@Column(name = "plan_notes", updatable = false)
	private String planNotes;

	private String notes;

	@OneToMany(mappedBy = "sessionExercise", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("setNumber")
	private List<SetLog> sets = new ArrayList<>();

	protected SessionExercise() {
		// JPA
	}

	SessionExercise(WorkoutSession session, Exercise exercise, UUID planItemId, int position, Targets targets,
			int restSeconds, String notes) {
		this.session = session;
		this.exercise = exercise;
		this.planItemId = planItemId;
		this.position = position;
		this.targetSets = targets.sets();
		this.targetRepsMin = targets.repsMin();
		this.targetRepsMax = targets.repsMax();
		this.planNotes = targets.planNotes();
		this.restSeconds = restSeconds;
		this.notes = notes;
	}

	SetLog addSet(BigDecimal weightKg, int reps, boolean warmup, Instant now) {
		var set = new SetLog(this, sets.size() + 1, weightKg, reps, warmup, now);
		sets.add(set);
		return set;
	}

	SetLog set(UUID setId) {
		return sets.stream()
			.filter(s -> s.getId().equals(setId))
			.findFirst()
			.orElseThrow(() -> new NotFoundException("Série", setId));
	}

	/** Remove e renumera as demais (1, 2, 3…). */
	void removeSet(UUID setId) {
		sets.remove(set(setId));
		for (int i = 0; i < sets.size(); i++) {
			sets.get(i).setSetNumber(i + 1);
		}
	}

	void replaceExercise(Exercise exercise) {
		this.exercise = exercise;
		this.planItemId = null; // deixou de corresponder ao item da ficha
	}

	void setRestSeconds(int restSeconds) {
		this.restSeconds = restSeconds;
	}

	void setNotes(String notes) {
		this.notes = notes;
	}

	void setPosition(int position) {
		this.position = position;
	}

	BigDecimal volume() {
		return sets.stream().map(SetLog::volume).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public UUID getId() {
		return id;
	}

	public WorkoutSession getSession() {
		return session;
	}

	public Exercise getExercise() {
		return exercise;
	}

	public UUID getPlanItemId() {
		return planItemId;
	}

	public int getPosition() {
		return position;
	}

	public Integer getTargetSets() {
		return targetSets;
	}

	public Integer getTargetRepsMin() {
		return targetRepsMin;
	}

	public Integer getTargetRepsMax() {
		return targetRepsMax;
	}

	public int getRestSeconds() {
		return restSeconds;
	}

	public String getPlanNotes() {
		return planNotes;
	}

	public String getNotes() {
		return notes;
	}

	public List<SetLog> getSets() {
		return Collections.unmodifiableList(sets);
	}

}
