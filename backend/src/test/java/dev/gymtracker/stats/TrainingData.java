package dev.gymtracker.stats;

import dev.gymtracker.shared.user.CurrentUser;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Insere treinos direto no banco para os testes de estatísticas. */
final class TrainingData {

	static final ZoneId SP = ZoneId.of("America/Sao_Paulo");

	private final JdbcTemplate jdbc;

	TrainingData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Série: carga, reps, aquecimento. */
	record S(String weight, int reps, boolean warmup) {

		static S of(String weight, int reps) {
			return new S(weight, reps, false);
		}

	}

	record E(String exerciseId, List<S> sets) {
	}

	/** Treino de 1 h começando em {@code localStart} (horário de São Paulo). */
	String session(LocalDateTime localStart, String status, List<E> entries) {
		var start = localStart.atZone(SP).toInstant();
		String id = UUID.randomUUID().toString();
		jdbc.update("""
				insert into workout_session (id, user_id, title, status, started_at, finished_at)
				values (?::uuid, ?, 'Treino', ?, ?, ?)
				""", id, CurrentUser.OWNER_ID, status, Timestamp.from(start),
				"FINISHED".equals(status) ? Timestamp.from(start.plusSeconds(3600)) : null);
		int position = 1;
		for (var entry : entries) {
			String entryId = UUID.randomUUID().toString();
			jdbc.update("""
					insert into session_exercise (id, session_id, exercise_id, position, rest_seconds)
					values (?::uuid, ?::uuid, ?::uuid, ?, 90)
					""", entryId, id, entry.exerciseId(), position++);
			int n = 1;
			for (var set : entry.sets()) {
				jdbc.update("""
						insert into set_log (session_exercise_id, set_number, weight_kg, reps, warmup, completed_at)
						values (?::uuid, ?, ?, ?, ?, ?)
						""", entryId, n, new BigDecimal(set.weight()), set.reps(), set.warmup(),
						Timestamp.from(start.plusSeconds(120L * n)));
				n++;
			}
		}
		return id;
	}

	/**
	 * Dataset grande em SQL: {@code perWeek} treinos por semana durante {@code weeks} semanas até
	 * {@code lastDay}, cada um com todos os exercícios dados, 4 séries + 1 aquecimento.
	 */
	void bulk(java.time.LocalDate lastDay, int weeks, int perWeek, List<String> exerciseIds) {
		jdbc.update("""
				with s as (
				    insert into workout_session (user_id, title, status, started_at, finished_at)
				    select ?, 'Treino', 'FINISHED', t, t + interval '1 hour'
				    from (select (cast(? as date) - (w * 7 + d * 2) + time '18:00') at time zone 'America/Sao_Paulo' as t
				          from generate_series(0, ? - 1) w, generate_series(0, ? - 1) d) x
				    returning id, started_at
				),
				e as (
				    insert into session_exercise (session_id, exercise_id, position, rest_seconds)
				    select s.id, ex.id::uuid, ex.pos, 90
				    from s, unnest(?::text[]) with ordinality as ex(id, pos)
				    returning id, session_id, position
				)
				insert into set_log (session_exercise_id, set_number, weight_kg, reps, warmup, completed_at)
				select e.id, n, 40 + e.position * 5 + (n % 3) * 2.5, 8 + n % 4, n = 1, now()
				from e, generate_series(1, 5) n
				""", CurrentUser.OWNER_ID, lastDay, weeks, perWeek, exerciseIds.toArray(String[]::new));
		jdbc.execute("analyze workout_session; analyze session_exercise; analyze set_log");
	}

}
