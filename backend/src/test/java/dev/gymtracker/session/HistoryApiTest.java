package dev.gymtracker.session;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import dev.gymtracker.shared.user.CurrentUser;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F4 sobre um dataset de 6 meses: ficha A (supino + tríceps) às segundas e B (remada) às quintas,
 * com progressão de carga, aquecimentos, uma semana sem A e um treino cancelado.
 */
class HistoryApiTest extends IntegrationTest {

	private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");

	/** Segunda-feira. */
	private static final LocalDate FIRST_MONDAY = LocalDate.of(2026, 6, 1);

	private static final int WEEKS = 26;

	/** Semana em que o treino A não aconteceu. */
	private static final int SKIPPED_WEEK = 10;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager em;

	private String supino;

	private String triceps;

	private String remada;

	private String planA;

	private String planB;

	/** Sessões finalizadas inseridas, na ordem cronológica. */
	private final List<Inserted> finished = new ArrayList<>();

	private record Inserted(String id, String planId, LocalDate day, BigDecimal volume) {
	}

	/** Uma série: carga, reps, aquecimento. */
	private record S(String weight, int reps, boolean warmup) {

		static S of(String weight, int reps) {
			return new S(weight, reps, false);
		}

		BigDecimal volume() {
			return warmup ? BigDecimal.ZERO : new BigDecimal(weight).multiply(BigDecimal.valueOf(reps));
		}

	}

	private record E(String exerciseId, List<S> sets) {
	}

	@BeforeEach
	void dataset() {
		supino = exercise("Supino histórico", "PEITO");
		triceps = exercise("Tríceps histórico", "TRICEPS");
		remada = exercise("Remada histórico", "COSTAS");
		planA = plan("A histórico");
		planB = plan("B histórico");
		em.flush(); // as inserções abaixo vão direto pelo JDBC

		for (int w = 0; w < WEEKS; w++) {
			LocalDate monday = FIRST_MONDAY.plusWeeks(w);
			if (w != SKIPPED_WEEK) {
				insert(planA, "A", monday, "FINISHED", List.of(
						new E(supino, List.of(new S("40", 12, true), S.of(benchWeight(w), 8), S.of(benchWeight(w), 8),
								S.of(benchWeight(w), 7))),
						new E(triceps, List.of(S.of("20", 12), S.of("20", 10)))));
			}
			insert(planB, "B", monday.plusDays(3), "FINISHED",
					List.of(new E(remada, List.of(S.of(rowWeight(w), 10), S.of(rowWeight(w), 10)))));
		}
		// Cancelado com carga absurda: não pode aparecer em histórico nem recordes.
		insert(planA, "A", FIRST_MONDAY.plusDays(1), "CANCELLED", List.of(new E(supino, List.of(S.of("300", 5)))));
	}

	/** Supino: 60 kg na 1ª quinzena, +2,5 kg a cada 2 semanas. */
	private static String benchWeight(int week) {
		return new BigDecimal("60").add(new BigDecimal("2.5").multiply(BigDecimal.valueOf(week / 2))).toPlainString();
	}

	private static String rowWeight(int week) {
		return String.valueOf(50 + week);
	}

	// ---------- helpers ----------

