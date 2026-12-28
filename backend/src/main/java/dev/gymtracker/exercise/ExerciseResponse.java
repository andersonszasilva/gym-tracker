package dev.gymtracker.exercise;

import java.time.Instant;
import java.util.UUID;

public record ExerciseResponse(
		UUID id,
		String name,
		MuscleGroup muscleGroup,
		Equipment equipment,
		String description,
		String instructions,
		boolean active,
		Instant createdAt,
		Instant updatedAt) {

	static ExerciseResponse from(Exercise e) {
		return new ExerciseResponse(e.getId(), e.getName(), e.getMuscleGroup(), e.getEquipment(),
				e.getDescription(), e.getInstructions(), e.isActive(), e.getCreatedAt(), e.getUpdatedAt());
	}

}
