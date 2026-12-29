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
@Serializable data object PlansRoute
@Serializable data object WorkoutRoute
@Serializable data object HistoryRoute
@Serializable data object DashboardRoute
@Serializable data object StatusRoute

/** Abas da barra inferior, na ordem de exibição. */
enum class TopLevelDestination(val label: String, @DrawableRes val icon: Int, val route: Any) {
    EXERCISES("Exercícios", R.drawable.ic_exercises, ExercisesGraph),
    PLANS("Fichas", R.drawable.ic_plans, PlansRoute),
    WORKOUT("Treino", R.drawable.ic_workout, WorkoutRoute),
    HISTORY("Histórico", R.drawable.ic_history, HistoryRoute),
    DASHBOARD("Dashboard", R.drawable.ic_dashboard, DashboardRoute),
}
