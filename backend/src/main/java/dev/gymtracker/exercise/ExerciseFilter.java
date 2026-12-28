package dev.gymtracker.exercise;

import java.util.ArrayList;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filtros da listagem (F1.3). Campos nulos não filtram.
 *
 * @param active {@code true} (padrão) só ativos, {@code false} só arquivados, {@code null} todos
 */
public record ExerciseFilter(MuscleGroup muscleGroup, Equipment equipment, String q, Boolean active) {

	Specification<Exercise> toSpecification(UUID userId) {
		var specs = new ArrayList<Specification<Exercise>>();
		specs.add((root, query, cb) -> cb.equal(root.get("userId"), userId));
		if (muscleGroup != null) {
			specs.add((root, query, cb) -> cb.equal(root.get("muscleGroup"), muscleGroup));
		}
		if (equipment != null) {
			specs.add((root, query, cb) -> cb.equal(root.get("equipment"), equipment));
		}
		if (active != null) {
			specs.add((root, query, cb) -> cb.equal(root.get("active"), active));
		}
		if (q != null && !q.isBlank()) {
			String pattern = "%" + escapeLike(q.trim().toLowerCase()) + "%";
			specs.add((root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern, '\\'));
		}
		return specs.stream().reduce(Specification::and).orElseThrow();
	}

	private static String escapeLike(String value) {
		return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
