package dev.gymtracker.stats;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import dev.gymtracker.stats.TrainingData.E;
import dev.gymtracker.stats.TrainingData.S;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F5 sobre um conjunto pequeno e conferível à mão (junho–julho de 2026):
 * <pre>
 * seg 01/06 18:00  supino aq. 40×12 + 3×(60×8); tríceps 2×(20×12)   volume 1920
 * qui 04/06 18:00  remada 2×(50×10)                                    volume 1000
 * dom 07/06 22:30  supino 62,5×8 (já é segunda 08/06 em UTC)           volume  500
 * qua 10/06        cancelado: supino 300×5 (não conta)
 * seg 15/06 18:00  supino 3×(65×8)                                     volume 1560
 * qui 02/07 18:00  remada 2×(52,5×10)                                  volume 1050
 * </pre>
 */
class StatsApiTest extends IntegrationTest {

	private static final String BASE = "/api/v1/stats";

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager em;

	private TrainingData data;

	private String supino;

	private String triceps;

	private String remada;

	@BeforeEach
	void dataset() {
		supino = exercise("Supino stats", "PEITO");
		triceps = exercise("Tríceps stats", "TRICEPS");
		remada = exercise("Remada stats", "COSTAS");
		em.flush();
		data = new TrainingData(jdbc);
		data.session(LocalDateTime.of(2026, 6, 1, 18, 0), "FINISHED", List.of(
				new E(supino, List.of(new S("40", 12, true), S.of("60", 8), S.of("60", 8), S.of("60", 8))),
				new E(triceps, List.of(S.of("20", 12), S.of("20", 12)))));
		data.session(LocalDateTime.of(2026, 6, 4, 18, 0), "FINISHED",
				List.of(new E(remada, List.of(S.of("50", 10), S.of("50", 10)))));
		data.session(LocalDateTime.of(2026, 6, 7, 22, 30), "FINISHED", List.of(new E(supino, List.of(S.of("62.5", 8)))));
		data.session(LocalDateTime.of(2026, 6, 10, 18, 0), "CANCELLED", List.of(new E(supino, List.of(S.of("300", 5)))));
		data.session(LocalDateTime.of(2026, 6, 15, 18, 0), "FINISHED",
				List.of(new E(supino, List.of(S.of("65", 8), S.of("65", 8), S.of("65", 8)))));
		data.session(LocalDateTime.of(2026, 7, 2, 18, 0), "FINISHED",
				List.of(new E(remada, List.of(S.of("52.5", 10), S.of("52.5", 10)))));
	}

	private String exercise(String name, String group) {
		var result = post("/api/v1/exercises", """
				{"name": "%s", "muscleGroup": "%s", "equipment": "BARRA"}
				""".formatted(name, group)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	// ---------- F5.1 ----------

	@Test
	void totaisDoPeriodo() {
		var result = get(BASE + "/summary?from=2026-06-01&to=2026-07-31").exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.sessions").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.totalSessions").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.activeDays").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.sets").isEqualTo(13); // sem aquecimento nem cancelado
		assertThat(result).bodyJson().extractingPath("$.reps").isEqualTo(120);
		assertThat(result).bodyJson().extractingPath("$.volumeKg").isEqualTo(6030.0);
		assertThat(result).bodyJson().extractingPath("$.averageDurationSeconds").isEqualTo(3600);

		var june = get(BASE + "/summary?from=2026-06-01&to=2026-06-30").exchange();
		assertThat(june).bodyJson().extractingPath("$.sessions").isEqualTo(4);
		assertThat(june).bodyJson().extractingPath("$.totalSessions").isEqualTo(5);
	}

	@Test
	void diaLocalDeSaoPauloNaoOUtc() {
		assertThat(get(BASE + "/summary?from=2026-06-07&to=2026-06-07").exchange())
			.bodyJson().extractingPath("$.sessions").isEqualTo(1);
		assertThat(get(BASE + "/summary?from=2026-06-08&to=2026-06-08").exchange())
			.bodyJson().extractingPath("$.sessions").isEqualTo(0);
	}

