package dev.gymtracker.shared.user;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Identifica o usuário dono dos dados da requisição.
 * <p>
 * MVP (decisão D2): usuário único, sempre o registro seed de {@code user_account}.
 * No multiusuário, este é o único ponto a trocar (resolver a partir do principal autenticado).
 */
@Component
public class CurrentUser {

	public static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

	public UUID id() {
		return OWNER_ID;
	}

}
