package dev.gymtracker;

import org.springframework.boot.SpringApplication;

/** Sobe a aplicação localmente com PostgreSQL via Testcontainers: ./gradlew bootTestRun */
public class TestBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(BackendApplication::main)
			.with(TestcontainersConfiguration.class)
			.withAdditionalProfiles("test")
			.run(args);
	}

}
