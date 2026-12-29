package dev.gymtracker.plan;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Criação e atualização de ficha.
 *
 * @param displayOrder posição na lista de fichas; nulo = no final (criação) ou mantém (atualização)
 */
public record PlanRequest(
		@NotBlank @Size(max = 60) String name,
		@Size(max = 2000) String description,
		@Min(0) @Max(10_000) Integer displayOrder) {
}
