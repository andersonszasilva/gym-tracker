package dev.gymtracker.exercise;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface ExerciseRepository extends JpaRepository<Exercise, UUID>, JpaSpecificationExecutor<Exercise> {

	Optional<Exercise> findByIdAndUserId(UUID id, UUID userId);

	Optional<Exercise> findByUserIdAndNameIgnoreCase(UUID userId, String name);

}
