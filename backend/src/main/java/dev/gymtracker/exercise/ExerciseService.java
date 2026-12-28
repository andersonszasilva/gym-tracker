package dev.gymtracker.exercise;

import dev.gymtracker.shared.error.BusinessRuleException;
import dev.gymtracker.shared.error.NotFoundException;
import dev.gymtracker.shared.user.CurrentUser;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ExerciseService {

	private final ExerciseRepository repository;

	private final CurrentUser currentUser;

	private final Clock clock;

	ExerciseService(ExerciseRepository repository, CurrentUser currentUser, Clock clock) {
		this.repository = repository;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Page<Exercise> list(ExerciseFilter filter, Pageable pageable) {
		return repository.findAll(filter.toSpecification(currentUser.id()), pageable);
	}

	/** Busca um exercício do usuário atual (ativo ou arquivado). Usado também por outras funcionalidades. */
	@Transactional(readOnly = true)
	public Exercise get(UUID id) {
		return repository.findByIdAndUserId(id, currentUser.id())
			.orElseThrow(() -> new NotFoundException("Exercício", id));
	}

	public Exercise create(ExerciseRequest request) {
		String name = normalize(request.name());
		ensureNameAvailable(name, null);
		var exercise = new Exercise(currentUser.id(), clock.instant());
		apply(exercise, request, name);
		return repository.save(exercise);
	}

	public Exercise update(UUID id, ExerciseRequest request) {
		var exercise = get(id);
		String name = normalize(request.name());
		ensureNameAvailable(name, id);
		apply(exercise, request, name);
		return exercise;
	}

	/** F1.4: nunca exclui fisicamente, para preservar o histórico. Idempotente. */
	public void archive(UUID id) {
		var exercise = get(id);
		if (exercise.isActive()) {
			exercise.setActive(false, clock.instant());
		}
	}

	public Exercise restore(UUID id) {
		var exercise = get(id);
		if (!exercise.isActive()) {
			exercise.setActive(true, clock.instant());
		}
		return exercise;
	}

	private void apply(Exercise exercise, ExerciseRequest r, String name) {
		exercise.update(name, r.muscleGroup(), r.equipment(), blankToNull(r.description()),
				blankToNull(r.instructions()), clock.instant());
	}

	private void ensureNameAvailable(String name, UUID currentId) {
		repository.findByUserIdAndNameIgnoreCase(currentUser.id(), name)
			.filter(existing -> !existing.getId().equals(currentId))
			.ifPresent(existing -> {
				String hint = existing.isActive() ? "" : " (arquivado; restaure-o em vez de criar outro)";
				throw new BusinessRuleException("exercise-name-taken",
						"Já existe um exercício chamado '%s'%s".formatted(existing.getName(), hint));
			});
	}

	/** Remove espaços nas pontas e espaços repetidos. */
	private static String normalize(String name) {
		return name.strip().replaceAll("\\s+", " ");
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
