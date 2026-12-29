package dev.gymtracker.app.core.navigation

import androidx.annotation.DrawableRes
import dev.gymtracker.app.R
import kotlinx.serialization.Serializable

/** Grafo da aba Exercícios: lista → detalhe → formulário. */
@Serializable data object ExercisesGraph
@Serializable data object ExercisesRoute
@Serializable data class ExerciseDetailRoute(val id: String)
/** `id` nulo = novo exercício. */
@Serializable data class ExerciseFormRoute(val id: String? = null)
/** Grafo da aba Fichas: lista → editor → seletor de exercícios. */
@Serializable data object PlansGraph
@Serializable data object PlansRoute
@Serializable data class PlanEditorRoute(val id: String)
@Serializable data class ExercisePickerRoute(val planId: String)
/** Grafo da aba Treino: treino em andamento (ou início) → seletor de exercícios. */
@Serializable data object WorkoutGraph
@Serializable data object WorkoutRoute
/** `entryId` presente = trocar o exercício desse item em vez de adicionar. */
@Serializable data class SessionPickerRoute(val sessionId: String, val entryId: String? = null)
@Serializable data object HistoryRoute
@Serializable data object DashboardRoute
@Serializable data object StatusRoute

/** Abas da barra inferior, na ordem de exibição. */
enum class TopLevelDestination(val label: String, @DrawableRes val icon: Int, val route: Any) {
    EXERCISES("Exercícios", R.drawable.ic_exercises, ExercisesGraph),
    PLANS("Fichas", R.drawable.ic_plans, PlansGraph),
    WORKOUT("Treino", R.drawable.ic_workout, WorkoutGraph),
    HISTORY("Histórico", R.drawable.ic_history, HistoryRoute),
    DASHBOARD("Dashboard", R.drawable.ic_dashboard, DashboardRoute),
}
