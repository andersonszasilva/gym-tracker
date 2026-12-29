package dev.gymtracker.app.core.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.gymtracker.app.core.network.RequestLocalNetworkAccess
import dev.gymtracker.app.dashboard.DashboardScreen
import dev.gymtracker.app.exercise.detail.ExerciseDetailScreen
import dev.gymtracker.app.exercise.form.ExerciseFormScreen
import dev.gymtracker.app.exercise.list.ExerciseListScreen
import dev.gymtracker.app.plan.editor.PlanEditorScreen
import dev.gymtracker.app.plan.list.PlanListScreen
import dev.gymtracker.app.plan.picker.ExercisePickerScreen
import dev.gymtracker.app.history.detail.SessionHistoryScreen
import dev.gymtracker.app.history.list.HistoryListScreen
import dev.gymtracker.app.history.progress.ExerciseProgressScreen
import dev.gymtracker.app.status.StatusScreen
import dev.gymtracker.app.workout.ResumeWorkoutViewModel
import dev.gymtracker.app.workout.WorkoutScreen
import dev.gymtracker.app.workout.picker.SessionPickerScreen

@Composable
fun GymTrackerApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val openStatus = { navController.navigate(StatusRoute) { launchSingleTop = true } }
    val openProgress = { id: String, name: String -> navController.navigate(ExerciseProgressRoute(id, name)) }

    RequestLocalNetworkAccess()

    val resume: ResumeWorkoutViewModel = hiltViewModel()
    val resumeWorkout by resume.resume.collectAsStateWithLifecycle()
    LaunchedEffect(resumeWorkout) {
        if (resumeWorkout) {
            resume.onResumed()
            navigateToTab(navController, WorkoutGraph)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(navController, destination.route) },
                        icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = ExercisesGraph,
            modifier = Modifier.padding(padding),
        ) {
            navigation<ExercisesGraph>(startDestination = ExercisesRoute) {
                composable<ExercisesRoute> {
                    ExerciseListScreen(
                        onOpenExercise = { id -> navController.navigate(ExerciseDetailRoute(id)) },
                        onCreateExercise = { navController.navigate(ExerciseFormRoute()) },
                        onOpenStatus = openStatus,
                    )
                }
                composable<ExerciseDetailRoute> {
                    ExerciseDetailScreen(
                        onBack = { navController.popBackStack() },
                        onOpenProgress = openProgress,
                        onEdit = { id -> navController.navigate(ExerciseFormRoute(id)) },
                    )
                }
                composable<ExerciseFormRoute> {
                    ExerciseFormScreen(
                        onBack = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() },
                    )
                }
            }
            navigation<PlansGraph>(startDestination = PlansRoute) {
                composable<PlansRoute> {
                    PlanListScreen(
                        onOpenPlan = { id -> navController.navigate(PlanEditorRoute(id)) },
                        onOpenStatus = openStatus,
                    )
                }
                composable<PlanEditorRoute> {
                    PlanEditorScreen(
                        onBack = { navController.popBackStack() },
                        onAddExercises = { planId -> navController.navigate(ExercisePickerRoute(planId)) },
                        // Cópia recém-criada substitui a ficha atual na pilha
                        onOpenPlan = { id ->
                            navController.navigate(PlanEditorRoute(id)) {
                                popUpTo<PlanEditorRoute> { inclusive = true }
                            }
                        },
                    )
                }
                composable<ExercisePickerRoute> {
                    ExercisePickerScreen(onDone = { navController.popBackStack() })
                }
            }
            navigation<WorkoutGraph>(startDestination = WorkoutRoute) {
                composable<WorkoutRoute> {
                    WorkoutScreen(
                        onAddExercises = { id -> navController.navigate(SessionPickerRoute(id)) },
                        onSwapExercise = { id, entryId -> navController.navigate(SessionPickerRoute(id, entryId)) },
                        onOpenStatus = openStatus,
                    )
                }
                composable<SessionPickerRoute> {
                    SessionPickerScreen(onDone = { navController.popBackStack() })
                }
            }
            navigation<HistoryGraph>(startDestination = HistoryRoute) {
                composable<HistoryRoute> {
                    HistoryListScreen(
                        onOpenSession = { id -> navController.navigate(SessionHistoryRoute(id)) },
                        onOpenStatus = openStatus,
                    )
                }
                composable<SessionHistoryRoute> {
                    SessionHistoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenExercise = openProgress,
                    )
                }
            }
            composable<ExerciseProgressRoute> {
                ExerciseProgressScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSession = { id -> navController.navigate(SessionHistoryRoute(id)) },
                )
            }
            composable<DashboardRoute> { DashboardScreen(onOpenStatus = openStatus, onOpenExercise = openProgress) }
            composable<StatusRoute> { StatusScreen(onBack = { navController.popBackStack() }) }
        }
    }
}

/** Troca de aba preservando a pilha de cada uma. */
private fun navigateToTab(navController: NavController, route: Any) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
