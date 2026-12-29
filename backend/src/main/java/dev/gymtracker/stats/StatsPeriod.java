package dev.gymtracker.stats;

import dev.gymtracker.shared.error.BadRequestException;
import dev.gymtracker.shared.web.DateRange;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/** Período do dashboard em dias locais (inclusive); padrão: últimos 90 dias até hoje. */
record StatsPeriod(LocalDate from, LocalDate to) {

	static final int DEFAULT_DAYS = 90;

	/** Limite para proteger o banco (o alvo de desempenho é para ~5 anos). */
	static final int MAX_YEARS = 10;

	static StatsPeriod resolve(LocalDate from, LocalDate to, Clock clock) {
		LocalDate end = to != null ? to : LocalDate.now(clock.withZone(DateRange.ZONE));
		LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1);
		if (start.isAfter(end)) {
			throw new BadRequestException("from deve ser anterior ou igual a to");
		}
		if (start.isBefore(end.minusYears(MAX_YEARS))) {
			throw new BadRequestException("o período pode ter no máximo %d anos".formatted(MAX_YEARS));
		}
		return new StatsPeriod(start, end);
	}

	Instant startInstant() {
		return from.atStartOfDay(DateRange.ZONE).toInstant();
	}

	/** Exclusivo: início do dia seguinte a {@code to}. */
	Instant endInstant() {
		return to.plusDays(1).atStartOfDay(DateRange.ZONE).toInstant();
	}

}
