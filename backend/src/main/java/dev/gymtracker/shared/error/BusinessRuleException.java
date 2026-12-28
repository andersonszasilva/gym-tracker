package dev.gymtracker.shared.error;

/** Violação de regra de negócio ou conflito de estado → HTTP 409. */
public class BusinessRuleException extends RuntimeException {

	private final String code;

	public BusinessRuleException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String code() {
		return code;
	}

}
