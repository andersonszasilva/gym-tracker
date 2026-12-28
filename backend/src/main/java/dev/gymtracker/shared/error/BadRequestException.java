package dev.gymtracker.shared.error;

/** Parâmetro de requisição inválido não coberto pelo Bean Validation → HTTP 400. */
public class BadRequestException extends RuntimeException {

	public BadRequestException(String message) {
		super(message);
	}

}
