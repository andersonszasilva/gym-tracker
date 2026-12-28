package dev.gymtracker.exercise;

import dev.gymtracker.shared.error.BadRequestException;
import dev.gymtracker.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Exercícios", description = "F1: catálogo de exercícios")
@RestController
@RequestMapping("/api/v1/exercises")
class ExerciseController {

	private final ExerciseService service;

	ExerciseController(ExerciseService service) {
		this.service = service;
	}

	@Operation(summary = "Listar e filtrar exercícios",
			description = "active: true (padrão) = ativos, false = arquivados, all = todos. Ordenação padrão: nome.")
	@GetMapping
	PageResponse<ExerciseResponse> list(@RequestParam(required = false) MuscleGroup muscleGroup,
			@RequestParam(required = false) Equipment equipment, @RequestParam(required = false) String q,
			@RequestParam(defaultValue = "true") String active,
			@PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
		var filter = new ExerciseFilter(muscleGroup, equipment, q, parseActive(active));
		return PageResponse.of(service.list(filter, pageable), ExerciseResponse::from);
	}

	@Operation(summary = "Detalhar exercício")
	@GetMapping("/{id}")
	ExerciseResponse get(@PathVariable UUID id) {
		return ExerciseResponse.from(service.get(id));
	}

	@Operation(summary = "Criar exercício")
	@PostMapping
	ResponseEntity<ExerciseResponse> create(@Valid @RequestBody ExerciseRequest request) {
		var created = ExerciseResponse.from(service.create(request));
		return ResponseEntity.created(URI.create("/api/v1/exercises/" + created.id())).body(created);
	}

	@Operation(summary = "Atualizar exercício")
	@PutMapping("/{id}")
	ExerciseResponse update(@PathVariable UUID id, @Valid @RequestBody ExerciseRequest request) {
		return ExerciseResponse.from(service.update(id, request));
	}

	@Operation(summary = "Arquivar exercício", description = "Soft delete: some do catálogo, permanece no histórico.")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void archive(@PathVariable UUID id) {
		service.archive(id);
	}

	@Operation(summary = "Restaurar exercício arquivado")
	@PostMapping("/{id}/restore")
	ExerciseResponse restore(@PathVariable UUID id) {
		return ExerciseResponse.from(service.restore(id));
	}

	private static Boolean parseActive(String value) {
		return switch (value.toLowerCase()) {
			case "true" -> Boolean.TRUE;
			case "false" -> Boolean.FALSE;
			case "all" -> null;
			default -> throw new BadRequestException("active deve ser true, false ou all");
		};
	}

}
