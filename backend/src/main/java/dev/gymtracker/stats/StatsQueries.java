package dev.gymtracker.stats;

import dev.gymtracker.exercise.Equipment;
import dev.gymtracker.exercise.MuscleGroup;
import dev.gymtracker.stats.StatsResponses.ExerciseProgression;
import dev.gymtracker.stats.StatsResponses.ExerciseRef;
import dev.gymtracker.stats.StatsResponses.MuscleGroupShare;
import dev.gymtracker.stats.StatsResponses.PeriodPoint;
import dev.gymtracker.stats.StatsResponses.ProgressionPoint;
import dev.gymtracker.stats.StatsResponses.Summary;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Agregações do dashboard (F5) em SQL. Treinos entram pelo dia local de início
 * ({@code America/Sao_Paulo}); só {@code FINISHED}; aquecimento fora das métricas de séries.
 */
@Repository
class StatsQueries {

	private static final String LOCAL_START = "(ws.started_at at time zone 'America/Sao_Paulo')";

	/** Treinos finalizados do usuário no período. */
	private static final String SESSIONS_IN_PERIOD = """
			ws.user_id = :user and ws.status = 'FINISHED' and ws.started_at >= :start and ws.started_at < :end
			""";

	private final NamedParameterJdbcTemplate jdbc;

