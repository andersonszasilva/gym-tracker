package dev.gymtracker.plan;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Adição de item (F2.2 / F2.3). Na edição, {@code exerciseId} é ignorado: o exercício do item não muda. */
public record PlanItemRequest(
		UUID exerciseId,
		@NotNull @Min(1) @Max(20) Integer sets,
		@NotNull @Min(1) @Max(100) Integer repsMin,
		@NotNull @Min(1) @Max(100) Integer repsMax,
		@NotNull @Min(0) @Max(600) Integer restSeconds,
		@Size(max = 1000) String notes) {
}
