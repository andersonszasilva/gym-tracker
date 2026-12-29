package dev.gymtracker.shared.web;

import dev.gymtracker.shared.error.BadRequestException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Período {@code from}–{@code to} em datas locais (inclusive), no fuso do usuário; vira o intervalo
 * semiaberto {@code [start, end)} em instantes. Datas ausentes deixam o lado aberto.
 */
public record DateRange(Instant start, Instant end) {

	/** Fuso das datas e agregações (§4 da especificação). */
	public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

	public static DateRange of(LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new BadRequestException("from deve ser anterior ou igual a to");
		}
		return new DateRange(from == null ? null : from.atStartOfDay(ZONE).toInstant(),
				to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant());
	}

}
