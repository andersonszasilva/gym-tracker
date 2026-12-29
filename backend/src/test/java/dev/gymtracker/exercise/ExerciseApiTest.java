package dev.gymtracker.exercise;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gymtracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ExerciseApiTest extends IntegrationTest {

	private static final String BASE = "/api/v1/exercises";

	private String create(String name, String group, String equipment) {
		var result = post(BASE, """
				{"name": "%s", "muscleGroup": "%s", "equipment": "%s"}
				""".formatted(name, group, equipment)).exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return read(result, "$.id");
	}

	// ---------- F1.1 / F1.2: CRUD e campos ----------

	@Test
	void criaEConsultaExercicio() {
		var result = post(BASE, """
				{"name": "  Supino   declinado  ", "muscleGroup": "PEITO", "equipment": "BARRA",
				 "description": "Porção inferior do peitoral", "instructions": "Desça a barra até o peito", "extra": 1}
				""").exchange();

		assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location",
				BASE + "/" + read(result, "$.id"));
		assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Supino declinado"); // normalizado
		assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);

		String id = read(result, "$.id");
		var fetched = get(BASE + "/{id}", id).exchange();
		assertThat(fetched).hasStatusOk();
		assertThat(fetched).bodyJson().extractingPath("$.instructions").isEqualTo("Desça a barra até o peito");
		assertThat(fetched).bodyJson().extractingPath("$.muscleGroup").isEqualTo("PEITO");
	}

	@Test
	void atualizaExercicio() {
		String id = create("Remada cavalinho", "COSTAS", "BARRA");

		var result = put(BASE + "/{id}", """
				{"name": "Remada cavalinho apoiada", "muscleGroup": "COSTAS", "equipment": "MAQUINA", "description": " "}
				""", id).exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Remada cavalinho apoiada");
		assertThat(result).bodyJson().extractingPath("$.equipment").isEqualTo("MAQUINA");
		assertThat(result).bodyJson().extractingPath("$.description").isNull(); // em branco vira null
	}

	@Test
	void validaCamposObrigatorios() {
		var result = post(BASE, """
				{"name": "", "muscleGroup": null}
				""").exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors.name").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.errors.muscleGroup").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.errors.equipment").isNotNull();
	}

	@Test
	void rejeitaEnumInvalido() {
		assertThat(post(BASE, """
				{"name": "X", "muscleGroup": "PESCOCO", "equipment": "BARRA"}
				""")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get(BASE + "?muscleGroup=PESCOCO")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void nomeEhUnicoSemDiferenciarMaiusculas() {
		create("Pullover", "COSTAS", "HALTER");

		var result = post(BASE, """
				{"name": "PULLOVER", "muscleGroup": "PEITO", "equipment": "HALTER"}
				""").exchange();

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("exercise-name-taken");
	}

	@Test
	void atualizarMantendoProprioNomeNaoConflita() {
		String id = create("Pullover", "COSTAS", "HALTER");

		assertThat(put(BASE + "/{id}", """
				{"name": "pullover", "muscleGroup": "PEITO", "equipment": "HALTER"}
				""", id)).hasStatusOk();
	}

	@Test
	void exercicioInexistenteRetorna404() {
		assertThat(get(BASE + "/{id}", "4b6f8c1e-0000-0000-0000-000000000000")).hasStatus(HttpStatus.NOT_FOUND);
	}

	// ---------- F1.3: filtros ----------

	@Test
	void filtraPorGrupoEquipamentoETexto() {
		var result = get(BASE + "?muscleGroup=COSTAS&equipment=POLIA&q=PUXADA").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.content[0].name").isEqualTo("Puxada frontal");
	}

	@Test
	void buscaIgnoraAcentosNosDoisSentidos() {
		create("Tríceps patada unilateral", "TRICEPS", "HALTER");
		create("Elevação pélvica unilateral", "GLUTEOS", "BARRA");

		assertThat(get(BASE + "?q=triceps patada")).bodyJson().extractingPath("$.content[0].name").isEqualTo("Tríceps patada unilateral");
		assertThat(get(BASE + "?q=ELEVACAO PELVICA UNI")).bodyJson().extractingPath("$.content[0].name").isEqualTo("Elevação pélvica unilateral");
		assertThat(get(BASE + "?q=pélvica uni")).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
	}

	@Test
	void buscaTratarCuringasComoTextoLiteral() {
		assertThat(get(BASE + "?q=%25")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
	}

	@Test
	void paginaEOrdenaPorNome() {
		var result = get(BASE + "?muscleGroup=PEITO&size=2").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.size").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.content[0].name").isEqualTo("Crossover na polia");
	}

	@Test
	void ordenacaoPorCampoInexistenteRetorna400() {
		assertThat(get(BASE + "?sort=inexistente")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// ---------- F1.4: arquivamento ----------

	@Test
	void arquivaERestauraExercicio() {
		String id = create("Voador invertido", "OMBROS", "MAQUINA");

		assertThat(delete(BASE + "/{id}", id)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(delete(BASE + "/{id}", id)).hasStatus(HttpStatus.NO_CONTENT); // idempotente

		// some da listagem padrão, aparece nos arquivados e continua acessível por id
		assertThat(get(BASE + "?q=voador")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
		assertThat(get(BASE + "?q=voador&active=false")).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
		assertThat(get(BASE + "?q=voador&active=all")).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
		assertThat(get(BASE + "/{id}", id)).bodyJson().extractingPath("$.active").isEqualTo(false);

		// criar com o mesmo nome orienta a restaurar
		var conflict = post(BASE, """
				{"name": "Voador invertido", "muscleGroup": "OMBROS", "equipment": "MAQUINA"}
				""").exchange();
		assertThat(conflict).hasStatus(HttpStatus.CONFLICT);
		assertThat(conflict).bodyJson().extractingPath("$.detail").asString().contains("arquivado");

		var restored = post(BASE + "/{id}/restore", "", id).exchange();
		assertThat(restored).hasStatusOk();
		assertThat(restored).bodyJson().extractingPath("$.active").isEqualTo(true);
	}

	@Test
	void parametroActiveInvalidoRetorna400() {
		assertThat(get(BASE + "?active=talvez")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// ---------- F1.6: seed ----------

	@Test
	void catalogoInicialEstaDisponivel() {
		var result = get(BASE + "?size=100").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(33);
	}

	// ---------- metadados ----------

	@Test
	void metadadosListamEnumsComRotulos() {
		var groups = get("/api/v1/meta/muscle-groups").exchange();
		assertThat(groups).hasStatusOk();
		assertThat(groups).bodyJson().extractingPath("$.length()").isEqualTo(13);
		assertThat(groups).bodyJson().extractingPath("$[0]").isEqualTo(java.util.Map.of("code", "PEITO", "label", "Peito"));

		assertThat(get("/api/v1/meta/equipment")).bodyJson().extractingPath("$.length()").isEqualTo(9);
	}

}
