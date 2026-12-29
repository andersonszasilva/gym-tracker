package dev.gymtracker.app.plan.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.EmptyState
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.Option
import dev.gymtracker.app.exercise.components.ArchivedBadge
import dev.gymtracker.app.plan.PlanSummary
import dev.gymtracker.app.plan.components.PlanNameDialog

@Composable
fun PlanListScreen(
    onOpenPlan: (id: String) -> Unit,
    onOpenStatus: () -> Unit,
    viewModel: PlanListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.openPlanId) {
        state.openPlanId?.let {
            viewModel.onPlanOpened()
            onOpenPlan(it)
        }
    }
    PlanListContent(
        state = state,
        onOpenPlan = onOpenPlan,
        onOpenStatus = onOpenStatus,
        onArchivedChange = viewModel::onArchivedChange,
        onRetry = viewModel::reload,
        onCreate = viewModel::startCreate,
    )
    state.createForm?.let { form ->
        PlanNameDialog(
            form = form,
            onChange = viewModel::onCreateFormChange,
            onConfirm = viewModel::submitCreate,
            onDismiss = viewModel::dismissCreate,
        )
    }
}

@Composable
private fun PlanListContent(
    state: PlanListUiState,
    onOpenPlan: (String) -> Unit,
    onOpenStatus: () -> Unit,
    onArchivedChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onCreate: () -> Unit,
) {
    ScreenScaffold(
        title = "Fichas",
        actions = {
            IconButton(onClick = onOpenStatus) {
                Icon(painterResource(R.drawable.ic_cloud), contentDescription = "Status da conexão")
            }
        },
        floatingActionButton = {
            if (!state.archived) {
                ExtendedFloatingActionButton(
                    onClick = onCreate,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text("Nova ficha") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                FilterChip(
                    selected = state.archived,
                    onClick = { onArchivedChange(!state.archived) },
                    label = { Text("Arquivadas") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_archive), contentDescription = null) },
                )
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    state.loading && state.plans.isEmpty() -> LoadingState()
                    state.error != null -> ErrorState(state.error, onRetry)
                    state.plans.isEmpty() && state.archived -> EmptyState(
                        title = "Nenhuma ficha arquivada",
                        message = "Fichas arquivadas aparecem aqui e podem ser restauradas.",
                    )
                    state.plans.isEmpty() -> EmptyState(
                        title = "Nenhuma ficha ainda",
                        message = "Monte suas fichas (ex.: A, B e C) com os exercícios do catálogo.",
                        actionLabel = "Criar ficha",
                        onAction = onCreate,
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp), // espaço para o botão
                    ) {
                        items(state.plans, key = PlanSummary::id) { plan ->
                            PlanRow(plan, state.options) { onOpenPlan(plan.id) }
                            HorizontalDivider()
                        }
                    }
                }
                if (state.loading && state.plans.isNotEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }
}

@Composable
private fun PlanRow(plan: PlanSummary, options: ExerciseOptions?, onClick: () -> Unit) {
    val count = when (plan.itemCount) {
        0 -> "Sem exercícios"
        1 -> "1 exercício"
        else -> "${plan.itemCount} exercícios"
    }
    val groups = plan.muscleGroups.joinToString(", ") { options?.muscleGroupLabel(it) ?: it }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(plan.name, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Column {
                plan.description?.let { Text(it) }
                Text(
                    if (groups.isEmpty()) count else "$count · $groups",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = if (plan.active) null else ({ ArchivedBadge() }),
    )
}

@Preview(showBackground = true)
@Composable
private fun PlanListPreview() {
    GymTrackerTheme(dynamicColor = false) {
        PlanListContent(
            state = PlanListUiState(
                loading = false,
                options = ExerciseOptions(
                    listOf(Option("PEITO", "Peito"), Option("TRICEPS", "Tríceps")),
                    emptyList(),
                ),
                plans = listOf(
                    PlanSummary("1", "A", "Peito e tríceps", itemCount = 5, muscleGroups = listOf("PEITO", "TRICEPS")),
                    PlanSummary("2", "B", itemCount = 0),
                ),
            ),
            onOpenPlan = {},
            onOpenStatus = {},
            onArchivedChange = {},
            onRetry = {},
            onCreate = {},
        )
    }
}
