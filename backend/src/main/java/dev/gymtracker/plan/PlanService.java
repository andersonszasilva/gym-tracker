package dev.gymtracker.plan;

import dev.gymtracker.exercise.ExerciseService;
import dev.gymtracker.plan.PlanResponses.PlanSummary;
import dev.gymtracker.shared.error.BusinessRuleException;
import dev.gymtracker.shared.error.FieldValidationException;
import dev.gymtracker.shared.error.NotFoundException;
import dev.gymtracker.shared.user.CurrentUser;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PlanService {

	static final int NAME_MAX = 60;

	private final WorkoutPlanRepository plans;

	private final ExerciseService exercises;

	private final CurrentUser currentUser;

	private final Clock clock;

	PlanService(WorkoutPlanRepository plans, ExerciseService exercises, CurrentUser currentUser, Clock clock) {
		this.plans = plans;
		this.exercises = exercises;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Monta o resumo dentro da transação: os itens são carregados sob demanda, em lote.
	 *
	 * @param active {@code true} só ativas, {@code false} só arquivadas, {@code null} todas
	 */
	@Transactional(readOnly = true)
	public Page<PlanSummary> list(Boolean active, Pageable pageable) {
		var page = active == null ? plans.findByUserId(currentUser.id(), pageable)
				: plans.findByUserIdAndActive(currentUser.id(), active, pageable);
		return page.map(PlanSummary::from);
	}

	/** Busca uma ficha do usuário atual (ativa ou arquivada), com os itens. Usado também pelas sessões (F3). */
	@Transactional(readOnly = true)
	public WorkoutPlan get(UUID id) {
		return plans.findByIdAndUserId(id, currentUser.id())
			.orElseThrow(() -> new NotFoundException("Ficha", id));
	}

	public WorkoutPlan create(PlanRequest request) {
		String name = normalize(request.name());
		ensureNameAvailable(name, null);
		int order = request.displayOrder() != null ? request.displayOrder() : nextDisplayOrder();
		return plans.save(new WorkoutPlan(currentUser.id(), name, blankToNull(request.description()), order,
				clock.instant()));
	}

	public WorkoutPlan update(UUID id, PlanRequest request) {
		var plan = get(id);
		String name = normalize(request.name());
		if (plan.isActive()) {
			ensureNameAvailable(name, id);
		}
		plan.update(name, blankToNull(request.description()), request.displayOrder(), clock.instant());
		return plan;
	}

	/** Soft delete: a ficha some da lista, mas as sessões feitas a partir dela continuam no histórico. Idempotente. */
	public void archive(UUID id) {
		var plan = get(id);
		if (plan.isActive()) {
			plan.setActive(false, clock.instant());
		}
	}

	public WorkoutPlan restore(UUID id) {
		var plan = get(id);
		if (!plan.isActive()) {
			ensureNameAvailable(plan.getName(), id);
			plan.setActive(true, clock.instant());
		}
		return plan;
	}

	/** F2.5: copia a ficha e os itens, com o nome "X (cópia)", ao final da lista. */
	public WorkoutPlan duplicate(UUID id) {
		var source = get(id);
		var now = clock.instant();
		var copy = new WorkoutPlan(currentUser.id(), copyName(source.getName()), source.getDescription(),
				nextDisplayOrder(), now);
		source.getItems().forEach(item -> copy.addItem(item.getExercise(), item.params(), now));
		return plans.saveAndFlush(copy);
	}

	public WorkoutPlan addItem(UUID planId, PlanItemRequest request) {
		if (request.exerciseId() == null) {
			throw new FieldValidationException("exerciseId", "não deve ser nulo");
		}
		var plan = get(planId);
		var exercise = exercises.get(request.exerciseId());
		if (!exercise.isActive()) {
			throw new BusinessRuleException("exercise-archived",
					"O exercício '%s' está arquivado; restaure-o para usá-lo em fichas".formatted(exercise.getName()));
		}
		plan.addItem(exercise, params(request), clock.instant());
		plans.flush(); // gera o id do item novo para a resposta
		return plan;
	}

	public WorkoutPlan updateItem(UUID planId, UUID itemId, PlanItemRequest request) {
		var plan = get(planId);
		plan.updateItem(itemId, params(request), clock.instant());
		return plan;
	}

	public WorkoutPlan removeItem(UUID planId, UUID itemId) {
		var plan = get(planId);
		plan.removeItem(itemId, clock.instant());
		return plan;
	}

	public WorkoutPlan reorder(UUID planId, List<UUID> itemIds) {
		var plan = get(planId);
		plan.reorder(itemIds, clock.instant());
		return plan;
	}

	private static PlanItem.Params params(PlanItemRequest r) {
		if (r.repsMin() > r.repsMax()) {
			throw new FieldValidationException("repsMax", "deve ser maior ou igual ao mínimo de repetições");
		}
		return new PlanItem.Params(r.sets(), r.repsMin(), r.repsMax(), r.restSeconds(), blankToNull(r.notes()));
	}

	private void ensureNameAvailable(String name, UUID currentId) {
		plans.findByUserIdAndActiveTrueAndNameIgnoreCase(currentUser.id(), name)
			.filter(existing -> !existing.getId().equals(currentId))
			.ifPresent(existing -> {
				throw new BusinessRuleException("plan-name-taken",
						"Já existe uma ficha ativa chamada '%s'".formatted(existing.getName()));
			});
	}

	/** "A" → "A (cópia)" → "A (cópia 2)"…, respeitando o tamanho máximo do nome. */
	private String copyName(String original) {
		for (int n = 1;; n++) {
			String suffix = n == 1 ? " (cópia)" : " (cópia %d)".formatted(n);
			String base = original.length() + suffix.length() > NAME_MAX
					? original.substring(0, NAME_MAX - suffix.length()).strip() : original;
			String candidate = base + suffix;
			if (plans.findByUserIdAndActiveTrueAndNameIgnoreCase(currentUser.id(), candidate).isEmpty()) {
				return candidate;
			}
		}
	}

	private int nextDisplayOrder() {
		return plans.maxDisplayOrder(currentUser.id()) + 1;
	}

	/** Remove espaços nas pontas e espaços repetidos. */
	private static String normalize(String name) {
		return name.strip().replaceAll("\\s+", " ");
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
