package dev.gymtracker.session;

import dev.gymtracker.session.HistoryResponses.ExerciseHistoryPoint;
import dev.gymtracker.session.HistoryResponses.ExerciseRecords;
import dev.gymtracker.session.HistoryResponses.SessionComparison;
import dev.gymtracker.session.HistoryResponses.SessionSummary;
import dev.gymtracker.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** F4: histórico de treinos, evolução e recordes por exercício. Datas `from`/`to` no fuso America/Sao_Paulo. */
@Tag(name = "Histórico", description = "F4: histórico e evolução")
@RestController
class HistoryController {

	private final HistoryService service;

	HistoryController(HistoryService service) {
		this.service = service;
	}

	@Operation(summary = "Histórico de treinos",
			description = "Mais recentes primeiro; período pela data de início (inclusive). Ordenação fixa.")
	@GetMapping("/api/v1/sessions")
	PageResponse<SessionSummary> sessions(@RequestParam(defaultValue = "FINISHED") String status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) UUID planId, @PageableDefault(size = 20) Pageable pageable) {
		return PageResponse.of(service.sessions(status, from, to, planId, pageable), Function.identity());
	}

	@Operation(summary = "Comparar com o treino anterior da mesma ficha",
			description = "Sem ficha ou sem treino anterior, os campos previous* e os deltas vêm nulos.")
	@GetMapping("/api/v1/sessions/{id}/comparison")
	SessionComparison comparison(@PathVariable UUID id) {
		return service.comparison(id);
	}

	@Operation(summary = "Histórico do exercício",
			description = "Uma entrada por treino finalizado, em ordem cronológica, com carga máxima, 1RM estimado, "
					+ "volume, total de repetições e as séries.")
	@GetMapping("/api/v1/exercises/{id}/history")
	List<ExerciseHistoryPoint> exerciseHistory(@PathVariable UUID id,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.exerciseHistory(id, from, to);
	}

	@Operation(summary = "Recordes pessoais do exercício")
	@GetMapping("/api/v1/exercises/{id}/records")
	ExerciseRecords records(@PathVariable UUID id) {
		return service.records(id);
	}

}
