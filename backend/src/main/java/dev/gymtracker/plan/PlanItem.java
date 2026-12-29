package dev.gymtracker.plan;

import dev.gymtracker.exercise.Exercise;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Exercício dentro de uma ficha, com os parâmetros planejados (F2.3). */
@Entity
@Table(name = "plan_exercise")
public class PlanItem {

	/** Parâmetros editáveis do item, já validados. */
	record Params(int sets, int repsMin, int repsMax, int restSeconds, String notes) {
	}

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "plan_id", nullable = false, updatable = false)
	private WorkoutPlan plan;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "exercise_id", nullable = false, updatable = false)
	private Exercise exercise;

	@Column(nullable = false)
	private int position;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(nullable = false)
	private int sets;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "reps_min", nullable = false)
	private int repsMin;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "reps_max", nullable = false)
	private int repsMax;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "rest_seconds", nullable = false)
	private int restSeconds;

	private String notes;

	protected PlanItem() {
		// JPA
	}

	PlanItem(WorkoutPlan plan, Exercise exercise, int position, Params params) {
		this.plan = plan;
		this.exercise = exercise;
		this.position = position;
		update(params);
	}

	void update(Params params) {
		this.sets = params.sets();
		this.repsMin = params.repsMin();
		this.repsMax = params.repsMax();
		this.restSeconds = params.restSeconds();
		this.notes = params.notes();
	}

	void setPosition(int position) {
		this.position = position;
	}

	Params params() {
		return new Params(sets, repsMin, repsMax, restSeconds, notes);
	}

	public UUID getId() {
		return id;
	}

	public Exercise getExercise() {
		return exercise;
	}

	public int getPosition() {
		return position;
	}

	public int getSets() {
		return sets;
	}

	public int getRepsMin() {
		return repsMin;
	}

	public int getRepsMax() {
		return repsMax;
	}

	public int getRestSeconds() {
		return restSeconds;
	}

	public String getNotes() {
		return notes;
	}

}
