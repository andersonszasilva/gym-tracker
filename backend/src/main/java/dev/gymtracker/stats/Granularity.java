package dev.gymtracker.stats;

import dev.gymtracker.shared.error.BadRequestException;

/** Agrupamento das séries temporais; o nome em SQL vai para {@code date_trunc}. */
public enum Granularity {

	WEEK("week"), MONTH("month");

	private final String sql;

	Granularity(String sql) {
		this.sql = sql;
	}

	String sql() {
		return sql;
	}

	static Granularity parse(String value) {
		try {
			return valueOf(value.toUpperCase());
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("granularity deve ser WEEK ou MONTH");
		}
	}

}
