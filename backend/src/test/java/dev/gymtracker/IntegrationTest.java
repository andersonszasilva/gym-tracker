package dev.gymtracker;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base dos testes de integração: contexto completo + PostgreSQL (Testcontainers, compartilhado).
 * Cada teste roda em transação revertida ao final, então os dados não vazam entre testes.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTest {

	private static final String AUTH = "Basic dGVzdDp0ZXN0"; // test:test (application-test.yml)

	@Autowired
	protected MockMvcTester mvc;

	protected MockMvcRequestBuilder get(String uri, Object... vars) {
		return mvc.get().uri(uri, vars).header("Authorization", AUTH);
	}

	protected MockMvcRequestBuilder post(String uri, String json, Object... vars) {
		return mvc.post().uri(uri, vars).header("Authorization", AUTH)
			.contentType(MediaType.APPLICATION_JSON).content(json);
	}

	protected MockMvcRequestBuilder put(String uri, String json, Object... vars) {
		return mvc.put().uri(uri, vars).header("Authorization", AUTH)
			.contentType(MediaType.APPLICATION_JSON).content(json);
	}

	/** PATCH com JSON; o corpo vai em {@code .content(...)}. */
	protected MockMvcRequestBuilder patch(String uri, Object... vars) {
		return mvc.patch().uri(uri, vars).header("Authorization", AUTH).contentType(MediaType.APPLICATION_JSON);
	}

	protected MockMvcRequestBuilder delete(String uri, Object... vars) {
		return mvc.delete().uri(uri, vars).header("Authorization", AUTH);
	}

	/** Lê um valor do corpo JSON da resposta (ex.: {@code "$.id"}). */
	protected static <T> T read(MvcTestResult result, String jsonPath) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), jsonPath);
		}
		catch (java.io.IOException ex) {
			throw new java.io.UncheckedIOException(ex);
		}
	}

}
