package dev.gymtracker.session;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, UUID> {

	/** Detalhe: já traz os exercícios; as séries vêm em lote (default_batch_fetch_size). */
	@EntityGraph(attributePaths = { "exercises", "exercises.exercise" })
	Optional<WorkoutSession> findByIdAndUserId(UUID id, UUID userId);

	Optional<WorkoutSession> findFirstByUserIdAndStatus(UUID userId, SessionStatus status);

}