	StatsQueries(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	private static MapSqlParameterSource params(UUID userId, StatsPeriod period) {
		return new MapSqlParameterSource().addValue("user", userId)
			.addValue("start", Timestamp.from(period.startInstant()))
			.addValue("end", Timestamp.from(period.endInstant()))
			.addValue("fromDate", period.from())
			.addValue("toDate", period.to());
	}

	Summary summary(UUID userId, StatsPeriod period) {
		var p = params(userId, period);
		var sessions = jdbc.queryForMap("""
				select count(*) as sessions,
				       count(distinct %s::date) as active_days,
				       avg(extract(epoch from ws.finished_at - ws.started_at)) as avg_duration,
				       (select count(*) from workout_session t where t.user_id = :user and t.status = 'FINISHED') as total
				from workout_session ws
				where %s
				""".formatted(LOCAL_START, SESSIONS_IN_PERIOD), p);
		var sets = jdbc.queryForMap("""
				select count(*) as sets, coalesce(sum(sl.reps), 0) as reps,
				       coalesce(sum(sl.weight_kg * sl.reps), 0) as volume
				from workout_session ws
				join session_exercise se on se.session_id = ws.id
				join set_log sl on sl.session_exercise_id = se.id
				where %s and not sl.warmup
				""".formatted(SESSIONS_IN_PERIOD), p);
		var avg = (Number) sessions.get("avg_duration");
		return new Summary(period.from(), period.to(), intOf(sessions.get("sessions")), intOf(sessions.get("total")),
				intOf(sessions.get("active_days")), intOf(sets.get("sets")), intOf(sets.get("reps")),
				(BigDecimal) sets.get("volume"), avg == null ? null : Math.round(avg.doubleValue()));
	}

	/** F5.2 / F5.3: um ponto por período do intervalo, inclusive os vazios. */
	List<PeriodPoint> perPeriod(UUID userId, StatsPeriod period, Granularity granularity) {
		String unit = granularity.sql();
		return jdbc.query("""
				with buckets as (
				    select generate_series(date_trunc('%1$s', cast(:fromDate as date)),
				                           date_trunc('%1$s', cast(:toDate as date)),
				                           interval '1 %1$s')::date as period
				),
				per_session as (
				    select date_trunc('%1$s', %2$s)::date as period,
				           count(sl.id) filter (where not sl.warmup) as sets,
				           coalesce(sum(sl.weight_kg * sl.reps) filter (where not sl.warmup), 0) as volume
				    from workout_session ws
				    left join session_exercise se on se.session_id = ws.id
				    left join set_log sl on sl.session_exercise_id = se.id
				    where %3$s
				    group by ws.id, 1
				)
				select b.period, count(s.period) as sessions,
				       coalesce(sum(s.sets), 0) as sets, coalesce(sum(s.volume), 0) as volume
				from buckets b
				left join per_session s on s.period = b.period
				group by b.period
				order by b.period
				""".formatted(unit, LOCAL_START, SESSIONS_IN_PERIOD), params(userId, period),
				(rs, i) -> new PeriodPoint(rs.getObject("period", java.time.LocalDate.class), rs.getInt("sessions"),
						rs.getInt("sets"), rs.getBigDecimal("volume")));
	}

	/** F5.5: séries válidas e volume por grupo muscular, do maior número de séries para o menor. */
	List<MuscleGroupShare> muscleGroups(UUID userId, StatsPeriod period) {
		return jdbc.query("""
				select e.muscle_group, count(*) as sets, coalesce(sum(sl.weight_kg * sl.reps), 0) as volume
				from workout_session ws
				join session_exercise se on se.session_id = ws.id
				join exercise e on e.id = se.exercise_id
				join set_log sl on sl.session_exercise_id = se.id
				where %s and not sl.warmup
				group by e.muscle_group
				order by sets desc, volume desc, e.muscle_group
				""".formatted(SESSIONS_IN_PERIOD), params(userId, period), (rs, i) -> {
			var group = MuscleGroup.valueOf(rs.getString("muscle_group"));
			return new MuscleGroupShare(group, group.label(), rs.getInt("sets"), rs.getBigDecimal("volume"));
		});
	}

	/** Exercícios mais feitos no período (número de treinos com séries válidas). */
	List<UUID> topExercises(UUID userId, StatsPeriod period, int limit) {
		var p = params(userId, period).addValue("limit", limit);
		return jdbc.queryForList("""
				select se.exercise_id
				from workout_session ws
				join session_exercise se on se.session_id = ws.id
				join exercise e on e.id = se.exercise_id
				join set_log sl on sl.session_exercise_id = se.id
				where %s and not sl.warmup and sl.reps > 0
				group by se.exercise_id, e.name
				order by count(distinct ws.id) desc, e.name
				limit :limit
				""".formatted(SESSIONS_IN_PERIOD), p, UUID.class);
	}

	/** F5.4: melhor carga e 1RM estimado por treino, na ordem dos ids pedidos. */
	List<ExerciseProgression> progression(UUID userId, StatsPeriod period, List<UUID> exerciseIds) {
		if (exerciseIds.isEmpty()) {
			return List.of();
		}
		var p = params(userId, period).addValue("ids", exerciseIds);
		var refs = new LinkedHashMap<UUID, ExerciseRef>();
		jdbc.query("select id, name, muscle_group, equipment from exercise where user_id = :user and id in (:ids)", p,
				rs -> {
					var id = rs.getObject("id", UUID.class);
					refs.put(id, new ExerciseRef(id, rs.getString("name"), MuscleGroup.valueOf(rs.getString("muscle_group")),
							Equipment.valueOf(rs.getString("equipment"))));
				});
		var points = new LinkedHashMap<UUID, List<ProgressionPoint>>();
		jdbc.query("""
				select se.exercise_id, ws.id as session_id, %s::date as day,
				       max(sl.weight_kg) as max_weight,
				       max(sl.weight_kg * (1 + sl.reps / 30.0)) as best_1rm
				from workout_session ws
				join session_exercise se on se.session_id = ws.id
				join set_log sl on sl.session_exercise_id = se.id
				where %s and se.exercise_id in (:ids) and not sl.warmup and sl.reps > 0
				group by se.exercise_id, ws.id, ws.started_at
				order by ws.started_at
				""".formatted(LOCAL_START, SESSIONS_IN_PERIOD), p, rs -> {
			points.computeIfAbsent(rs.getObject("exercise_id", UUID.class), k -> new ArrayList<>())
				.add(new ProgressionPoint(rs.getObject("day", java.time.LocalDate.class),
						rs.getObject("session_id", UUID.class), rs.getBigDecimal("max_weight"),
						rs.getBigDecimal("best_1rm").setScale(2, RoundingMode.HALF_UP)));
		});
		var result = new ArrayList<ExerciseProgression>();
		for (UUID id : exerciseIds) {
			var ref = refs.get(id);
			if (ref != null) {
				var list = points.getOrDefault(id, List.of());
				result.add(new ExerciseProgression(ref, list.size(), list));
			}
		}
		return result;
	}

	private static int intOf(Object value) {
		return value == null ? 0 : ((Number) value).intValue();
	}

}
