package dev.gymtracker.app.plan

import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.messageFor

/** Diálogo de nome e descrição da ficha (criar e renomear). */
data class PlanNameForm(
    val isEdit: Boolean = false,
    val name: String = "",
    val description: String = "",
    val nameError: String? = null,
    val descriptionError: String? = null,
    val saving: Boolean = false,
    /** Erro que não pertence a um campo (rede, servidor). */
    val error: String? = null,
) {
    val hasErrors: Boolean get() = nameError != null || descriptionError != null

    /** Corpo para a API; só chame depois de [validated] sem erros. */
    fun toInput() = PlanInput(name.trim(), description.trim().ifEmpty { null })

    /** Aplica as mesmas regras da API e preenche os erros por campo. */
    fun validated(): PlanNameForm {
        val trimmed = name.trim()
        return copy(
            nameError = when {
                trimmed.isEmpty() -> "Informe o nome."
                trimmed.length > NAME_MAX -> "Use no máximo $NAME_MAX caracteres."
                else -> null
            },
            descriptionError = if (description.trim().length > DESCRIPTION_MAX) {
                "Use no máximo $DESCRIPTION_MAX caracteres."
            } else {
                null
            },
            error = null,
        )
    }

    /** Distribui o erro da API: nome em uso (409), por campo (400) ou mensagem geral. */
    fun withFailure(error: Throwable): PlanNameForm {
        val problem = (error as? ApiError.Http)?.problem
        val base = copy(saving = false)
        if (problem?.code == "plan-name-taken") return base.copy(nameError = problem.detail)
        val byField = problem?.errors.orEmpty()
        if (byField.containsKey("name") || byField.containsKey("description")) {
            return base.copy(nameError = byField["name"], descriptionError = byField["description"])
        }
        return base.copy(error = messageFor(error))
    }

    companion object {
        const val NAME_MAX = 60
        const val DESCRIPTION_MAX = 2000

        fun edit(plan: PlanDetail) = PlanNameForm(isEdit = true, name = plan.name, description = plan.description.orEmpty())
    }
}

enum class ItemField(val apiName: String) {
    SETS("sets"),
    REPS_MIN("repsMin"),
    REPS_MAX("repsMax"),
    REST("restSeconds"),
    NOTES("notes"),
}

/** Diálogo de parâmetros de um item da ficha (F2.3). Os números ficam como texto enquanto o usuário digita. */
data class PlanItemForm(
    val itemId: String,
    val exerciseName: String,
    val sets: String,
    val repsMin: String,
    val repsMax: String,
    val restSeconds: String,
    val notes: String,
    val errors: Map<ItemField, String> = emptyMap(),
    val saving: Boolean = false,
    val error: String? = null,
) {
    fun edit(field: ItemField, value: String): PlanItemForm {
        val changed = when (field) {
            ItemField.SETS -> copy(sets = value.digitsOnly())
            ItemField.REPS_MIN -> copy(repsMin = value.digitsOnly())
            ItemField.REPS_MAX -> copy(repsMax = value.digitsOnly())
            ItemField.REST -> copy(restSeconds = value.digitsOnly())
            ItemField.NOTES -> copy(notes = value)
        }
        // A faixa de repetições é validada em conjunto: editar um lado limpa o erro dos dois.
        val cleared = if (field == ItemField.REPS_MIN || field == ItemField.REPS_MAX) {
            setOf(ItemField.REPS_MIN, ItemField.REPS_MAX)
        } else {
            setOf(field)
        }
        return changed.copy(errors = errors - cleared, error = null)
    }

    /** Valida com as mesmas regras da API (sets 1–20, reps 1–100 com mín ≤ máx, descanso 0–600). */
    fun validate(): Map<ItemField, String> = buildMap {
        val s = sets.toIntOrNull()
        val min = repsMin.toIntOrNull()
        val max = repsMax.toIntOrNull()
        val rest = restSeconds.toIntOrNull()
        if (s == null || s !in 1..20) put(ItemField.SETS, "De 1 a 20.")
        if (min == null || min !in 1..100) put(ItemField.REPS_MIN, "De 1 a 100.")
        if (max == null || max !in 1..100) {
            put(ItemField.REPS_MAX, "De 1 a 100.")
        } else if (min != null && min in 1..100 && max < min) {
            put(ItemField.REPS_MAX, "Menor que o mínimo.")
        }
        if (rest == null || rest !in 0..600) put(ItemField.REST, "De 0 a 600 s.")
        if (notes.trim().length > NOTES_MAX) put(ItemField.NOTES, "Use no máximo $NOTES_MAX caracteres.")
    }

    /** Corpo para a API; só chame quando [validate] estiver vazio. */
    fun toInput() = PlanItemInput(
        sets = sets.toInt(),
        repsMin = repsMin.toInt(),
        repsMax = repsMax.toInt(),
        restSeconds = restSeconds.toInt(),
        notes = notes.trim().ifEmpty { null },
    )

    fun withFailure(error: Throwable): PlanItemForm {
        val byField = (error as? ApiError.Http)?.problem?.errors.orEmpty().mapNotNull { (name, message) ->
            ItemField.entries.find { it.apiName == name }?.let { it to message }
        }.toMap()
        return if (byField.isNotEmpty()) {
            copy(saving = false, errors = byField)
        } else {
            copy(saving = false, error = messageFor(error))
        }
    }

    companion object {
        const val NOTES_MAX = 1000

        /** Sugestões de descanso, em segundos. */
        val REST_PRESETS = listOf(30, 60, 90, 120, 180)

        fun from(item: PlanItem) = PlanItemForm(
            itemId = item.id,
            exerciseName = item.exercise.name,
            sets = item.sets.toString(),
            repsMin = item.repsMin.toString(),
            repsMax = item.repsMax.toString(),
            restSeconds = item.restSeconds.toString(),
            notes = item.notes.orEmpty(),
        )
    }
}

private fun String.digitsOnly() = filter(Char::isDigit).take(4)
