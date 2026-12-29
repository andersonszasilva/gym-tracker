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
			String pattern = "%" + escapeLike(foldAccents(q.trim().toLowerCase())) + "%";
			specs.add((root, query, cb) -> {
				// translate() é nativo do PostgreSQL: dispensa a extensão unaccent (que no Azure exige liberação)
				var name = cb.function("translate", String.class, cb.lower(root.get("name")),
						cb.literal(ACCENTED), cb.literal(PLAIN));
				return cb.like(name, pattern, '\\');
			});
		}
		return specs.stream().reduce(Specification::and).orElseThrow();
	}

	/** Letras acentuadas do português (minúsculas) e suas versões sem acento, na mesma posição. */
	private static final String ACCENTED = "áàâãäéèêëíìîïóòôõöúùûüç";

	private static final String PLAIN = "aaaaaeeeeiiiiooooouuuuc";

	/** Busca sem diferenciar acentos: "triceps" encontra "Tríceps". */
	static String foldAccents(String lower) {
		var out = new StringBuilder(lower.length());
		for (char c : lower.toCharArray()) {
			int i = ACCENTED.indexOf(c);
			out.append(i >= 0 ? PLAIN.charAt(i) : c);
		}
		return out.toString();
	}

	private static String escapeLike(String value) {
		return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
