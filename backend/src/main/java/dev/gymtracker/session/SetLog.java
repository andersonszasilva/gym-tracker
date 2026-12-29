package dev.gymtracker.session;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Série executada (F3.3). */
@Entity
@Table(name = "set_log")
public class SetLog {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_exercise_id", nullable = false, updatable = false)
	private SessionExercise sessionExercise;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "set_number", nullable = false)
	private int setNumber;

	@Column(name = "weight_kg", nullable = false, precision = 6, scale = 2)
	private BigDecimal weightKg;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(nullable = false)
	private int reps;

	@Column(nullable = false)
	private boolean warmup;

	@Column(name = "completed_at", nullable = false)
	private Instant completedAt;

	protected SetLog() {
		// JPA
	}

	SetLog(SessionExercise sessionExercise, int setNumber, BigDecimal weightKg, int reps, boolean warmup,
			Instant completedAt) {
		this.sessionExercise = sessionExercise;
		this.setNumber = setNumber;
		this.completedAt = completedAt;
		update(weightKg, reps, warmup);
	}

	void update(BigDecimal weightKg, int reps, boolean warmup) {
		this.weightKg = weightKg;
		this.reps = reps;
		this.warmup = warmup;
	}

	void setSetNumber(int setNumber) {
		this.setNumber = setNumber;
	}

	/** Carga × repetições; aquecimento não conta (regra 1). */
	BigDecimal volume() {
		return warmup ? BigDecimal.ZERO : weightKg.multiply(BigDecimal.valueOf(reps));
	}

	public UUID getId() {
		return id;
	}

	public int getSetNumber() {
		return setNumber;
	}

	public BigDecimal getWeightKg() {
		return weightKg;
	}

	public int getReps() {
		return reps;
	}

	public boolean isWarmup() {
		return warmup;
	}

	public Instant getCompletedAt() {
		return completedAt;
	}

}
