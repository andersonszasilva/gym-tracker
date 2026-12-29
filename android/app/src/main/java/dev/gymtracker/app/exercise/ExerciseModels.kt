package dev.gymtracker.app.exercise

import kotlinx.serialization.Serializable

/**
 * Exercício do catálogo (F1). Grupo muscular e equipamento ficam como código (ex.: `PEITO`):
 * os rótulos vêm dos endpoints `/meta`, assim valores novos na API não quebram o app.
 */
@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val muscleGroup: String,
    val equipment: String,
    val description: String? = null,
    val instructions: String? = null,
    val active: Boolean = true,
)

/** Corpo de criação e edição (o PUT substitui todos os campos editáveis). */
@Serializable
data class ExerciseInput(
    val name: String,
    val muscleGroup: String,
    val equipment: String,
    val description: String? = null,
    val instructions: String? = null,
)

/** Envelope de paginação da API. */
@Serializable
data class PageResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    val isLast: Boolean get() = page + 1 >= totalPages
}

/** Valor de enum com rótulo para exibição (`/meta/muscle-groups`, `/meta/equipment`). */
@Serializable
data class Option(val code: String, val label: String)

/** Opções dos filtros e do formulário. */
data class ExerciseOptions(val muscleGroups: List<Option>, val equipment: List<Option>) {

    private val muscleGroupLabels = muscleGroups.associate { it.code to it.label }
    private val equipmentLabels = equipment.associate { it.code to it.label }

    fun muscleGroupLabel(code: String): String = muscleGroupLabels[code] ?: code
    fun equipmentLabel(code: String): String = equipmentLabels[code] ?: code
}

/** Situação do exercício na listagem (parâmetro `active` da API). */
enum class ActiveFilter(val param: String) { ACTIVE("true"), ARCHIVED("false") }

/** Critérios da listagem; nulos não filtram. */
data class ExerciseQuery(
    val text: String? = null,
    val muscleGroup: String? = null,
    val equipment: String? = null,
    val active: ActiveFilter = ActiveFilter.ACTIVE,
)
