package dev.gymtracker.session;

/** Recordes pessoais por exercício (F4.6). */
public enum RecordType {

	/** Maior carga numa série válida. */
	MAX_WEIGHT,

	/** Maior 1RM estimado (Epley: carga × (1 + reps/30)). */
	MAX_ESTIMATED_1RM,

	/** Maior volume do exercício numa sessão. */
	MAX_SESSION_VOLUME,

	/** Mais repetições com a mesma carga. */
	MAX_REPS_AT_WEIGHT

}
