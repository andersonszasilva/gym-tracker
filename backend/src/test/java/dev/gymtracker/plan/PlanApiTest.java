package dev.gymtracker.plan;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class PlanApiTest extends IntegrationTest {

	private static final String BASE = "/api/v1/plans";

	@Autowired
	private EntityManager em;

	@Autowired
	private JdbcTemplate jdbc;

	private String supino;

	private String triceps;

	private String crucifixo;

	@BeforeEach
	void exercises() {
		supino = exercise("Supino teste", "PEITO");
		triceps = exercise("Tríceps teste", "TRICEPS");
		crucifixo = exercise("Crucifixo teste", "PEITO");
	}

	private String exercise(String name, String group) {
		var result = post("/api/v1/exercises", """
				{"name": "%s", "muscleGroup": "%s", "equipment": "HALTER"}
				""".formatted(name, group)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	private String plan(String name) {
		var result = post(BASE, """
				{"name": "%s"}
				""".formatted(name)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	private String addItem(String planId, String exerciseId) {
		var result = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s", "sets": 3, "repsMin": 8, "repsMax": 12, "restSeconds": 90}
				""".formatted(exerciseId), planId).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		List<String> ids = read(result, "$.items[*].id");
		return ids.getLast();
	}

	/** Força a checagem das constraints adiadas (o teste nunca chega ao commit). */
	private void checkDeferredConstraints() {
		em.flush();
		jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE");
	}

	// ---------- F2.1: fichas ----------

	@Test
	void criaFichaComNomeNormalizadoEOrdemAutomatica() {
		var first = post(BASE, """
				{"name": "  Treino   A ", "description": "Peito e Tríceps"}
				""").exchange();
		assertThat(first).hasStatus(HttpStatus.CREATED).hasHeader("Location", BASE + "/" + read(first, "$.id"));
		assertThat(first).bodyJson().extractingPath("$.name").isEqualTo("Treino A");
		assertThat(first).bodyJson().extractingPath("$.items").asArray().isEmpty();
		int firstOrder = read(first, "$.displayOrder");

		var second = post(BASE, """
				{"name": "Treino B"}
				""").exchange();
		assertThat(second).bodyJson().extractingPath("$.displayOrder").isEqualTo(firstOrder + 1);
	}

	@Test
	void validaCamposDaFicha() {
		var result = post(BASE, """
				{"name": " ", "displayOrder": -1}
				""").exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors.name").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.errors.displayOrder").isNotNull();
	}

	@Test
	void atualizaFichaMantendoOrdemQuandoNaoInformada() {
		String id = plan("A");
		int order = read(get(BASE + "/{id}", id).exchange(), "$.displayOrder");

		var result = put(BASE + "/{id}", """
				{"name": "A", "description": "Peito"}
				""", id).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.description").isEqualTo("Peito");
		assertThat(result).bodyJson().extractingPath("$.displayOrder").isEqualTo(order);
	}

	@Test
	void listaPorOrdemDeExibicaoComResumoDosItens() {
		String b = plan("B");
		String a = post(BASE, """
				{"name": "A", "displayOrder": 0}
				""").exchange().getResponse().getHeader("Location").replace(BASE + "/", "");
		addItem(b, supino);
		addItem(b, triceps);
		addItem(b, crucifixo);

		var result = get(BASE).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.content[0].id").isEqualTo(a);
		assertThat(result).bodyJson().extractingPath("$.content[1].id").isEqualTo(b);
		assertThat(result).bodyJson().extractingPath("$.content[1].itemCount").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.content[1].muscleGroups").isEqualTo(List.of("PEITO", "TRICEPS"));
	}

	@Test
	void nomeUnicoSoEntreFichasAtivas() {
		String antiga = plan("A");

		var conflict = post(BASE, """
				{"name": "a"}
				""").exchange();
		assertThat(conflict).hasStatus(HttpStatus.CONFLICT);
		assertThat(conflict).bodyJson().extractingPath("$.code").isEqualTo("plan-name-taken");

		assertThat(delete(BASE + "/{id}", antiga)).hasStatus(HttpStatus.NO_CONTENT);
		plan("A"); // nome liberado

		var restore = post(BASE + "/{id}/restore", "", antiga).exchange();
		assertThat(restore).hasStatus(HttpStatus.CONFLICT);
		assertThat(restore).bodyJson().extractingPath("$.code").isEqualTo("plan-name-taken");
	}

	@Test
	void arquivaERestauraFicha() {
		String id = plan("C");

		assertThat(delete(BASE + "/{id}", id)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(delete(BASE + "/{id}", id)).hasStatus(HttpStatus.NO_CONTENT); // idempotente

		List<String> ativas = read(get(BASE).exchange(), "$.content[*].id");
		List<String> arquivadas = read(get(BASE + "?active=false").exchange(), "$.content[*].id");
		assertThat(ativas).doesNotContain(id);
		assertThat(arquivadas).containsExactly(id);
		assertThat(get(BASE + "/{id}", id)).bodyJson().extractingPath("$.active").isEqualTo(false);

		var restored = post(BASE + "/{id}/restore", "", id).exchange();
		assertThat(restored).hasStatusOk();
		assertThat(restored).bodyJson().extractingPath("$.active").isEqualTo(true);
	}

	@Test
	void fichaInexistente404() {
		assertThat(get(BASE + "/00000000-0000-0000-0000-00000000dead")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(get(BASE + "?active=talvez")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// ---------- F2.2 / F2.3: itens ----------

	@Test
	void adicionaItensAoFinalPermitindoRepetirExercicio() {
		String id = plan("A");
		addItem(id, supino);

		var result = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s", "sets": 4, "repsMin": 10, "repsMax": 10, "restSeconds": 0, "notes": " drop-set "}
				""".formatted(supino), id).exchange();

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.items[*].position").isEqualTo(List.of(1, 2));
		assertThat(result).bodyJson().extractingPath("$.items[1].exercise.id").isEqualTo(supino);
		assertThat(result).bodyJson().extractingPath("$.items[1].exercise.name").isEqualTo("Supino teste");
		assertThat(result).bodyJson().extractingPath("$.items[1].sets").isEqualTo(4);
		assertThat(result).bodyJson().extractingPath("$.items[1].repsMax").isEqualTo(10);
		assertThat(result).bodyJson().extractingPath("$.items[1].notes").isEqualTo("drop-set");
		assertThat(result).bodyJson().extractingPath("$.items[1].id").isNotNull();
	}

	@Test
	void validaParametrosDoItem() {
		String id = plan("A");

		var limits = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s", "sets": 0, "repsMin": 0, "repsMax": 101, "restSeconds": 601}
				""".formatted(supino), id).exchange();
		assertThat(limits).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(limits).bodyJson().extractingPath("$.errors.sets").isNotNull();
		assertThat(limits).bodyJson().extractingPath("$.errors.repsMin").isNotNull();
		assertThat(limits).bodyJson().extractingPath("$.errors.repsMax").isNotNull();
		assertThat(limits).bodyJson().extractingPath("$.errors.restSeconds").isNotNull();

		var range = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s", "sets": 3, "repsMin": 12, "repsMax": 8, "restSeconds": 60}
				""".formatted(supino), id).exchange();
		assertThat(range).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(range).bodyJson().extractingPath("$.errors.repsMax").isNotNull();

		var noExercise = post(BASE + "/{id}/exercises", """
				{"sets": 3, "repsMin": 8, "repsMax": 12, "restSeconds": 60}
				""", id).exchange();
		assertThat(noExercise).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(noExercise).bodyJson().extractingPath("$.errors.exerciseId").isNotNull();
	}

	@Test
	void naoAdicionaExercicioArquivadoMasMantemItemExistente() {
		String id = plan("A");
		addItem(id, supino);
		assertThat(delete("/api/v1/exercises/{id}", supino)).hasStatus(HttpStatus.NO_CONTENT);

		var result = post(BASE + "/{id}/exercises", """
				{"exerciseId": "%s", "sets": 3, "repsMin": 8, "repsMax": 12, "restSeconds": 90}
				""".formatted(supino), id).exchange();
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("exercise-archived");

		var detail = get(BASE + "/{id}", id).exchange();
		assertThat(detail).bodyJson().extractingPath("$.items[0].exercise.active").isEqualTo(false);
	}

	@Test
	void exercicioInexistente404() {
		String id = plan("A");

		assertThat(post(BASE + "/{id}/exercises", """
				{"exerciseId": "00000000-0000-0000-0000-00000000dead", "sets": 3, "repsMin": 8, "repsMax": 12, "restSeconds": 90}
				""", id)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void editaItemSemTrocarOExercicio() {
		String id = plan("A");
		String item = addItem(id, supino);

		var result = put(BASE + "/{id}/exercises/{itemId}", """
				{"exerciseId": "%s", "sets": 5, "repsMin": 5, "repsMax": 5, "restSeconds": 180, "notes": "pesado"}
				""".formatted(triceps), id, item).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[0].exercise.id").isEqualTo(supino);
		assertThat(result).bodyJson().extractingPath("$.items[0].sets").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.items[0].restSeconds").isEqualTo(180);
		assertThat(result).bodyJson().extractingPath("$.items[0].notes").isEqualTo("pesado");
	}

	@Test
	void itemDeOutraFicha404() {
		String a = plan("A");
		String b = plan("B");
		String itemDeB = addItem(b, supino);

		assertThat(delete(BASE + "/{id}/exercises/{itemId}", a, itemDeB)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void removeItemERenumeraOsDemais() {
		String id = plan("A");
		addItem(id, supino);
		String meio = addItem(id, triceps);
		addItem(id, crucifixo);

		var result = delete(BASE + "/{id}/exercises/{itemId}", id, meio).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[*].exercise.id").isEqualTo(List.of(supino, crucifixo));
		assertThat(result).bodyJson().extractingPath("$.items[*].position").isEqualTo(List.of(1, 2));
		checkDeferredConstraints();
	}

	// ---------- F2.4: reordenar ----------

	@Test
	void reordenaComAListaCompleta() {
		String id = plan("A");
		String i1 = addItem(id, supino);
		String i2 = addItem(id, triceps);
		String i3 = addItem(id, crucifixo);

		var result = put(BASE + "/{id}/exercises/order", """
				["%s", "%s", "%s"]
				""".formatted(i3, i1, i2), id).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[*].id").isEqualTo(List.of(i3, i1, i2));
		assertThat(result).bodyJson().extractingPath("$.items[*].position").isEqualTo(List.of(1, 2, 3));
		checkDeferredConstraints();
		em.clear();
		assertThat(get(BASE + "/{id}", id)).bodyJson().extractingPath("$.items[*].id").isEqualTo(List.of(i3, i1, i2));
	}

	@Test
	void rejeitaOrdemIncompletaOuRepetida() {
		String id = plan("A");
		String i1 = addItem(id, supino);
		String i2 = addItem(id, triceps);

		assertThat(put(BASE + "/{id}/exercises/order", """
				["%s"]
				""".formatted(i1), id)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(put(BASE + "/{id}/exercises/order", """
				["%s", "%s"]
				""".formatted(i1, i1), id)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(put(BASE + "/{id}/exercises/order", """
				["%s", "%s", "00000000-0000-0000-0000-00000000dead"]
				""".formatted(i1, i2), id)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// ---------- F2.5: duplicar ----------

	@Test
	void duplicaFichaComItensENomeDeCopia() {
		String id = plan("A");
		addItem(id, supino);
		addItem(id, triceps);

		var copy = post(BASE + "/{id}/duplicate", "", id).exchange();

		assertThat(copy).hasStatus(HttpStatus.CREATED);
		assertThat(copy).bodyJson().extractingPath("$.name").isEqualTo("A (cópia)");
		assertThat(copy).bodyJson().extractingPath("$.items[*].exercise.id").isEqualTo(List.of(supino, triceps));
		List<String> originalItems = read(get(BASE + "/{id}", id).exchange(), "$.items[*].id");
		List<String> copiedItems = read(copy, "$.items[*].id");
		assertThat(copiedItems).doesNotContainAnyElementsOf(originalItems);

		var second = post(BASE + "/{id}/duplicate", "", id).exchange();
		assertThat(second).bodyJson().extractingPath("$.name").isEqualTo("A (cópia 2)");
		checkDeferredConstraints();
	}

	@Test
	void copiaDeNomeLongoRespeitaOLimite() {
		String longName = "x".repeat(60);
		String id = plan(longName);

		var copy = post(BASE + "/{id}/duplicate", "", id).exchange();

		String name = read(copy, "$.name");
		assertThat(name).hasSize(60).endsWith(" (cópia)");
	}

}
