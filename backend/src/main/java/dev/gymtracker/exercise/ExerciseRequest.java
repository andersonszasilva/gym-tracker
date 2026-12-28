package dev.gymtracker.exercise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corpo de criação e atualização (PUT substitui todos os campos editáveis). */
public record ExerciseRequest(
		@NotBlank @Size(max = 120) String name,
		@NotNull MuscleGroup muscleGroup,
		@NotNull Equipment equipment,
		@Size(max = 2000) String description,
		@Size(max = 4000) String instructions) {
}
