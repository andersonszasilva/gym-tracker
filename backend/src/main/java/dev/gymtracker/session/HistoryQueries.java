package dev.gymtracker.session;

import dev.gymtracker.exercise.MuscleGroup;
import dev.gymtracker.session.HistoryResponses.ExerciseHistoryPoint;
import dev.gymtracker.session.HistoryResponses.ExerciseRecords;
import dev.gymtracker.session.HistoryResponses.RecordMark;
import dev.gymtracker.session.HistoryResponses.SessionSummary;
import dev.gymtracker.shared.web.DateRange;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas de leitura do histórico (F4) em SQL nativo: as agregações ficam no banco, sem carregar
 * entidades. Séries de aquecimento não entram nas métricas (regra 1).
 */
@Repository
class HistoryQueries {

	/** Epley em SQL, igual a {@link ExerciseHistory#estimated1rm}. */
	private static final String EPLEY = "sl.weight_kg * (1 + sl.reps / 30.0)";

	private final NamedParameterJdbcTemplate jdbc;

	HistoryQueries(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** F4.1: sessões do status dado, mais recentes primeiro, filtrando por período (início) e ficha. */
	Page<SessionSummary> sessions(UUID userId, SessionStatus status, DateRange range, UUID planId, Pageable pageable) {
		var params = new MapSqlParameterSource().addValue("user", userId).addValue("status", status.name());
		var where = new StringBuilder("ws.user_id = :user and ws.status = :status");
		if (range.start() != null) {
			where.append(" and ws.started_at >= :start");
			params.addValue("start", Timestamp.from(range.start()));
		}
		if (range.end() != null) {
			where.append(" and ws.started_at < :end");
			params.addValue("end", Timestamp.from(range.end()));
		}
		if (planId != null) {
			where.append(" and ws.plan_id = :plan");
			params.addValue("plan", planId);
		}
		long total = jdbc.queryForObject("select count(*) from workout_session ws where " + where, params, Long.class);
		params.addValue("limit", pageable.getPageSize()).addValue("offset", pageable.getOffset());
		var content = jdbc.query("""
				select ws.id, ws.plan_id, ws.title, ws.status, ws.started_at, ws.finished_at,
				       count(distinct se.id) as exercise_count,
				       count(sl.id) filter (where not sl.warmup) as set_count,
				       coalesce(sum(sl.weight_kg * sl.reps) filter (where not sl.warmup), 0) as volume,
				       array_remove(array_agg(distinct e.muscle_group), null) as muscle_groups
				from workout_session ws
				left join session_exercise se on se.session_id = ws.id
				left join exercise e on e.id = se.exercise_id
				left join set_log sl on sl.session_exercise_id = se.id
				where %s
				group by ws.id
				order by ws.started_at desc, ws.id
				limit :limit offset :offset
				""".formatted(where), params, (rs, i) -> {
			Instant started = instant(rs, "started_at");
			Instant finished = instant(rs, "finished_at");
			return new SessionSummary(rs.getObject("id", UUID.class), rs.getObject("plan_id", UUID.class),
					rs.getString("title"), SessionStatus.valueOf(rs.getString("status")), started, finished,
					finished == null ? null : Duration.between(started, finished).toSeconds(),
					rs.getInt("exercise_count"), rs.getInt("set_count"), rs.getBigDecimal("volume"),
					muscleGroups(rs.getArray("muscle_groups")));
		});
		return new PageImpl<>(content, pageable, total);
	}

	/**
	 * F1.5 / F4.3: uma entrada por sessão finalizada em que o exercício teve séries, em ordem
	 * cronológica (série temporal para o gráfico), com as séries feitas.
	 */
	List<ExerciseHistoryPoint> exerciseHistory(UUID userId, UUID exerciseId, DateRange range) {
		var params = new MapSqlParameterSource().addValue("user", userId).addValue("exercise", exerciseId);
		var where = new StringBuilder();
		if (range.start() != null) {
			where.append(" and ws.finished_at >= :start");
			params.addValue("start", Timestamp.from(range.start()));
		}
		if (range.end() != null) {
			where.append(" and ws.finished_at < :end");
			params.addValue("end", Timestamp.from(range.end()));
		}
		var points = new LinkedHashMap<UUID, PointBuilder>();
		jdbc.query("""
				select ws.id, ws.title, ws.finished_at, sl.weight_kg, sl.reps, sl.warmup
				from set_log sl
				join session_exercise se on se.id = sl.session_exercise_id
				join workout_session ws on ws.id = se.session_id
				where ws.user_id = :user and ws.status = 'FINISHED' and se.exercise_id = :exercise %s
				order by ws.finished_at, ws.id, se.position, sl.set_number
				""".formatted(where), params, rs -> {
			UUID id = rs.getObject("id", UUID.class);
			points.computeIfAbsent(id, k -> {
				try {
					return new PointBuilder(id, rs.getString("title"), instant(rs, "finished_at"));
				}
				catch (SQLException e) {
					throw new IllegalStateException(e);
				}
			}).add(rs.getBigDecimal("weight_kg"), rs.getInt("reps"), rs.getBoolean("warmup"));
		});
		return points.values().stream().map(PointBuilder::build).toList();
	}

	/** F4.6: melhores marcas; empate fica com a primeira vez que foi atingida. */
	ExerciseRecords records(UUID userId, UUID exerciseId) {
		var params = new MapSqlParameterSource().addValue("user", userId).addValue("exercise", exerciseId);
		String base = """
				from set_log sl
				join session_exercise se on se.id = sl.session_exercise_id
				join workout_session ws on ws.id = se.session_id
				where ws.user_id = :user and ws.status = 'FINISHED' and se.exercise_id = :exercise
				  and not sl.warmup and sl.reps > 0
				""";
		var maxWeight = first(jdbc.query("""
				select sl.weight_kg as value, sl.weight_kg, sl.reps, ws.id, ws.finished_at %s
				  and sl.weight_kg > 0
				order by sl.weight_kg desc, sl.reps desc, ws.finished_at, sl.completed_at limit 1
				""".formatted(base), params, HistoryQueries::mark));
		var max1rm = first(jdbc.query("""
				select round(%s, 2) as value, sl.weight_kg, sl.reps, ws.id, ws.finished_at %s
				  and sl.weight_kg > 0
				order by %s desc, ws.finished_at, sl.completed_at limit 1
				""".formatted(EPLEY, base, EPLEY), params, HistoryQueries::mark));
		var maxVolume = first(jdbc.query("""
				select sum(sl.weight_kg * sl.reps) as value, null as weight_kg, null as reps, ws.id, ws.finished_at %s
				group by ws.id, ws.finished_at
				having sum(sl.weight_kg * sl.reps) > 0
				order by value desc, ws.finished_at limit 1
				""".formatted(base), params, HistoryQueries::mark));
		var repsAtWeight = jdbc.query("""
				select distinct on (sl.weight_kg) sl.reps as value, sl.weight_kg, sl.reps, ws.id, ws.finished_at %s
				order by sl.weight_kg desc, sl.reps desc, ws.finished_at, sl.completed_at
				""".formatted(base), params, HistoryQueries::mark);
		return new ExerciseRecords(exerciseId, maxWeight, max1rm, maxVolume, repsAtWeight);
	}

	private static RecordMark mark(ResultSet rs, int row) throws SQLException {
		Object reps = rs.getObject("reps");
		return new RecordMark(rs.getBigDecimal("value"), rs.getBigDecimal("weight_kg"),
				reps == null ? null : ((Number) reps).intValue(), rs.getObject("id", UUID.class),
				instant(rs, "finished_at"));
	}

	private static <T> T first(List<T> rows) {
		return rows.isEmpty() ? null : rows.getFirst();
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		Timestamp ts = rs.getTimestamp(column);
		return ts == null ? null : ts.toInstant();
	}

	private static List<MuscleGroup> muscleGroups(Array array) throws SQLException {
		if (array == null) {
			return List.of();
		}
		return Arrays.stream((Object[]) array.getArray()).map(g -> MuscleGroup.valueOf(g.toString())).sorted().toList();
	}

	/** Agrega as séries de uma sessão no histórico do exercício. */
	private static final class PointBuilder {

		private final UUID sessionId;

		private final String title;

		private final Instant finishedAt;

		private final List<ExerciseHistory.PreviousSet> sets = new ArrayList<>();

		private BigDecimal maxWeight;

		private BigDecimal best1rm;

		private BigDecimal volume = BigDecimal.ZERO;

		private int totalReps;

		PointBuilder(UUID sessionId, String title, Instant finishedAt) {
			this.sessionId = sessionId;
			this.title = title;
			this.finishedAt = finishedAt;
		}

		void add(BigDecimal weight, int reps, boolean warmup) {
			sets.add(new ExerciseHistory.PreviousSet(sets.size() + 1, weight, reps, warmup));
			if (warmup) {
				return;
			}
			volume = volume.add(weight.multiply(BigDecimal.valueOf(reps)));
			totalReps += reps;
			if (reps > 0) {
				maxWeight = maxWeight == null ? weight : maxWeight.max(weight);
				var e1rm = BigDecimal.valueOf(ExerciseHistory.estimated1rm(weight, reps)).setScale(2, RoundingMode.HALF_UP);
				best1rm = best1rm == null ? e1rm : best1rm.max(e1rm);
			}
		}

		ExerciseHistoryPoint build() {
			return new ExerciseHistoryPoint(sessionId, title, finishedAt, maxWeight, best1rm, volume, totalReps,
					List.copyOf(sets));
		}

	}

}
