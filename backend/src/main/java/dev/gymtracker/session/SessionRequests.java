package dev.gymtracker.session;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Corpos das requisições de sessão. */
final class SessionRequests {

	private SessionRequests() {
	}

	/** Iniciar: com ficha (copia os itens) ou livre ({@code planId} nulo). */
	record Start(UUID planId) {
	}

	record UpdateNotes(@Size(max = 2000) String notes) {
	}

	/** Adicionar exercício ao final; descanso padrão de 90 s. */
	record AddExercise(@NotNull UUID exerciseId, @Min(0) @Max(600) Integer restSeconds) {
	}

	/** Campos nulos não mudam. Trocar o exercício só é permitido antes de registrar séries. */
	record UpdateExercise(UUID exerciseId, @Min(0) @Max(600) Integer restSeconds, @Size(max = 1000) String notes) {
	}

	/** {@code warmup} é opcional (ausente = série válida). */
	record SetInput(
			@NotNull @DecimalMin("0") @DecimalMax("999.99") @Digits(integer = 3, fraction = 2) BigDecimal weightKg,
			@NotNull @Min(0) @Max(100) Integer reps,
			Boolean warmup) {

		boolean isWarmup() {
			return Boolean.TRUE.equals(warmup);
		}

	}

}
