package dev.gymtracker.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configurações próprias da aplicação (prefixo {@code gymtracker}).
 *
 * @param security credenciais da API (HTTP Basic, usuário único no MVP)
 * @param timezone fuso usado nas agregações por semana/mês
 */
@Validated
@ConfigurationProperties("gymtracker")
public record GymTrackerProperties(@Valid @NotNull Security security, @NotNull ZoneId timezone) {

	public record Security(@NotBlank String username, @NotBlank String password) {
	}

}
