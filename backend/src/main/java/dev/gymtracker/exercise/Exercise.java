package dev.gymtracker.exercise;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exercise")
public class Exercise {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false, length = 120)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "muscle_group", nullable = false, length = 30)
	private MuscleGroup muscleGroup;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private Equipment equipment;

	private String description;

	private String instructions;

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Exercise() {
		// JPA
	}

	public Exercise(UUID userId, Instant now) {
		this.userId = userId;
		this.createdAt = now;
		this.updatedAt = now;
	}

	void update(String name, MuscleGroup muscleGroup, Equipment equipment, String description,
			String instructions, Instant now) {
		this.name = name;
		this.muscleGroup = muscleGroup;
		this.equipment = equipment;
		this.description = description;
		this.instructions = instructions;
		this.updatedAt = now;
	}

	void setActive(boolean active, Instant now) {
		this.active = active;
		this.updatedAt = now;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getName() {
		return name;
	}

	public MuscleGroup getMuscleGroup() {
		return muscleGroup;
	}

	public Equipment getEquipment() {
		return equipment;
	}

	public String getDescription() {
		return description;
	}

	public String getInstructions() {
		return instructions;
	}

	public boolean isActive() {
		return active;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
