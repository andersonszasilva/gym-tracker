package dev.gymtracker.session;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, UUID> {

	/** Detalhe: já traz os exercícios; as séries vêm em lote (default_batch_fetch_size). */
	@EntityGraph(attributePaths = { "exercises", "exercises.exercise" })
	Optional<WorkoutSession> findByIdAndUserId(UUID id, UUID userId);

	Optional<WorkoutSession> findFirstByUserIdAndStatus(UUID userId, SessionStatus status);

	/** Sessões finalizadas da ficha iniciadas antes de {@code before}, da mais recente para a mais antiga. */
	@Query("""
			select ws from WorkoutSession ws
			where ws.userId = :user and ws.planId = :plan and ws.status = dev.gymtracker.session.SessionStatus.FINISHED
			  and ws.startedAt < :before and ws.id <> :exclude
			order by ws.startedAt desc
			""")
	List<WorkoutSession> findPreviousOfPlan(UUID user, UUID plan, Instant before, UUID exclude, Pageable pageable);

}
