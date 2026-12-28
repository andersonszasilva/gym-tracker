package dev.gymtracker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BackendApplicationTests {

	@Autowired
	MockMvcTester mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void flywayCriaUsuarioSeed() {
		Integer users = jdbc.queryForObject("select count(*) from user_account", Integer.class);
		assertThat(users).isEqualTo(1);
	}

	@Test
	void healthEhPublico() {
		assertThat(mvc.get().uri("/actuator/health/readiness")).hasStatusOk();
		assertThat(mvc.get().uri("/actuator/health/liveness")).hasStatusOk();
	}

	@Test
	void apiExigeAutenticacao() {
		assertThat(mvc.get().uri("/api/v1/exercises")).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void credencialValidaPassaPelaSeguranca() {
		// Ainda não há endpoints de domínio: autenticado, a rota inexistente responde 404 (e não 401).
		assertThat(mvc.get().uri("/api/v1/exercises").with(r -> {
			r.addHeader("Authorization", "Basic dGVzdDp0ZXN0"); // test:test
			return r;
		})).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void openApiEhPublico() {
		assertThat(mvc.get().uri("/api-docs")).hasStatusOk();
	}

}
