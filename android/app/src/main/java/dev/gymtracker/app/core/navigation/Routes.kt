package dev.gymtracker.app.core.navigation

import androidx.annotation.DrawableRes
import dev.gymtracker.app.R
import kotlinx.serialization.Serializable

@Serializable data object ExercisesRoute
@Serializable data object PlansRoute
@Serializable data object WorkoutRoute
@Serializable data object HistoryRoute
@Serializable data object DashboardRoute
@Serializable data object StatusRoute

/** Abas da barra inferior, na ordem de exibição. */
enum class TopLevelDestination(val label: String, @DrawableRes val icon: Int, val route: Any) {
    EXERCISES("Exercícios", R.drawable.ic_exercises, ExercisesRoute),
    PLANS("Fichas", R.drawable.ic_plans, PlansRoute),
    WORKOUT("Treino", R.drawable.ic_workout, WorkoutRoute),
    HISTORY("Histórico", R.drawable.ic_history, HistoryRoute),
    DASHBOARD("Dashboard", R.drawable.ic_dashboard, DashboardRoute),
}
