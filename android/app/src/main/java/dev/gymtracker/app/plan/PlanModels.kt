package dev.gymtracker.app.plan

import kotlinx.serialization.Serializable

/** Linha da lista de fichas. `muscleGroups` são códigos, na ordem dos itens. */
@Serializable
data class PlanSummary(
    val id: String,
    val name: String,
    val description: String? = null,
    val displayOrder: Int = 0,
    val active: Boolean = true,
    val itemCount: Int = 0,
    val muscleGroups: List<String> = emptyList(),
)

/** Ficha completa, com os itens na ordem. */
@Serializable
data class PlanDetail(
    val id: String,
    val name: String,
    val description: String? = null,
    val displayOrder: Int = 0,
    val active: Boolean = true,
    val items: List<PlanItem> = emptyList(),
)

@Serializable
data class PlanItem(
    val id: String,
    val position: Int,
    val exercise: ExerciseRef,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val notes: String? = null,
)

/** Exercício do item; `active = false` = arquivado depois de entrar na ficha. */
@Serializable
data class ExerciseRef(
    val id: String,
    val name: String,
    val muscleGroup: String,
    val equipment: String,
    val active: Boolean = true,
)

@Serializable
data class PlanInput(val name: String, val description: String? = null)

/** Parâmetros do item. Na edição, `exerciseId` é ignorado pela API. */
@Serializable
data class PlanItemInput(
    val exerciseId: String? = null,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val notes: String? = null,
) {
    companion object {
        /** Valores usados ao adicionar um exercício pelo catálogo; ajustáveis depois. */
        fun defaults(exerciseId: String) =
            PlanItemInput(exerciseId = exerciseId, sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90)
    }
}

/** "8–12" ou "10" quando a faixa é um número fixo. */
fun formatReps(min: Int, max: Int): String = if (min == max) "$min" else "$min–$max"

/** Descanso em minutos:segundos ("1:30"); zero = "sem descanso". */
fun formatRest(seconds: Int): String =
    if (seconds == 0) "sem descanso" else "%d:%02d".format(seconds / 60, seconds % 60)

/** Resumo de um item: "3 × 8–12 · descanso 1:30". */
fun PlanItem.prescription(): String {
    val rest = if (restSeconds == 0) formatRest(0) else "descanso ${formatRest(restSeconds)}"
    return "$sets × ${formatReps(repsMin, repsMax)} · $rest"
}
