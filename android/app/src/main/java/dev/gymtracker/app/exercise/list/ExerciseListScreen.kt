package dev.gymtracker.app.exercise.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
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
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.Option
import dev.gymtracker.app.exercise.components.ArchivedBadge

@Composable
fun ExerciseListScreen(
    onOpenExercise: (id: String) -> Unit,
    onCreateExercise: () -> Unit,
    onOpenStatus: () -> Unit,
    viewModel: ExerciseListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ExerciseListContent(
        state = state,
        actions = ExerciseListActions(
            onSearchTextChange = viewModel::onSearchTextChange,
            onMuscleGroupChange = viewModel::onMuscleGroupChange,
            onEquipmentChange = viewModel::onEquipmentChange,
            onArchivedChange = viewModel::onArchivedChange,
            onClearFilters = viewModel::clearFilters,
            onRetry = viewModel::reload,
            onLoadMore = viewModel::loadMore,
            onOpenExercise = onOpenExercise,
            onCreateExercise = onCreateExercise,
            onOpenStatus = onOpenStatus,
        ),
    )
}

class ExerciseListActions(
    val onSearchTextChange: (String) -> Unit = {},
    val onMuscleGroupChange: (String?) -> Unit = {},
    val onEquipmentChange: (String?) -> Unit = {},
    val onArchivedChange: (Boolean) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenExercise: (String) -> Unit = {},
    val onCreateExercise: () -> Unit = {},
    val onOpenStatus: () -> Unit = {},
)

@Composable
private fun ExerciseListContent(state: ExerciseListUiState, actions: ExerciseListActions) {
    ScreenScaffold(
        title = "Exercícios",
        actions = {
            IconButton(onClick = actions.onOpenStatus) {
                Icon(painterResource(R.drawable.ic_cloud), contentDescription = "Status da conexão")
            }
        },
        floatingActionButton = {
            if (!state.archived) {
                ExtendedFloatingActionButton(
                    onClick = actions.onCreateExercise,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text("Novo") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(state.searchText, actions.onSearchTextChange)
            FilterRow(state, actions)
            Box(Modifier.fillMaxSize()) {
                when {
                    state.loading && state.items.isEmpty() -> LoadingState()
                    state.error != null -> ErrorState(state.error, actions.onRetry)
                    state.items.isEmpty() -> EmptyList(state, actions.onClearFilters)
                    else -> ExerciseList(state, actions)
                }
                if (state.loading && state.items.isNotEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }
}

@Composable
internal fun SearchField(text: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        placeholder = { Text("Buscar por nome") },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            if (text.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "Limpar busca")
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

@Composable
private fun FilterRow(state: ExerciseListUiState, actions: ExerciseListActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val options = state.options
        OptionFilterChip(
            allLabel = "Grupo muscular",
            selected = state.muscleGroup,
            options = options?.muscleGroups.orEmpty(),
            onSelect = actions.onMuscleGroupChange,
        )
        OptionFilterChip(
            allLabel = "Equipamento",
            selected = state.equipment,
            options = options?.equipment.orEmpty(),
            onSelect = actions.onEquipmentChange,
        )
        FilterChip(
            selected = state.archived,
            onClick = { actions.onArchivedChange(!state.archived) },
            label = { Text("Arquivados") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_archive), contentDescription = null) },
        )
    }
}

/** Chip que abre um menu com "Todos" + as opções; mostra o rótulo da opção escolhida. */
@Composable
internal fun OptionFilterChip(
    allLabel: String,
    selected: String?,
    options: List<Option>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { expanded = true },
            enabled = options.isNotEmpty(),
            label = { Text(options.find { it.code == selected }?.label ?: allLabel) },
            trailingIcon = { Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Todos") },
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelect(option.code)
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyList(state: ExerciseListUiState, onClearFilters: () -> Unit) {
    when {
        state.hasFilters -> EmptyState(
            title = "Nenhum exercício encontrado",
            message = "Nada corresponde à busca e aos filtros escolhidos.",
            actionLabel = "Limpar filtros",
            onAction = onClearFilters,
        )
        state.archived -> EmptyState(
            title = "Nenhum exercício arquivado",
            message = "Exercícios arquivados aparecem aqui e podem ser restaurados.",
        )
        else -> EmptyState(
            title = "Catálogo vazio",
            message = "Toque em \"Novo\" para cadastrar o primeiro exercício.",
        )
    }
}

@Composable
private fun ExerciseList(state: ExerciseListUiState, actions: ExerciseListActions) {
    val listState = rememberLazyListState()
    // Volta ao topo quando os critérios mudam
    LaunchedEffect(state.searchText.trim(), state.muscleGroup, state.equipment, state.archived) {
        listState.scrollToItem(0)
    }
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= listState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, state.items.size) {
        if (nearEnd) actions.onLoadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp), // espaço para o botão "Novo"
    ) {
        items(state.items, key = Exercise::id) { exercise ->
            ExerciseRow(exercise, state.options) { actions.onOpenExercise(exercise.id) }
            HorizontalDivider()
        }
        item(key = "footer") {
            ListFooter(state, actions.onLoadMore)
        }
    }
}

@Composable
internal fun ExerciseRow(exercise: Exercise, options: ExerciseOptions?, onClick: () -> Unit) {
    val muscle = options?.muscleGroupLabel(exercise.muscleGroup) ?: exercise.muscleGroup
    val equipment = options?.equipmentLabel(exercise.equipment) ?: exercise.equipment
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(exercise.name) },
        supportingContent = { Text("$muscle · $equipment") },
        trailingContent = if (exercise.active) null else ({ ArchivedBadge() }),
    )
}

@Composable
private fun ListFooter(state: ExerciseListUiState, onLoadMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            state.loadingMore -> CircularProgressIndicator()
            state.loadMoreError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    state.loadMoreError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onLoadMore) { Text("Tentar novamente") }
            }
            state.endReached -> Text(
                if (state.items.size == 1) "1 exercício" else "${state.items.size} exercícios",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val LOAD_MORE_THRESHOLD = 5

private val previewOptions = ExerciseOptions(
    muscleGroups = listOf(Option("PEITO", "Peito"), Option("COSTAS", "Costas")),
    equipment = listOf(Option("BARRA", "Barra"), Option("HALTER", "Halter")),
)

@Preview(showBackground = true)
@Composable
private fun ExerciseListPreview() {
    GymTrackerTheme(dynamicColor = false) {
        ExerciseListContent(
            state = ExerciseListUiState(
                loading = false,
                endReached = true,
                options = previewOptions,
                muscleGroup = "PEITO",
                items = listOf(
                    Exercise("1", "Supino reto", "PEITO", "BARRA"),
                    Exercise("2", "Crucifixo", "PEITO", "HALTER", active = false),
                ),
            ),
            actions = ExerciseListActions(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ExerciseListErrorPreview() {
    GymTrackerTheme(dynamicColor = false) {
        ExerciseListContent(
            state = ExerciseListUiState(loading = false, error = "Sem conexão com o servidor."),
            actions = ExerciseListActions(),
        )
    }
}
