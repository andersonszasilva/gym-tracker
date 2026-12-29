package dev.gymtracker.app.plan.editor

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import dev.gymtracker.app.exercise.components.ArchivedBadge
import dev.gymtracker.app.plan.ExerciseRef
import dev.gymtracker.app.plan.PlanDetail
import dev.gymtracker.app.plan.PlanItem
import dev.gymtracker.app.plan.components.PlanItemDialog
import dev.gymtracker.app.plan.components.PlanNameDialog
import dev.gymtracker.app.plan.prescription
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun PlanEditorScreen(
    onBack: () -> Unit,
    onAddExercises: (planId: String) -> Unit,
    onOpenPlan: (id: String) -> Unit,
    viewModel: PlanEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(state.openPlanId) {
        state.openPlanId?.let {
            viewModel.onPlanOpened()
            onOpenPlan(it)
        }
    }

    PlanEditorContent(
        state = state,
        snackbar = snackbar,
        actions = PlanEditorActions(
            onBack = onBack,
            onRetry = { viewModel.load() },
            onAddExercises = { state.plan?.let { onAddExercises(it.id) } },
            onRename = viewModel::startRename,
            onDuplicate = viewModel::duplicate,
            onArchive = viewModel::archive,
            onRestore = viewModel::restore,
            onOpenItem = viewModel::openItem,
            onMoveItem = viewModel::moveItem,
            onDragStopped = viewModel::commitOrder,
        ),
    )

    state.nameForm?.let { form ->
        PlanNameDialog(
            form = form,
            onChange = viewModel::onNameFormChange,
            onConfirm = viewModel::submitRename,
            onDismiss = viewModel::dismissNameForm,
        )
    }
    state.itemForm?.let { form ->
        PlanItemDialog(
            form = form,
            editable = state.plan?.active == true,
            onChange = viewModel::onItemFieldChange,
            onConfirm = viewModel::submitItem,
            onRemove = viewModel::removeItem,
            onDismiss = viewModel::dismissItemForm,
        )
    }
}

class PlanEditorActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAddExercises: () -> Unit = {},
    val onRename: () -> Unit = {},
    val onDuplicate: () -> Unit = {},
    val onArchive: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onOpenItem: (String) -> Unit = {},
    val onMoveItem: (fromId: String, toId: String) -> Unit = { _, _ -> },
    val onDragStopped: () -> Unit = {},
)

@Composable
private fun PlanEditorContent(state: PlanEditorUiState, snackbar: SnackbarHostState, actions: PlanEditorActions) {
    val plan = state.plan
    val editable = plan?.active == true
    var menuOpen by remember { mutableStateOf(false) }
    var confirmArchive by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(
        title = plan?.name ?: "Ficha",
        onBack = actions.onBack,
        snackbarHostState = snackbar,
        actions = {
            if (plan != null) {
                if (editable) {
                    IconButton(onClick = actions.onRename) {
                        Icon(painterResource(R.drawable.ic_edit), contentDescription = "Editar nome")
                    }
                }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Mais opções")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Duplicar") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null) },
                        enabled = !state.busy,
                        onClick = {
                            menuOpen = false
                            actions.onDuplicate()
                        },
                    )
                    if (editable) {
                        DropdownMenuItem(
                            text = { Text("Arquivar") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_archive), contentDescription = null) },
                            enabled = !state.busy,
                            onClick = {
                                menuOpen = false
                                confirmArchive = true
                            },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (editable) {
                ExtendedFloatingActionButton(
                    onClick = actions.onAddExercises,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text("Exercícios") },
                )
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when {
            plan == null && state.loading -> LoadingState(contentModifier)
            plan == null -> ErrorState(state.error ?: "Ficha não encontrada.", actions.onRetry, contentModifier)
            else -> Column(contentModifier.fillMaxSize()) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                PlanHeader(plan, onRestore = actions.onRestore, busy = state.busy)
                if (state.items.isEmpty()) {
                    EmptyState(
                        title = "Ficha vazia",
                        message = if (editable) "Adicione exercícios do catálogo." else "Esta ficha não tem exercícios.",
                        actionLabel = if (editable) "Adicionar exercícios" else null,
                        onAction = actions.onAddExercises,
                    )
                } else {
                    ItemList(state.items, state.options, editable, actions)
                }
            }
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Arquivar ficha?") },
            text = { Text("Ela sai da lista de fichas, mas os treinos feitos com ela continuam no histórico. Você pode restaurá-la depois.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    actions.onArchive()
                }) { Text("Arquivar") }
            },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun PlanHeader(plan: PlanDetail, onRestore: () -> Unit, busy: Boolean) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.description?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!plan.active) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArchivedBadge()
                Text(
                    "Ficha arquivada: restaure para editar.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onRestore, enabled = !busy) { Text("Restaurar") }
            }
        } else if (plan.items.size > 1) {
            Text(
                "Toque num exercício para ajustar séries e descanso. Arraste pela alça para reordenar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ItemList(items: List<PlanItem>, options: ExerciseOptions?, editable: Boolean, actions: PlanEditorActions) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        actions.onMoveItem(from.key as String, to.key as String)
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = PlanItem::id) { item ->
            ReorderableItem(reorderState, key = item.id, enabled = editable) { dragging ->
                val elevation by animateDpAsState(if (dragging) 8.dp else 1.dp, label = "elevação")
                Card(
                    onClick = { actions.onOpenItem(item.id) },
                    elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${items.indexOf(item) + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                        ItemText(item, options, Modifier.weight(1f))
                        if (editable) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                    onDragStopped = {
                                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                        actions.onDragStopped()
                                    },
                                ),
                            ) {
                                Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = "Arrastar para reordenar")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemText(item: PlanItem, options: ExerciseOptions?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.exercise.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
            if (!item.exercise.active) ArchivedBadge()
        }
        Text(
            "${item.prescription()} · ${options?.muscleGroupLabel(item.exercise.muscleGroup) ?: item.exercise.muscleGroup}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        item.notes?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PlanEditorPreview() {
    val items = listOf(
        PlanItem("1", 1, ExerciseRef("e1", "Supino reto com barra", "PEITO", "BARRA"), 4, 6, 10, 120, "Última série até a falha"),
        PlanItem("2", 2, ExerciseRef("e2", "Tríceps na polia", "TRICEPS", "POLIA", active = false), 3, 12, 12, 60),
    )
    GymTrackerTheme(dynamicColor = false) {
        PlanEditorContent(
            state = PlanEditorUiState(
                loading = false,
                plan = PlanDetail("p", "A", "Peito e tríceps", items = items),
                items = items,
            ),
            snackbar = SnackbarHostState(),
            actions = PlanEditorActions(),
        )
    }
}