	private String exercise(String name, String group) {
		var result = post("/api/v1/exercises", """
				{"name": "%s", "muscleGroup": "%s", "equipment": "BARRA"}
				""".formatted(name, group)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	private String plan(String name) {
		return read(post("/api/v1/plans", """
				{"name": "%s"}
				""".formatted(name)).exchange(), "$.id");
	}

	/** Insere direto no banco (o dataset é grande demais para a API nos testes); treino das 18h às 19h. */
	private String insert(String planId, String title, LocalDate day, String status, List<E> entries) {
		var start = day.atTime(LocalTime.of(18, 0)).atZone(SP).toInstant();
		var end = start.plusSeconds(3600);
		String id = UUID.randomUUID().toString();
		jdbc.update("""
				insert into workout_session (id, user_id, plan_id, title, status, started_at, finished_at)
				values (?::uuid, ?, ?::uuid, ?, ?, ?, ?)
				""", id, CurrentUser.OWNER_ID, planId, title, status, Timestamp.from(start),
				"FINISHED".equals(status) ? Timestamp.from(end) : null);
		var volume = BigDecimal.ZERO;
		int position = 1;
		for (var entry : entries) {
			String entryId = UUID.randomUUID().toString();
			jdbc.update("""
					insert into session_exercise (id, session_id, exercise_id, position, rest_seconds)
					values (?::uuid, ?::uuid, ?::uuid, ?, 90)
					""", entryId, id, entry.exerciseId(), position++);
			int number = 1;
			for (var set : entry.sets()) {
				jdbc.update("""
						insert into set_log (session_exercise_id, set_number, weight_kg, reps, warmup, completed_at)
						values (?::uuid, ?, ?, ?, ?, ?)
						""", entryId, number, new BigDecimal(set.weight()), set.reps(), set.warmup(),
						Timestamp.from(start.plusSeconds(120L * number)));
				number++;
				volume = volume.add(set.volume());
			}
		}
		if ("FINISHED".equals(status)) {
			finished.add(new Inserted(id, planId, day, volume));
		}
		return id;
	}

	private List<Inserted> finishedOf(String planId) {
		return finished.stream().filter(s -> planId.equals(s.planId())).toList();
	}

	// ---------- F4.1: histórico de treinos ----------

	@Test
	void listaTreinosFinalizadosDoMaisRecenteParaOMaisAntigo() {
		var result = get("/api/v1/sessions?size=20").exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(finished.size()); // 51
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(3);

		var latest = finished.getLast(); // B da última semana
		assertThat(result).bodyJson().extractingPath("$.content[0].id").isEqualTo(latest.id());
		assertThat(result).bodyJson().extractingPath("$.content[0].title").isEqualTo("B");
		assertThat(result).bodyJson().extractingPath("$.content[0].durationSeconds").isEqualTo(3600);
		assertThat(result).bodyJson().extractingPath("$.content[0].setCount").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.content[0].volumeKg").isEqualTo(latest.volume().doubleValue());
		assertThat(result).bodyJson().extractingPath("$.content[0].muscleGroups").isEqualTo(List.of("COSTAS"));

		// A: aquecimento fora da contagem de séries e do volume
		var lastA = finishedOf(planA).getLast();
		var a = get("/api/v1/sessions?planId={plan}&size=1", planA).exchange();
		assertThat(a).bodyJson().extractingPath("$.totalElements").isEqualTo(WEEKS - 1);
		assertThat(a).bodyJson().extractingPath("$.content[0].id").isEqualTo(lastA.id());
		assertThat(a).bodyJson().extractingPath("$.content[0].exerciseCount").isEqualTo(2);
		assertThat(a).bodyJson().extractingPath("$.content[0].setCount").isEqualTo(5);
		assertThat(a).bodyJson().extractingPath("$.content[0].volumeKg").isEqualTo(lastA.volume().doubleValue());
		assertThat(a).bodyJson().extractingPath("$.content[0].muscleGroups").isEqualTo(List.of("PEITO", "TRICEPS"));
	}

	@Test
	void filtraPorPeriodoNoFusoDeSaoPaulo() {
		long july = finished.stream().filter(s -> s.day().getMonthValue() == 7).count();
		var result = get("/api/v1/sessions?from=2026-07-01&to=2026-07-31").exchange();
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo((int) july);

		// Treino às 18h de 01/06 em São Paulo é 21h UTC: entra em "01/06", não em "02/06"
		assertThat(get("/api/v1/sessions?from=2026-06-01&to=2026-06-01").exchange())
			.bodyJson().extractingPath("$.totalElements").isEqualTo(1);
		assertThat(get("/api/v1/sessions?from=2026-06-02&to=2026-06-02").exchange())
			.bodyJson().extractingPath("$.totalElements").isEqualTo(0);
	}

	@Test
	void cancelados_soQuandoPedidos() {
		var result = get("/api/v1/sessions?status=cancelled").exchange();
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.content[0].durationSeconds").isNull();
	}

	@Test
	void parametrosInvalidos400() {
		assertThat(get("/api/v1/sessions?status=DONE")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get("/api/v1/sessions?from=2026-08-01&to=2026-07-01")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get("/api/v1/sessions?from=ontem")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// ---------- F1.5 / F4.3: histórico do exercício ----------

	@Test
	void historicoDoExercicioEmOrdemCronologica() {
		var result = get("/api/v1/exercises/{id}/history", supino).exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(WEEKS - 1);

		var first = finishedOf(planA).getFirst();
		assertThat(result).bodyJson().extractingPath("$[0].sessionId").isEqualTo(first.id());
		assertThat(result).bodyJson().extractingPath("$[0].maxWeightKg").isEqualTo(60.0);
		assertThat(result).bodyJson().extractingPath("$[0].bestEstimated1rmKg").isEqualTo(76.0); // 60 × (1 + 8/30)
		assertThat(result).bodyJson().extractingPath("$[0].volumeKg").isEqualTo(1380.0); // 60 × 23, sem aquecimento
		assertThat(result).bodyJson().extractingPath("$[0].totalReps").isEqualTo(23);
		assertThat(result).bodyJson().extractingPath("$[0].sets[0].warmup").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$[0].sets.length()").isEqualTo(4);

		assertThat(result).bodyJson().extractingPath("$[24].maxWeightKg").isEqualTo(90.0); // semana 25: 60 + 2,5 × 12
	}

	@Test
	void historicoDoExercicioPorPeriodo() {
		var result = get("/api/v1/exercises/{id}/history?from=2026-09-01&to=2026-09-30", supino).exchange();
		long september = finishedOf(planA).stream().filter(s -> s.day().getMonthValue() == 9).count();
		assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo((int) september);
	}

	@Test
	void exercicioInexistente404() {
		String missing = "00000000-0000-0000-0000-00000000dead";
		assertThat(get("/api/v1/exercises/{id}/history", missing)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get("/api/v1/exercises/{id}/records", missing)).hasStatus(HttpStatus.NOT_FOUND);
	}

	// ---------- F4.6: recordes ----------

	@Test
	void recordesComAPrimeiraVezQueForamAtingidos() {
		// Série falhada (0 reps) com carga maior não conta como recorde de carga.
		insert(null, "Treino livre", FIRST_MONDAY.plusWeeks(WEEKS).plusDays(1), "FINISHED",
				List.of(new E(supino, List.of(S.of("120", 0)))));

		var result = get("/api/v1/exercises/{id}/records", supino).exchange();
		assertThat(result).hasStatusOk();
		// 90 kg nas semanas 24 e 25: vale a semana 24
		String week24 = finishedOf(planA).get(23).id();
		assertThat(result).bodyJson().extractingPath("$.maxWeight.value").isEqualTo(90.0);
		assertThat(result).bodyJson().extractingPath("$.maxWeight.reps").isEqualTo(8);
		assertThat(result).bodyJson().extractingPath("$.maxWeight.sessionId").isEqualTo(week24);
		assertThat(result).bodyJson().extractingPath("$.maxEstimated1rm.value").isEqualTo(114.0); // 90 × (1 + 8/30)
		assertThat(result).bodyJson().extractingPath("$.maxSessionVolume.value").isEqualTo(2070.0); // 90 × 23
		assertThat(result).bodyJson().extractingPath("$.maxSessionVolume.sessionId").isEqualTo(week24);
		assertThat(result).bodyJson().extractingPath("$.maxSessionVolume.reps").isNull();

		// Uma marca por carga (60 a 90, de 2,5 em 2,5), da maior para a menor; aquecimento de 40 kg fora
		assertThat(result).bodyJson().extractingPath("$.repsAtWeight.length()").isEqualTo(13);
		assertThat(result).bodyJson().extractingPath("$.repsAtWeight[0].weightKg").isEqualTo(90.0);
		assertThat(result).bodyJson().extractingPath("$.repsAtWeight[0].value").isEqualTo(8);
		assertThat(result).bodyJson().extractingPath("$.repsAtWeight[12].weightKg").isEqualTo(60.0);
	}

	@Test
	void exercicioNuncaFeitoNaoTemRecordes() {
		String novo = exercise("Nunca feito", "PEITO");
		var result = get("/api/v1/exercises/{id}/records", novo).exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.maxWeight").isNull();
		assertThat(result).bodyJson().extractingPath("$.repsAtWeight").isEqualTo(List.of());
		assertThat(get("/api/v1/exercises/{id}/history", novo).exchange()).bodyJson().extractingPath("$").isEqualTo(List.of());
	}

	// ---------- F4.4: comparação ----------

	@Test
	void comparaComOTreinoAnteriorDaMesmaFicha() {
		var as = finishedOf(planA);
		// Semanas 24 → 25: mesma carga (90), mesmo volume
		var last = as.getLast();
		var result = get("/api/v1/sessions/{id}/comparison", last.id()).exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.previousSessionId").isEqualTo(as.get(as.size() - 2).id());
		assertThat(result).bodyJson().extractingPath("$.volumeDeltaKg").isEqualTo(0.0);
		assertThat(result).bodyJson().extractingPath("$.durationSeconds").isEqualTo(3600);

		// Semanas 23 → 24: supino 87,5 → 90
		var week24 = as.get(23);
		var progress = get("/api/v1/sessions/{id}/comparison", week24.id()).exchange();
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].exercise.id").isEqualTo(supino);
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].current.maxWeightKg").isEqualTo(90.0);
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].previous.maxWeightKg").isEqualTo(87.5);
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].maxWeightDeltaKg").isEqualTo(2.5);
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].volumeDeltaKg").isEqualTo(57.5); // 2,5 × 23
		assertThat(progress).bodyJson().extractingPath("$.exercises[0].current.setCount").isEqualTo(3);
		assertThat(progress).bodyJson().extractingPath("$.missing").isEqualTo(List.of());
	}

	@Test
	void comparacaoPulaTreinosCanceladosEDeOutraFicha() {
		// A da semana 11 (após a semana sem A) compara com a semana 9
		var as = finishedOf(planA);
		var afterGap = as.get(SKIPPED_WEEK);
		assertThat(afterGap.day()).isEqualTo(FIRST_MONDAY.plusWeeks(SKIPPED_WEEK + 1));
		assertThat(get("/api/v1/sessions/{id}/comparison", afterGap.id()).exchange())
			.bodyJson().extractingPath("$.previousSessionId").isEqualTo(as.get(SKIPPED_WEEK - 1).id());

		// Primeiro A: o cancelado do dia seguinte não conta e não há anterior
		var firstA = get("/api/v1/sessions/{id}/comparison", as.getFirst().id()).exchange();
		assertThat(firstA).bodyJson().extractingPath("$.previousSessionId").isNull();
		assertThat(firstA).bodyJson().extractingPath("$.exercises[0].previous").isNull();
		assertThat(firstA).bodyJson().extractingPath("$.exercises[0].maxWeightDeltaKg").isNull();
	}

	@Test
	void exercicioQueSaiuDaFichaApareceEmMissing() {
		String id = insert(planA, "A", FIRST_MONDAY.plusWeeks(WEEKS), "FINISHED",
				List.of(new E(supino, List.of(S.of("92.5", 6)))));
		var result = get("/api/v1/sessions/{id}/comparison", id).exchange();
		assertThat(result).bodyJson().extractingPath("$.missing[0].id").isEqualTo(triceps);
		assertThat(result).bodyJson().extractingPath("$.exercises.length()").isEqualTo(1);
	}

	@Test
	void treinoLivreNaoTemComparacao() {
		String id = insert(null, "Treino livre", FIRST_MONDAY.plusWeeks(WEEKS), "FINISHED",
				List.of(new E(supino, List.of(S.of("80", 8)))));
		var result = get("/api/v1/sessions/{id}/comparison", id).exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.previousSessionId").isNull();
		assertThat(result).bodyJson().extractingPath("$.volumeKg").isEqualTo(640.0);
		assertThat(result).bodyJson().extractingPath("$.previousVolumeKg").isNull();
	}

	// ---------- F4.2: detalhe de treino antigo ----------

	@Test
	void detalheDeTreinoAntigoMostraOAnteriorAEle() {
		var as = finishedOf(planA);
		var result = get("/api/v1/sessions/{id}", as.get(5).id()).exchange();
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.exercises[0].previous.sessionId").isEqualTo(as.get(4).id());
		assertThat(result).bodyJson().extractingPath("$.durationSeconds").isEqualTo(3600);
	}

}
