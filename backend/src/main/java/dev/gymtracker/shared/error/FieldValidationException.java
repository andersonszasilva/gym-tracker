package dev.gymtracker.shared.error;

/**
 * Regra de validação que envolve mais de um campo (ex.: faixa de repetições) → HTTP 400,
 * no mesmo formato do Bean Validation ({@code errors.<campo>}).
 */
public class FieldValidationException extends RuntimeException {

	private final String field;

	public FieldValidationException(String field, String message) {
		super(message);
		this.field = field;
	}

	public String field() {
		return field;
	}

}
