package dev.gymtracker.app.plan.picker

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.EmptyState
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.list.ExerciseListViewModel
import dev.gymtracker.app.exercise.list.ExerciseRow
import dev.gymtracker.app.exercise.list.OptionFilterChip
import dev.gymtracker.app.exercise.list.SearchField

/** Catálogo (só ativos) para adicionar exercícios à ficha; cada toque adiciona um item com valores padrão. */
@Composable
fun ExercisePickerScreen(
    onDone: () -> Unit,
    viewModel: ExercisePickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CatalogPicker(
        title = "Adicionar exercícios",
        hint = "Cada toque adiciona o exercício com 3 × 8–12 e 1:30 de descanso; ajuste depois na ficha.",
        adding = state.adding,
        added = state.added,
        message = state.message,
        onDismissMessage = viewModel::dismissMessage,
        onPick = viewModel::add,
        onDone = onDone,
    )
}

/**
 * Catálogo de exercícios ativos com busca e filtros, para escolher exercícios (fichas e treinos).
 * `added` marca os já escolhidos nesta visita; `adding`, os que estão sendo salvos.
 */
@Composable
fun CatalogPicker(
    title: String,
    hint: String?,
    adding: Set<String>,
    added: Map<String, Int>,
    message: String?,
    onDismissMessage: () -> Unit,
    onPick: (Exercise) -> Unit,
    onDone: () -> Unit,
    doneLabel: String? = "Concluir",
    catalog: ExerciseListViewModel = hiltViewModel(),
) {
    val list by catalog.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            onDismissMessage()
        }
    }

    ScreenScaffold(
        title = title,
        onBack = onDone,
        snackbarHostState = snackbar,
        actions = {
            if (doneLabel != null) TextButton(onClick = onDone) { Text(doneLabel) }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(list.searchText, catalog::onSearchTextChange)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionFilterChip(
                    allLabel = "Grupo muscular",
                    selected = list.muscleGroup,
                    options = list.options?.muscleGroups.orEmpty(),
                    onSelect = catalog::onMuscleGroupChange,
                )
                OptionFilterChip(
                    allLabel = "Equipamento",
                    selected = list.equipment,
                    options = list.options?.equipment.orEmpty(),
                    onSelect = catalog::onEquipmentChange,
                )
            }
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    list.loading && list.items.isEmpty() -> LoadingState()
                    list.error != null -> ErrorState(list.error!!, catalog::reload)
                    list.items.isEmpty() -> EmptyState(
                        title = "Nenhum exercício encontrado",
                        message = "Ajuste a busca ou cadastre o exercício na aba Exercícios.",
                        actionLabel = if (list.hasFilters) "Limpar filtros" else null,
                        onAction = catalog::clearFilters,
                    )
                    else -> PickerList(
                        items = list.items,
                        catalog = catalog,
                        added = added,
                        adding = adding,
                        onAdd = onPick,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerList(
    items: List<Exercise>,
    catalog: ExerciseListViewModel,
    added: Map<String, Int>,
    adding: Set<String>,
    onAdd: (Exercise) -> Unit,
) {
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= listState.layoutInfo.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, items.size) {
        if (nearEnd) catalog.loadMore()
    }
    val options = catalog.state.collectAsStateWithLifecycle().value.options
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(items, key = Exercise::id) { exercise ->
            Box {
                ExerciseRow(exercise, options) { onAdd(exercise) }
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) {
                    when {
                        exercise.id in adding -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        exercise.id in added -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = "Adicionado",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            val count = added.getValue(exercise.id)
                            if (count > 1) Text("×$count", color = MaterialTheme.colorScheme.primary)
                        }
                        else -> Icon(painterResource(R.drawable.ic_add), contentDescription = "Adicionar")
                    }
                }
            }
            HorizontalDivider()
        }
    }
}
