package dev.gymtracker.shared.web;

import dev.gymtracker.shared.error.BadRequestException;

/** Parâmetro {@code active} das listagens: {@code true} (padrão), {@code false} ou {@code all}. */
public final class ActiveParam {

	private ActiveParam() {
	}

	/** @return {@code true} só ativos, {@code false} só arquivados, {@code null} todos */
	public static Boolean parse(String value) {
		return switch (value.toLowerCase()) {
			case "true" -> Boolean.TRUE;
			case "false" -> Boolean.FALSE;
			case "all" -> null;
			default -> throw new BadRequestException("active deve ser true, false ou all");
		};
	}

}
