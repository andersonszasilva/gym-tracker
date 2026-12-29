package dev.gymtracker.session;

import dev.gymtracker.session.SessionRequests.AddExercise;
import dev.gymtracker.session.SessionRequests.SetInput;
import dev.gymtracker.session.SessionRequests.Start;
import dev.gymtracker.session.SessionRequests.UpdateExercise;
import dev.gymtracker.session.SessionRequests.UpdateNotes;
import dev.gymtracker.session.SessionResponses.SessionDetail;
import dev.gymtracker.session.SessionResponses.SetResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Treinos", description = "F3: execução dos treinos")
@RestController
@RequestMapping("/api/v1/sessions")
class SessionController {

	private final SessionService service;

	SessionController(SessionService service) {
		this.service = service;
	}

	@Operation(summary = "Iniciar treino", description = "Body {\"planId\": ...} copia os itens da ficha; {} = treino livre. "
			+ "409 session-in-progress se já houver um em andamento.")
	@PostMapping
	ResponseEntity<SessionDetail> start(@RequestBody(required = false) Start request) {
		var session = service.start(request == null ? null : request.planId());
		return ResponseEntity.created(URI.create("/api/v1/sessions/" + session.id())).body(session);
	}

	@Operation(summary = "Treino em andamento", description = "204 se não houver.")
	@GetMapping("/current")
	ResponseEntity<SessionDetail> current() {
		return service.current().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

	@Operation(summary = "Detalhar treino", description = "Exercícios, séries, volume e a última execução de cada exercício.")
	@GetMapping("/{id}")
	SessionDetail get(@PathVariable UUID id) {
		return service.get(id);
	}

	@Operation(summary = "Atualizar observações do treino")
	@PatchMapping("/{id}")
	SessionDetail updateNotes(@PathVariable UUID id, @Valid @RequestBody UpdateNotes request) {
		return service.updateNotes(id, request.notes());
	}

	@Operation(summary = "Finalizar treino", description = "409 session-empty sem nenhuma série registrada.")
	@PostMapping("/{id}/finish")
	SessionDetail finish(@PathVariable UUID id) {
		return service.finish(id);
	}

	@Operation(summary = "Cancelar treino", description = "Fica fora do histórico e das estatísticas.")
	@PostMapping("/{id}/cancel")
	SessionDetail cancel(@PathVariable UUID id) {
		return service.cancel(id);
	}

	@Operation(summary = "Adicionar exercício ao final do treino")
	@PostMapping("/{id}/exercises")
	@ResponseStatus(HttpStatus.CREATED)
	SessionDetail addExercise(@PathVariable UUID id, @Valid @RequestBody AddExercise request) {
		return service.addExercise(id, request);
	}

	@Operation(summary = "Trocar exercício, ajustar descanso ou observação",
			description = "Campos nulos não mudam. Trocar só antes de registrar séries (409 exercise-has-sets).")
	@PatchMapping("/{id}/exercises/{entryId}")
	SessionDetail updateExercise(@PathVariable UUID id, @PathVariable UUID entryId,
			@Valid @RequestBody UpdateExercise request) {
		return service.updateExercise(id, entryId, request);
	}

	@Operation(summary = "Remover exercício do treino")
	@DeleteMapping("/{id}/exercises/{entryId}")
	SessionDetail removeExercise(@PathVariable UUID id, @PathVariable UUID entryId) {
		return service.removeExercise(id, entryId);
	}

	@Operation(summary = "Registrar série", description = "Devolve o descanso a cronometrar e os recordes batidos (newRecords).")
	@PostMapping("/{id}/exercises/{entryId}/sets")
	@ResponseStatus(HttpStatus.CREATED)
	SetResult addSet(@PathVariable UUID id, @PathVariable UUID entryId, @Valid @RequestBody SetInput input) {
		return service.addSet(id, entryId, input);
	}

	@Operation(summary = "Corrigir série")
	@PutMapping("/{id}/exercises/{entryId}/sets/{setId}")
	SessionDetail updateSet(@PathVariable UUID id, @PathVariable UUID entryId, @PathVariable UUID setId,
			@Valid @RequestBody SetInput input) {
		return service.updateSet(id, entryId, setId, input);
	}

	@Operation(summary = "Excluir série", description = "As demais são renumeradas.")
	@DeleteMapping("/{id}/exercises/{entryId}/sets/{setId}")
	SessionDetail removeSet(@PathVariable UUID id, @PathVariable UUID entryId, @PathVariable UUID setId) {
		return service.removeSet(id, entryId, setId);
	}

}
