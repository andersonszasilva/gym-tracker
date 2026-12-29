package dev.gymtracker.plan;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface WorkoutPlanRepository extends JpaRepository<WorkoutPlan, UUID> {

	/** Detalhe: já traz os itens e seus exercícios. */
	@EntityGraph(attributePaths = { "items", "items.exercise" })
	Optional<WorkoutPlan> findByIdAndUserId(UUID id, UUID userId);

	Page<WorkoutPlan> findByUserId(UUID userId, Pageable pageable);

	Page<WorkoutPlan> findByUserIdAndActive(UUID userId, boolean active, Pageable pageable);

	Optional<WorkoutPlan> findByUserIdAndActiveTrueAndNameIgnoreCase(UUID userId, String name);

	@Query("select coalesce(max(p.displayOrder), 0) from WorkoutPlan p where p.userId = :userId")
	int maxDisplayOrder(UUID userId);

}
