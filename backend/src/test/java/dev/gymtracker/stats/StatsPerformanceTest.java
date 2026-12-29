package dev.gymtracker.stats;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Alvo de desempenho (§4): p95 &lt; 300 ms nas consultas do dashboard com ~5 anos de dados
 * (4 treinos/semana × 260 semanas × 5 exercícios × 5 séries ≈ 26 mil séries).
 */
class StatsPerformanceTest extends IntegrationTest {

	private static final int RUNS = 20;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager em;

	@Test
	void dashboardResponderDentroDoAlvoCom5AnosDeDados() {
		var ids = new ArrayList<String>();
		for (String group : List.of("PEITO", "COSTAS", "OMBROS", "QUADRICEPS", "BICEPS")) {
			ids.add(read(post("/api/v1/exercises", """
					{"name": "Perf %s", "muscleGroup": "%s", "equipment": "BARRA"}
					""".formatted(group, group)).exchange(), "$.id"));
		}
		em.flush();
		LocalDate today = LocalDate.now(TrainingData.SP);
		new TrainingData(jdbc).bulk(today, 260, 4, ids);
		assertThat(jdbc.queryForObject("select count(*) from set_log", Long.class)).isGreaterThan(25_000);

		String from = today.minusYears(5).toString();
		var uris = List.of(
				"/api/v1/stats/summary?from=" + from,
				"/api/v1/stats/frequency?granularity=WEEK&from=" + from,
				"/api/v1/stats/volume?granularity=MONTH&from=" + from,
				"/api/v1/stats/muscle-groups?from=" + from,
				"/api/v1/stats/progression?from=" + from,
				"/api/v1/stats/summary",
				"/api/v1/stats/progression");
		for (String uri : uris) {
			assertThat(get(uri)).hasStatus(HttpStatus.OK); // aquece
			long[] times = new long[RUNS];
			for (int i = 0; i < RUNS; i++) {
				long start = System.nanoTime();
				assertThat(get(uri)).hasStatus(HttpStatus.OK);
				times[i] = (System.nanoTime() - start) / 1_000_000;
			}
			Arrays.sort(times);
			long p95 = times[(int) Math.ceil(RUNS * 0.95) - 1];
			System.out.printf("p95 %4d ms  %s%n", p95, uri);
			assertThat(p95).as("p95 de %s", uri).isLessThan(300);
		}
	}

}
