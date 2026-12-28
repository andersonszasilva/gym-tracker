package dev.gymtracker.shared.error;

/** Recurso inexistente (ou de outro usuário) → HTTP 404. */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String resource, Object id) {
		super("%s %s não encontrado".formatted(resource, id));
	}

}
