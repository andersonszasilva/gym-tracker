package dev.gymtracker.plan;

import dev.gymtracker.exercise.Equipment;
import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.exercise.MuscleGroup;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Respostas da API de fichas. */
final class PlanResponses {

	private PlanResponses() {
	}

	/** Linha da listagem de fichas. */
	record PlanSummary(
			UUID id,
			String name,
			String description,
			int displayOrder,
			boolean active,
			int itemCount,
			/** Grupos musculares dos itens, na ordem em que aparecem, sem repetir. */
			List<MuscleGroup> muscleGroups,
			Instant createdAt,
			Instant updatedAt) {

		static PlanSummary from(WorkoutPlan p) {
			var groups = p.getItems().stream().map(i -> i.getExercise().getMuscleGroup()).distinct().toList();
			return new PlanSummary(p.getId(), p.getName(), p.getDescription(), p.getDisplayOrder(), p.isActive(),
					p.getItems().size(), groups, p.getCreatedAt(), p.getUpdatedAt());
		}

	}

	/** Ficha completa, com os itens na ordem. */
	record PlanDetail(
			UUID id,
			String name,
			String description,
			int displayOrder,
			boolean active,
			List<Item> items,
			Instant createdAt,
			Instant updatedAt) {

		static PlanDetail from(WorkoutPlan p) {
			return new PlanDetail(p.getId(), p.getName(), p.getDescription(), p.getDisplayOrder(), p.isActive(),
					p.getItems().stream().map(Item::from).toList(), p.getCreatedAt(), p.getUpdatedAt());
		}

	}

	record Item(
			UUID id,
			int position,
			ExerciseRef exercise,
			int sets,
			int repsMin,
			int repsMax,
			int restSeconds,
			String notes) {

		static Item from(PlanItem i) {
			return new Item(i.getId(), i.getPosition(), ExerciseRef.from(i.getExercise()), i.getSets(),
					i.getRepsMin(), i.getRepsMax(), i.getRestSeconds(), i.getNotes());
		}

	}

	/** Resumo do exercício do item; {@code active = false} indica exercício arquivado depois de entrar na ficha. */
	record ExerciseRef(UUID id, String name, MuscleGroup muscleGroup, Equipment equipment, boolean active) {

		static ExerciseRef from(Exercise e) {
			return new ExerciseRef(e.getId(), e.getName(), e.getMuscleGroup(), e.getEquipment(), e.isActive());
		}

	}

}
