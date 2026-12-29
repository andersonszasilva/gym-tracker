package dev.gymtracker.stats;

import dev.gymtracker.exercise.ExerciseService;
import dev.gymtracker.shared.error.BadRequestException;
import dev.gymtracker.shared.user.CurrentUser;
import dev.gymtracker.stats.StatsResponses.ExerciseProgression;
import dev.gymtracker.stats.StatsResponses.MuscleGroupShare;
import dev.gymtracker.stats.StatsResponses.PeriodSeries;
import dev.gymtracker.stats.StatsResponses.Summary;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dashboard e estatísticas (F5): só leitura. */
@Service
@Transactional(readOnly = true)
public class StatsService {

	static final int DEFAULT_TOP = 3;

	static final int MAX_EXERCISES = 5;

	private final StatsQueries queries;

	private final ExerciseService exercises;

	private final CurrentUser currentUser;

	private final Clock clock;

	StatsService(StatsQueries queries, ExerciseService exercises, CurrentUser currentUser, Clock clock) {
		this.queries = queries;
		this.exercises = exercises;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	Summary summary(LocalDate from, LocalDate to) {
		return queries.summary(currentUser.id(), StatsPeriod.resolve(from, to, clock));
	}

	PeriodSeries perPeriod(String granularity, LocalDate from, LocalDate to) {
		var g = Granularity.parse(granularity);
		var period = StatsPeriod.resolve(from, to, clock);
		return new PeriodSeries(g, period.from(), period.to(), queries.perPeriod(currentUser.id(), period, g));
	}

	List<MuscleGroupShare> muscleGroups(LocalDate from, LocalDate to) {
		return queries.muscleGroups(currentUser.id(), StatsPeriod.resolve(from, to, clock));
	}

	/** Exercícios pedidos (até 5) ou, sem lista, os {@code limit} mais feitos no período. */
	List<ExerciseProgression> progression(List<UUID> exerciseIds, Integer limit, LocalDate from, LocalDate to) {
		var period = StatsPeriod.resolve(from, to, clock);
		List<UUID> ids;
		if (exerciseIds == null || exerciseIds.isEmpty()) {
			int top = limit == null ? DEFAULT_TOP : limit;
			if (top < 1 || top > MAX_EXERCISES) {
				throw new BadRequestException("limit deve estar entre 1 e " + MAX_EXERCISES);
			}
			ids = queries.topExercises(currentUser.id(), period, top);
		}
		else {
			ids = exerciseIds.stream().distinct().toList();
			if (ids.size() > MAX_EXERCISES) {
				throw new BadRequestException("no máximo %d exercícios por vez".formatted(MAX_EXERCISES));
			}
			ids.forEach(exercises::get); // 404 se algum não existir
		}
		return queries.progression(currentUser.id(), period, ids);
	}

}
