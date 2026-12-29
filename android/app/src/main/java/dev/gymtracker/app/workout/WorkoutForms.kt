package dev.gymtracker.app.workout

import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.messageFor

/** Valores digitados para uma série (peso como texto, aceitando vírgula). */
data class SetDraft(
    val weight: String = "",
    val reps: String = "",
    val warmup: Boolean = false,
    val weightError: String? = null,
    val repsError: String? = null,
) {
    val hasErrors: Boolean get() = weightError != null || repsError != null

    /** Mesmos limites da API: 0–999,99 kg com até 2 casas; 0–100 repetições. */
    fun validated(): SetDraft {
        val kg = parseKg(weight)
        val r = reps.trim().toIntOrNull()
        return copy(
            weightError = when {
                weight.isBlank() -> "Informe a carga"
                kg == null || kg > 999.99 -> "Entre 0 e 999,99"
                weight.trim().replace(',', '.').substringAfter('.', "").length > 2 -> "Até 2 casas decimais"
                else -> null
            },
            repsError = when {
                reps.isBlank() -> "Informe as reps"
                r == null || r !in 0..100 -> "Entre 0 e 100"
                else -> null
            },
        )
    }

    /** Só chamar após [validated] sem erros. */
    fun toInput() = SetInput(weightKg = parseKg(weight)!!, reps = reps.trim().toInt(), warmup = warmup)

    /** Erros por campo devolvidos pela API (400). */
    fun withServerErrors(error: Throwable): Pair<SetDraft, String?> {
        val fields = ((error as? ApiError.Http)?.problem?.errors).orEmpty()
        val draft = copy(weightError = fields["weightKg"] ?: weightError, repsError = fields["reps"] ?: repsError)
        return draft to (if (fields.isEmpty()) messageFor(error) else null)
    }

    companion object {
        fun of(weightKg: Double, reps: Int, warmup: Boolean = false) =
            SetDraft(weight = formatKg(weightKg).replace(".", ""), reps = reps.toString(), warmup = warmup)
    }
}

/**
 * Sugestão para a próxima série (A3: registrar com no máximo 2 toques):
 * repete a última série deste treino; na primeira, usa a série correspondente da última vez;
 * sem histórico, fica em branco.
 */
fun suggestNextSet(entry: SessionEntry): SetDraft {
    entry.sets.lastOrNull()?.let { return SetDraft.of(it.weightKg, it.reps) }
    val previous = entry.previous?.sets.orEmpty()
    val match = previous.firstOrNull { !it.warmup } ?: previous.firstOrNull()
    return match?.let { SetDraft.of(it.weightKg, it.reps) } ?: SetDraft()
}

/** Edição de uma série já registrada. */
data class SetForm(
    val entryId: String,
    val setId: String,
    val exerciseName: String,
    val setNumber: Int,
    val draft: SetDraft,
    val saving: Boolean = false,
    val error: String? = null,
) {
    companion object {
        fun from(entry: SessionEntry, set: SetEntry) =
            SetForm(entry.id, set.id, entry.exercise.name, set.setNumber, SetDraft.of(set.weightKg, set.reps, set.warmup))
    }
}

/** Descanso e anotação de um exercício do treino. */
data class EntryForm(
    val entryId: String,
    val exerciseName: String,
    val rest: String,
    val notes: String,
    /** Com séries registradas o exercício não pode ser trocado. */
    val hasSets: Boolean,
    val restError: String? = null,
    val notesError: String? = null,
    val saving: Boolean = false,
    val error: String? = null,
) {
    fun validated(): EntryForm {
        val seconds = rest.trim().toIntOrNull()
        return copy(
            restError = if (seconds == null || seconds !in 0..600) "Entre 0 e 600 segundos" else null,
            notesError = if (notes.trim().length > 1000) "Até 1000 caracteres" else null,
        )
    }

    val hasErrors: Boolean get() = restError != null || notesError != null

    fun toInput() = UpdateEntryInput(restSeconds = rest.trim().toInt(), notes = notes.trim())

    companion object {
        fun from(entry: SessionEntry) = EntryForm(
            entryId = entry.id,
            exerciseName = entry.exercise.name,
            rest = entry.restSeconds.toString(),
            notes = entry.notes.orEmpty(),
            hasSets = entry.sets.isNotEmpty(),
        )
    }
}

/** Anotação geral do treino. */
data class NotesForm(val notes: String, val saving: Boolean = false, val error: String? = null)

/** Ações que pedem confirmação antes de executar. */
sealed interface WorkoutConfirm {
    data object Finish : WorkoutConfirm
    data object Cancel : WorkoutConfirm
    data class RemoveEntry(val entryId: String, val exerciseName: String) : WorkoutConfirm
}
