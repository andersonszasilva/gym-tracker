package dev.gymtracker.app.workout

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBR = Locale.forLanguageTag("pt-BR")

/** A5: carga com vírgula decimal e sem zeros à direita ("82,5", "80"). */
fun formatKg(kg: Double): String = DecimalFormat("#,##0.##", DecimalFormatSymbols(ptBR)).format(kg)

/** Aceita vírgula ou ponto ("82,5" ou "82.5"); nulo se não for um número válido. */
fun parseKg(text: String): Double? =
    text.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it >= 0 && !it.isNaN() }

/** "80 × 8" — peso corporal (0 kg) aparece só como repetições. */
fun formatSet(weightKg: Double, reps: Int): String =
    if (weightKg == 0.0) "$reps reps" else "${formatKg(weightKg)} × $reps"

/** Duração "1:05:09" ou "42:07". */
fun formatElapsed(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Data curta no fuso do aparelho ("12/12"). */
fun formatShortDate(isoInstant: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching {
        DateTimeFormatter.ofPattern("dd/MM", ptBR).format(Instant.parse(isoInstant).atZone(zone))
    }.getOrDefault("")

/** Nomes dos recordes devolvidos em `newRecords`. */
fun recordLabel(code: String): String = when (code) {
    "MAX_WEIGHT" -> "maior carga"
    "MAX_ESTIMATED_1RM" -> "maior 1RM estimado"
    "MAX_SESSION_VOLUME" -> "maior volume numa sessão"
    "MAX_REPS_AT_WEIGHT" -> "mais repetições com essa carga"
    else -> code
}

/** Data com dia da semana ("seg., 28/12/2026") no fuso do aparelho. */
fun formatLongDate(isoInstant: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching {
        DateTimeFormatter.ofPattern("EEE, dd/MM/yyyy", ptBR).format(Instant.parse(isoInstant).atZone(zone))
    }.getOrDefault("")

/** Diferença com sinal ("+2,5 kg", "−10 kg", "sem mudança"). */
fun formatDeltaKg(delta: Double): String = when {
    delta > 0 -> "+${formatKg(delta)} kg"
    delta < 0 -> "−${formatKg(-delta)} kg"
    else -> "sem mudança"
}
