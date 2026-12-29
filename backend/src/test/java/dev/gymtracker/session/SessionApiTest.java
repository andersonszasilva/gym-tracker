package dev.gymtracker.session;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class SessionApiTest extends IntegrationTest {

	private static final String BASE = "/api/v1/sessions";

	@Autowired
	private EntityManager em;

	@Autowired
	private JdbcTemplate jdbc;

	private String supino;

	private String remada;

	@BeforeEach
	void exercises() {
		supino = exercise("Supino sessão");
		remada = exercise("Remada sessão");
	}

	// ---------- helpers ----------

	private String exercise(String name) {
		var result = post("/api/v1/exercises", """
				{"name": "%s", "muscleGroup": "PEITO", "equipment": "BARRA"}
				""".formatted(name)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	/** Ficha com os exercícios dados, cada um 3 × 8–12 e 120 s de descanso. */
	private String plan(String name, String... exerciseIds) {
		String id = read(post("/api/v1/plans", """
				{"name": "%s"}
				""".formatted(name)).exchange(), "$.id");
		for (String ex : exerciseIds) {
			assertThat(post("/api/v1/plans/{id}/exercises", """
					{"exerciseId": "%s", "sets": 3, "repsMin": 8, "repsMax": 12, "restSeconds": 120, "notes": "cadência lenta"}
					""".formatted(ex), id)).hasStatus(HttpStatus.CREATED);
		}
		return id;
	}

	private MvcTestResult start(String planId) {
		return post(BASE, planId == null ? "{}" : """
				{"planId": "%s"}
				""".formatted(planId)).exchange();
	}

	private String startFree() {
		var result = start(null);
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	private String addExercise(String sessionId, String exerciseId) {
		var result = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s"}
				""".formatted(exerciseId), sessionId).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		List<String> ids = read(result, "$.exercises[*].id");
		return ids.getLast();
	}

	private MvcTestResult addSet(String sessionId, String entryId, String weight, int reps, boolean warmup) {
		return post(BASE + "/{id}/exercises/{entryId}/sets", """
				{"weightKg": %s, "reps": %d, "warmup": %s}
				""".formatted(weight, reps, warmup), sessionId, entryId).exchange();
	}

	private List<String> records(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.newRecords");
	}

	/** Finaliza e "envelhece" a sessão em {@code daysAgo} dias, para ordenar o histórico de forma determinística. */
	private void finishDaysAgo(String sessionId, int daysAgo) {
		assertThat(post(BASE + "/{id}/finish", "", sessionId)).hasStatusOk();
		em.flush();
		jdbc.update("""
				update workout_session
				set started_at = now() - make_interval(days => ?) - interval '1 hour',
				    finished_at = now() - make_interval(days => ?)
				where id = ?::uuid
				""", daysAgo, daysAgo, sessionId);
		em.clear();
	}

	/** Uma sessão finalizada com as séries dadas (carga, reps) para o exercício. */
	private void pastSession(String exerciseId, int daysAgo, Object... weightReps) {
		String id = startFree();
		String entry = addExercise(id, exerciseId);
		for (int i = 0; i < weightReps.length; i += 2) {
			assertThat(addSet(id, entry, weightReps[i].toString(), (Integer) weightReps[i + 1], false))
				.hasStatus(HttpStatus.CREATED);
		}
		finishDaysAgo(id, daysAgo);
	}

	private void checkDeferredConstraints() {
		em.flush();
		jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE");
	}

	// ---------- F3.1 / F3.2: iniciar ----------

	@Test
	void iniciaAPartirDaFichaCopiandoOsItens() {
		String planId = plan("A", supino, remada);

		var result = start(planId);

		assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", BASE + "/" + read(result, "$.id"));
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("A");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("IN_PROGRESS");
		assertThat(result).bodyJson().extractingPath("$.planId").isEqualTo(planId);
		assertThat(result).bodyJson().extractingPath("$.exercises[*].exercise.id").isEqualTo(List.of(supino, remada));
		assertThat(result).bodyJson().extractingPath("$.exercises[0].targetSets").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.exercises[0].targetRepsMax").isEqualTo(12);
		assertThat(result).bodyJson().extractingPath("$.exercises[0].restSeconds").isEqualTo(120);
		assertThat(result).bodyJson().extractingPath("$.exercises[0].planNotes").isEqualTo("cadência lenta");
		assertThat(result).bodyJson().extractingPath("$.exercises[0].planItemId").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.exercises[0].previous").isNull();
		assertThat(result).bodyJson().extractingPath("$.volumeKg").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.stale").isEqualTo(false);
	}

	@Test
	void soUmTreinoEmAndamentoPorVez() {
		assertThat(get(BASE + "/current")).hasStatus(HttpStatus.NO_CONTENT);
		String id = startFree();

		var second = start(null);
		assertThat(second).hasStatus(HttpStatus.CONFLICT);
		assertThat(second).bodyJson().extractingPath("$.code").isEqualTo("session-in-progress");

		assertThat(get(BASE + "/current")).bodyJson().extractingPath("$.id").isEqualTo(id);
		assertThat(post(BASE + "/{id}/cancel", "", id)).hasStatusOk();
		assertThat(get(BASE + "/current")).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(start(null)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void treinoLivreEFichaArquivada() {
		var free = start(null);
		assertThat(free).bodyJson().extractingPath("$.title").isEqualTo("Treino livre");
		assertThat(free).bodyJson().extractingPath("$.exercises").asArray().isEmpty();
		String freeId = read(free, "$.id");
		assertThat(post(BASE + "/{id}/cancel", "", freeId)).hasStatusOk();

		String planId = plan("Velha", supino);
		assertThat(delete("/api/v1/plans/{id}", planId)).hasStatus(HttpStatus.NO_CONTENT);
		var archived = start(planId);
		assertThat(archived).hasStatus(HttpStatus.CONFLICT);
		assertThat(archived).bodyJson().extractingPath("$.code").isEqualTo("plan-archived");
	}

	@Test
	void alterarAFichaNaoAlteraOTreinoJaIniciado() {
		String planId = plan("A", supino);
		String sessionId = read(start(planId), "$.id");
		String itemId = read(get("/api/v1/plans/{id}", planId).exchange(), "$.items[0].id");

		assertThat(put("/api/v1/plans/{id}/exercises/{item}", """
				{"sets": 5, "repsMin": 3, "repsMax": 5, "restSeconds": 300}
				""", planId, itemId)).hasStatusOk();
		assertThat(delete("/api/v1/plans/{id}/exercises/{item}", planId, itemId)).hasStatusOk();
		em.flush();
		em.clear();

		var session = get(BASE + "/{id}", sessionId).exchange();
		assertThat(session).bodyJson().extractingPath("$.exercises[0].targetSets").isEqualTo(3);
		assertThat(session).bodyJson().extractingPath("$.exercises[0].restSeconds").isEqualTo(120);
		assertThat(session).bodyJson().extractingPath("$.exercises[0].planItemId").isNull(); // SET NULL
	}

	// ---------- F3.3: séries ----------

	@Test
	void registraSeriesComDescansoEVolumeSemAquecimento() {
		String id = startFree();
		String entry = addExercise(id, supino);

		var warm = addSet(id, entry, "40", 10, true);
		assertThat(warm).hasStatus(HttpStatus.CREATED);
		assertThat(warm).bodyJson().extractingPath("$.setNumber").isEqualTo(1);
		assertThat(warm).bodyJson().extractingPath("$.restSeconds").isEqualTo(90); // padrão do treino livre
		var work = addSet(id, entry, "82.5", 8, false);
		assertThat(work).bodyJson().extractingPath("$.setNumber").isEqualTo(2);
		assertThat(work).bodyJson().extractingPath("$.weightKg").isEqualTo(82.5);
		assertThat(work).bodyJson().extractingPath("$.completedAt").isNotNull();

		var detail = get(BASE + "/{id}", id).exchange();
		assertThat(detail).bodyJson().extractingPath("$.exercises[0].sets[*].setNumber").isEqualTo(List.of(1, 2));
		assertThat(detail).bodyJson().extractingPath("$.volumeKg").isEqualTo(660.0); // 82,5 × 8
	}

	@Test
	void validaSerie() {
		String id = startFree();
		String entry = addExercise(id, supino);

		var invalid = addSet(id, entry, "-1", 101, false);
		assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(invalid).bodyJson().extractingPath("$.errors.weightKg").isNotNull();
		assertThat(invalid).bodyJson().extractingPath("$.errors.reps").isNotNull();
		assertThat(addSet(id, entry, "80.125", 8, false)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(addSet(id, entry, "0", 12, false)).hasStatus(HttpStatus.CREATED); // peso corporal
		var noWarmupField = post(BASE + "/{id}/exercises/{entryId}/sets", """
				{"weightKg": 50, "reps": 10}
				""", id, entry).exchange();
		assertThat(noWarmupField).hasStatus(HttpStatus.CREATED);
		assertThat(noWarmupField).bodyJson().extractingPath("$.warmup").isEqualTo(false);
	}

	@Test
	void corrigeEExcluiSerieRenumerando() {
		String id = startFree();
		String entry = addExercise(id, supino);
		String first = read(addSet(id, entry, "60", 10, false), "$.id");
		addSet(id, entry, "70", 8, false);
		addSet(id, entry, "80", 6, false);

		var updated = put(BASE + "/{id}/exercises/{entry}/sets/{set}", """
				{"weightKg": 65, "reps": 10, "warmup": true}
				""", id, entry, first).exchange();
		assertThat(updated).hasStatusOk();
		assertThat(updated).bodyJson().extractingPath("$.exercises[0].sets[0].warmup").isEqualTo(true);

		var removed = delete(BASE + "/{id}/exercises/{entry}/sets/{set}", id, entry, first).exchange();
		assertThat(removed).hasStatusOk();
		assertThat(removed).bodyJson().extractingPath("$.exercises[0].sets[*].setNumber").isEqualTo(List.of(1, 2));
		assertThat(removed).bodyJson().extractingPath("$.exercises[0].sets[*].reps").isEqualTo(List.of(8, 6));
		checkDeferredConstraints();
	}

	// ---------- F3.4 / F3.7: exercícios e observações ----------

	@Test
	void trocaExercicioSoAntesDeRegistrarSeries() {
		String planId = plan("A", supino);
		String id = read(start(planId), "$.id");
		String entry = read(get(BASE + "/{id}", id).exchange(), "$.exercises[0].id");

		var swapped = patch(BASE + "/{id}/exercises/{entry}", id, entry).content("""
					{"exerciseId": "%s", "restSeconds": 60, "notes": " máquina ocupada "}
					""".formatted(remada))
			.exchange();
		assertThat(swapped).hasStatusOk();
		assertThat(swapped).bodyJson().extractingPath("$.exercises[0].exercise.id").isEqualTo(remada);
		assertThat(swapped).bodyJson().extractingPath("$.exercises[0].restSeconds").isEqualTo(60);
		assertThat(swapped).bodyJson().extractingPath("$.exercises[0].notes").isEqualTo("máquina ocupada");
		assertThat(swapped).bodyJson().extractingPath("$.exercises[0].planItemId").isNull();

		addSet(id, entry, "50", 10, false);
		var blocked = patch(BASE + "/{id}/exercises/{entry}", id, entry).content("""
					{"exerciseId": "%s"}
					""".formatted(supino))
			.exchange();
		assertThat(blocked).hasStatus(HttpStatus.CONFLICT);
		assertThat(blocked).bodyJson().extractingPath("$.code").isEqualTo("exercise-has-sets");
	}

	@Test
	void adicionaERemoveExercicios() {
		String id = startFree();
		String first = addExercise(id, supino);
		addExercise(id, remada);

		var removed = delete(BASE + "/{id}/exercises/{entry}", id, first).exchange();
		assertThat(removed).hasStatusOk();
		assertThat(removed).bodyJson().extractingPath("$.exercises[*].exercise.id").isEqualTo(List.of(remada));
		assertThat(removed).bodyJson().extractingPath("$.exercises[0].position").isEqualTo(1);
		checkDeferredConstraints();

		assertThat(delete("/api/v1/exercises/{id}", supino)).hasStatus(HttpStatus.NO_CONTENT);
		var archived = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s"}
				""".formatted(supino), id).exchange();
		assertThat(archived).hasStatus(HttpStatus.CONFLICT);
		assertThat(archived).bodyJson().extractingPath("$.code").isEqualTo("exercise-archived");
	}

	@Test
	void observacoesDoTreino() {
		String id = startFree();

		var result = patch(BASE + "/{id}", id).content("""
					{"notes": "Dormi mal"}
					""").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("Dormi mal");
	}

	// ---------- F3.8 / F3.9: finalizar, cancelar e corrigir ----------

	@Test
	void finalizaComDuracaoEPermiteCorrigirSeries() {
		String id = startFree();
		String entry = addExercise(id, supino);

		var empty = post(BASE + "/{id}/finish", "", id).exchange();
		assertThat(empty).hasStatus(HttpStatus.CONFLICT);
		assertThat(empty).bodyJson().extractingPath("$.code").isEqualTo("session-empty");

		String set = read(addSet(id, entry, "80", 8, false), "$.id");
		var finished = post(BASE + "/{id}/finish", "", id).exchange();
		assertThat(finished).hasStatusOk();
		assertThat(finished).bodyJson().extractingPath("$.status").isEqualTo("FINISHED");
		assertThat(finished).bodyJson().extractingPath("$.finishedAt").isNotNull();
		assertThat(finished).bodyJson().extractingPath("$.durationSeconds").isNotNull();

		// F3.9: corrige séries, mas não reabre nem remonta o treino
		assertThat(put(BASE + "/{id}/exercises/{entry}/sets/{set}", """
				{"weightKg": 85, "reps": 8, "warmup": false}
				""", id, entry, set)).hasStatusOk();
		assertThat(post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s"}
				""".formatted(remada), id)).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(BASE + "/{id}/finish", "", id)).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(BASE + "/{id}/cancel", "", id)).hasStatus(HttpStatus.CONFLICT);
		assertThat(get(BASE + "/current")).hasStatus(HttpStatus.NO_CONTENT);
	}

	@Test
	void treinoCanceladoNaoAceitaAlteracoes() {
		String id = startFree();
		String entry = addExercise(id, supino);
		assertThat(post(BASE + "/{id}/cancel", "", id)).hasStatusOk();

		var result = addSet(id, entry, "80", 8, false);
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("session-cancelled");
	}

	@Test
	void sinalizaTreinoEsquecido() {
		String id = startFree();
		em.flush();
		jdbc.update("update workout_session set started_at = now() - interval '13 hours' where id = ?::uuid", id);
		em.clear();

		assertThat(get(BASE + "/current")).bodyJson().extractingPath("$.stale").isEqualTo(true);
	}

	@Test
	void treinoInexistente404() {
		assertThat(get(BASE + "/00000000-0000-0000-0000-00000000dead")).hasStatus(HttpStatus.NOT_FOUND);
	}

	// ---------- F3.5: última execução ----------

	@Test
	void trazAUltimaExecucaoFinalizadaDoExercicio() {
		assertThat(get("/api/v1/exercises/{id}/last-performance", supino)).hasStatus(HttpStatus.NO_CONTENT);
		pastSession(supino, 10, 70, 10, 70, 10);
		pastSession(supino, 3, 80, 8, 80, 7);

		// Treino mais recente em que o supino entrou mas ficou sem séries não conta
		String skipped = startFree();
		addExercise(skipped, supino);
		addSet(skipped, addExercise(skipped, exercise("Crucifixo sessão")), "20", 12, false);
		finishDaysAgo(skipped, 1);

		// Treino cancelado não conta
		String cancelled = startFree();
		addSet(cancelled, addExercise(cancelled, supino), "200", 1, false);
		assertThat(post(BASE + "/{id}/cancel", "", cancelled)).hasStatusOk();

		var last = get("/api/v1/exercises/{id}/last-performance", supino).exchange();
		assertThat(last).hasStatusOk();
		assertThat(last).bodyJson().extractingPath("$.sets[*].weightKg").isEqualTo(List.of(80.0, 80.0));
		assertThat(last).bodyJson().extractingPath("$.sets[*].reps").isEqualTo(List.of(8, 7));

		String planId = plan("A", supino, remada);
		var session = start(planId).getResponse();
		assertThat(session.getStatus()).isEqualTo(201);
		var detail = get(BASE + "/current").exchange();
		assertThat(detail).bodyJson().extractingPath("$.exercises[0].previous.sets[0].reps").isEqualTo(8);
		assertThat(detail).bodyJson().extractingPath("$.exercises[1].previous").isNull();
	}

	// ---------- F4.6: recordes no registro ----------

	@Test
	void primeiraVezNaoGeraRecorde() {
		String id = startFree();
		String entry = addExercise(id, supino);

		assertThat(records(addSet(id, entry, "100", 5, false))).isEmpty();
	}

	@Test
	void detectaRecordesContraOHistoricoEAsSeriesAnteriores() {
		pastSession(supino, 7, 80, 8, 80, 8, 80, 6); // volume 1760; 1RM ≈ 101,3

		String id = startFree();
		String entry = addExercise(id, supino);

		assertThat(records(addSet(id, entry, "40", 15, true))).isEmpty(); // aquecimento
		assertThat(records(addSet(id, entry, "80", 9, false)))
			.containsExactlyInAnyOrder("MAX_REPS_AT_WEIGHT", "MAX_ESTIMATED_1RM");
		assertThat(records(addSet(id, entry, "80", 9, false))).isEmpty(); // igualar a série anterior não é recorde
		// 85 × 8: 1RM ≈ 107,7 (> 104 da série anterior) e volume 720 + 720 + 680 = 2120 > 1760
		assertThat(records(addSet(id, entry, "85", 8, false)))
			.containsExactlyInAnyOrder("MAX_WEIGHT", "MAX_ESTIMATED_1RM", "MAX_SESSION_VOLUME");
		assertThat(records(addSet(id, entry, "60", 10, false))).isEmpty(); // volume já tinha passado
	}

	@Test
	void pesoCorporalSoContaRepeticoes() {
		pastSession(remada, 5, 0, 10);

		String id = startFree();
		String entry = addExercise(id, remada);

		assertThat(records(addSet(id, entry, "0", 12, false))).containsExactly("MAX_REPS_AT_WEIGHT");
	}

	@Test
	void correcaoDepoisDeFinalizarNaoAvisaRecorde() {
		pastSession(supino, 7, 80, 8);
		String id = startFree();
		String entry = addExercise(id, supino);
		addSet(id, entry, "80", 8, false);
		assertThat(post(BASE + "/{id}/finish", "", id)).hasStatusOk();

		assertThat(records(addSet(id, entry, "120", 8, false))).isEmpty();
	}

}
