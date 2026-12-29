package dev.gymtracker.app.workout.timer

import kotlinx.coroutines.flow.StateFlow

/** Descanso em contagem: termina em [endsAtMillis] (relógio do sistema). */
data class RestTimerState(val endsAtMillis: Long, val totalSeconds: Int, val label: String) {
    fun remainingSeconds(nowMillis: Long): Long = ((endsAtMillis - nowMillis + 999) / 1000).coerceAtLeast(0)
}

/**
 * Timer de descanso entre séries (F3.3). Continua valendo com o app em segundo plano ou fechado:
 * o fim é avisado por notificação com vibração.
 */
interface RestTimer {
    /** Descanso em andamento, ou nulo. */
    val state: StateFlow<RestTimerState?>

    fun start(seconds: Int, label: String)

    /** Soma (ou subtrai, se negativo) segundos ao descanso atual; encerra se zerar. */
    fun add(seconds: Int)

    fun stop()
}