	@Test
	void periodoSemTreinos() {
		var result = get(BASE + "/summary?from=2026-01-01&to=2026-01-31").exchange();
		assertThat(result).bodyJson().extractingPath("$.sessions").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.volumeKg").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.averageDurationSeconds").isNull();
	}

	@Test
	void padraoSaoOsUltimos90Dias() {
		LocalDate today = LocalDate.now(TrainingData.SP);
		data.session(today.minusDays(10).atTime(12, 0), "FINISHED", List.of(new E(supino, List.of(S.of("70", 5)))));
		data.session(today.minusDays(100).atTime(12, 0), "FINISHED", List.of(new E(supino, List.of(S.of("70", 5)))));

		var result = get(BASE + "/summary").exchange();
		assertThat(result).bodyJson().extractingPath("$.to").isEqualTo(today.toString());
		assertThat(result).bodyJson().extractingPath("$.from").isEqualTo(today.minusDays(89).toString());
		assertThat(result).bodyJson().extractingPath("$.sessions").isEqualTo(1);
	}

	// ---------- F5.2 / F5.3 ----------

	@Test
	void treinosEVolumePorSemanaIsoComSemanasVazias() {
		var result = get(BASE + "/frequency?granularity=week&from=2026-06-01&to=2026-06-30").exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.granularity").isEqualTo("WEEK");
		assertThat(result).bodyJson().extractingPath("$.points[*].periodStart")
			.isEqualTo(List.of("2026-06-01", "2026-06-08", "2026-06-15", "2026-06-22", "2026-06-29"));
		// Domingo 22:30 conta na semana de 01/06 (dia local), não na de 08/06 (UTC)
		assertThat(result).bodyJson().extractingPath("$.points[*].sessions").isEqualTo(List.of(3, 0, 1, 0, 0));
		assertThat(result).bodyJson().extractingPath("$.points[*].sets").isEqualTo(List.of(8, 0, 3, 0, 0));

		var volume = get(BASE + "/volume?granularity=WEEK&from=2026-06-01&to=2026-06-30").exchange();
		assertThat(volume).bodyJson().extractingPath("$.points[*].volumeKg")
			.isEqualTo(List.of(3420.0, 0, 1560.0, 0, 0));
	}

	@Test
	void porMes() {
		var result = get(BASE + "/volume?granularity=MONTH&from=2026-05-15&to=2026-07-31").exchange();
		assertThat(result).bodyJson().extractingPath("$.points[*].periodStart")
			.isEqualTo(List.of("2026-05-01", "2026-06-01", "2026-07-01"));
		assertThat(result).bodyJson().extractingPath("$.points[*].sessions").isEqualTo(List.of(0, 4, 1));
		assertThat(result).bodyJson().extractingPath("$.points[*].volumeKg").isEqualTo(List.of(0, 4980.0, 1050.0));
	}

	// ---------- F5.5 ----------

	@Test
	void distribuicaoPorGrupoMuscular() {
		var result = get(BASE + "/muscle-groups?from=2026-06-01&to=2026-06-30").exchange();
		assertThat(result).hasStatusOk();
		// Tríceps e costas empatam em séries: desempata o volume
		assertThat(result).bodyJson().extractingPath("$[*].muscleGroup").isEqualTo(List.of("PEITO", "COSTAS", "TRICEPS"));
		assertThat(result).bodyJson().extractingPath("$[*].sets").isEqualTo(List.of(7, 2, 2));
		assertThat(result).bodyJson().extractingPath("$[0].volumeKg").isEqualTo(3500.0);
		assertThat(result).bodyJson().extractingPath("$[2].label").isEqualTo("Tríceps");
	}

	// ---------- F5.4 ----------

	@Test
	void evolucaoDosExerciciosMaisFeitos() {
		var result = get(BASE + "/progression?from=2026-06-01&to=2026-07-31").exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$[*].exercise.id").isEqualTo(List.of(supino, remada, triceps));
		assertThat(result).bodyJson().extractingPath("$[0].sessions").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$[0].points[*].date")
			.isEqualTo(List.of("2026-06-01", "2026-06-07", "2026-06-15"));
		assertThat(result).bodyJson().extractingPath("$[0].points[*].maxWeightKg").isEqualTo(List.of(60.0, 62.5, 65.0));
		assertThat(result).bodyJson().extractingPath("$[0].points[*].bestEstimated1rmKg")
			.isEqualTo(List.of(76.0, 79.17, 82.33));

		assertThat(get(BASE + "/progression?limit=1&from=2026-06-01&to=2026-07-31").exchange())
			.bodyJson().extractingPath("$[*].exercise.id").isEqualTo(List.of(supino));
	}

	@Test
	void evolucaoDeExerciciosEscolhidos() {
		var result = get(BASE + "/progression?exerciseIds={a},{b}&from=2026-07-01&to=2026-07-31", triceps, remada).exchange();
		assertThat(result).bodyJson().extractingPath("$[*].exercise.id").isEqualTo(List.of(triceps, remada));
		assertThat(result).bodyJson().extractingPath("$[0].points").isEqualTo(List.of()); // sem tríceps em julho
		assertThat(result).bodyJson().extractingPath("$[1].points[0].maxWeightKg").isEqualTo(52.5);
	}

	// ---------- validação ----------

	@Test
	void parametrosInvalidos() {
		assertThat(get(BASE + "/frequency?granularity=DAY")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(BASE + "/summary?from=2026-07-01&to=2026-06-01")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(BASE + "/summary?from=2010-01-01&to=2026-06-01")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(BASE + "/progression?limit=0")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(BASE + "/progression?exerciseIds=00000000-0000-0000-0000-00000000dead"))
			.hasStatus(HttpStatus.NOT_FOUND);
		String six = String.join(",", List.of(supino, triceps, remada, exercise("x1", "PEITO"), exercise("x2", "PEITO"),
				exercise("x3", "PEITO")));
		assertThat(get(BASE + "/progression?exerciseIds=" + six)).hasStatus(HttpStatus.BAD_REQUEST);
	}

}
