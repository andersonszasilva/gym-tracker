package dev.gymtracker.session;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Fica no módulo de sessões (que conhece o histórico), embora a rota seja do exercício. */
@Tag(name = "Exercícios")
@RestController
class LastPerformanceController {

	private final SessionService service;

	LastPerformanceController(SessionService service) {
		this.service = service;
	}

	@Operation(summary = "Última execução do exercício",
			description = "F3.5: séries da última sessão finalizada em que ele foi feito; 204 se nunca foi.")
	@GetMapping("/api/v1/exercises/{id}/last-performance")
	ResponseEntity<ExerciseHistory.Previous> lastPerformance(@PathVariable UUID id) {
		return service.lastPerformance(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

}
