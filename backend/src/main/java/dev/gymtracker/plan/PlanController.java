package dev.gymtracker.plan;

import dev.gymtracker.plan.PlanResponses.PlanDetail;
import dev.gymtracker.plan.PlanResponses.PlanSummary;
import dev.gymtracker.shared.web.ActiveParam;
import dev.gymtracker.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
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

@Tag(name = "Fichas", description = "F2: planejamento de treinos")
@RestController
@RequestMapping("/api/v1/plans")
class PlanController {

	private final PlanService service;

	PlanController(PlanService service) {
		this.service = service;
	}

	@Operation(summary = "Listar fichas",
			description = "active: true (padrão), false = arquivadas, all = todas. Ordem padrão: displayOrder, nome.")
	@GetMapping
	PageResponse<PlanSummary> list(@RequestParam(defaultValue = "true") String active,
			@PageableDefault(size = 50, sort = { "displayOrder", "name" }) Pageable pageable) {
		return PageResponse.of(service.list(ActiveParam.parse(active), pageable), summary -> summary);
	}

	@Operation(summary = "Detalhar ficha, com os itens na ordem")
	@GetMapping("/{id}")
	PlanDetail get(@PathVariable UUID id) {
		return PlanDetail.from(service.get(id));
	}

	@Operation(summary = "Criar ficha")
	@PostMapping
	ResponseEntity<PlanDetail> create(@Valid @RequestBody PlanRequest request) {
		return created(service.create(request));
	}

	@Operation(summary = "Atualizar nome, descrição e ordem de exibição")
	@PutMapping("/{id}")
	PlanDetail update(@PathVariable UUID id, @Valid @RequestBody PlanRequest request) {
		return PlanDetail.from(service.update(id, request));
	}

	@Operation(summary = "Arquivar ficha", description = "Soft delete; as sessões feitas a partir dela continuam no histórico.")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void archive(@PathVariable UUID id) {
		service.archive(id);
	}

	@Operation(summary = "Restaurar ficha arquivada")
	@PostMapping("/{id}/restore")
	PlanDetail restore(@PathVariable UUID id) {
		return PlanDetail.from(service.restore(id));
	}

	@Operation(summary = "Duplicar ficha", description = "Copia nome (com sufixo \"(cópia)\"), descrição e itens.")
	@PostMapping("/{id}/duplicate")
	ResponseEntity<PlanDetail> duplicate(@PathVariable UUID id) {
		return created(service.duplicate(id));
	}

	@Operation(summary = "Adicionar exercício ao final da ficha", description = "Devolve a ficha completa.")
	@PostMapping("/{id}/exercises")
	@ResponseStatus(HttpStatus.CREATED)
	PlanDetail addItem(@PathVariable UUID id, @Valid @RequestBody PlanItemRequest request) {
		return PlanDetail.from(service.addItem(id, request));
	}

	@Operation(summary = "Reordenar itens", description = "Body: todos os ids dos itens, na nova ordem.")
	@PutMapping("/{id}/exercises/order")
	PlanDetail reorder(@PathVariable UUID id, @RequestBody @NotNull List<@NotNull UUID> itemIds) {
		return PlanDetail.from(service.reorder(id, itemIds));
	}

	@Operation(summary = "Editar séries, repetições, descanso e observação de um item",
			description = "O exercício do item não muda (exerciseId é ignorado).")
	@PutMapping("/{id}/exercises/{itemId}")
	PlanDetail updateItem(@PathVariable UUID id, @PathVariable UUID itemId,
			@Valid @RequestBody PlanItemRequest request) {
		return PlanDetail.from(service.updateItem(id, itemId, request));
	}

	@Operation(summary = "Remover item", description = "Os demais itens são renumerados.")
	@DeleteMapping("/{id}/exercises/{itemId}")
	PlanDetail removeItem(@PathVariable UUID id, @PathVariable UUID itemId) {
		return PlanDetail.from(service.removeItem(id, itemId));
	}

	private static ResponseEntity<PlanDetail> created(WorkoutPlan plan) {
		return ResponseEntity.created(URI.create("/api/v1/plans/" + plan.getId())).body(PlanDetail.from(plan));
	}

}
