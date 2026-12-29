package dev.gymtracker.app.history.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import dev.gymtracker.app.exercise.list.OptionFilterChip
import dev.gymtracker.app.history.SessionSummary
import dev.gymtracker.app.workout.formatLongDate
import dev.gymtracker.app.workout.summaryLine

@Composable
fun HistoryListScreen(
    onOpenSession: (id: String) -> Unit,
    onOpenStatus: () -> Unit,
    viewModel: HistoryListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryListContent(
        state = state,
        onOpenSession = onOpenSession,
        onOpenStatus = onOpenStatus,
        onPlanChange = viewModel::onPlanChange,
        onRetry = { viewModel.reload() },
        onLoadMore = viewModel::loadMore,
    )
}

@Composable
private fun HistoryListContent(
    state: HistoryListUiState,
    onOpenSession: (String) -> Unit,
    onOpenStatus: () -> Unit,
    onPlanChange: (String?) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    ScreenScaffold(
        title = "Histórico",
        actions = {
            IconButton(onClick = onOpenStatus) {
                Icon(painterResource(R.drawable.ic_cloud), contentDescription = "Status da conexão")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OptionFilterChip(
                    allLabel = "Todas as fichas",
                    selected = state.planId,
                    options = state.plans,
                    onSelect = onPlanChange,
                )
                if (!state.loading && state.error == null) {
                    Text(
                        if (state.totalElements == 1L) "1 treino" else "${state.totalElements} treinos",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    state.loading && state.sessions.isEmpty() -> LoadingState()
                    state.error != null -> ErrorState(state.error, onRetry)
                    state.sessions.isEmpty() && state.planId != null -> EmptyState(
                        title = "Nenhum treino com essa ficha",
                        message = "Escolha outra ficha ou veja todas.",
                        actionLabel = "Ver todas",
                        onAction = { onPlanChange(null) },
                    )
                    state.sessions.isEmpty() -> EmptyState(
                        title = "Nenhum treino finalizado",
                        message = "Os treinos aparecem aqui depois de finalizados na aba Treino.",
                    )
                    else -> SessionList(state, onOpenSession, onLoadMore)
                }
                if (state.loading && state.sessions.isNotEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }
}

@Composable
private fun SessionList(state: HistoryListUiState, onOpenSession: (String) -> Unit, onLoadMore: () -> Unit) {
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= listState.layoutInfo.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, state.sessions.size) { if (nearEnd) onLoadMore() }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(state.sessions, key = SessionSummary::id) { session ->
            SessionRow(session) { onOpenSession(session.id) }
            HorizontalDivider()
        }
        item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                when {
                    state.loadingMore -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    state.loadMoreError != null -> TextButton(onClick = onLoadMore) { Text("Erro ao carregar. Tentar de novo") }
                }
            }
        }
    }
}

@Composable
private fun SessionRow(session: SessionSummary, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        overlineContent = { Text(formatLongDate(session.startedAt)) },
        headlineContent = { Text(session.title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Column {
                Text(summaryLine(session.durationSeconds ?: 0, session.setCount, session.volumeKg))
                val count = if (session.exerciseCount == 1) "1 exercício" else "${session.exerciseCount} exercícios"
                Text(
                    count,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun HistoryListPreview() {
    GymTrackerTheme(dynamicColor = false) {
        HistoryListContent(
            state = HistoryListUiState(
                loading = false,
                totalElements = 2,
                sessions = listOf(
                    SessionSummary("1", "p1", "A", "FINISHED", "2026-12-28T21:00:00Z", durationSeconds = 3725,
                        exerciseCount = 5, setCount = 18, volumeKg = 5400.0),
                    SessionSummary("2", null, "Treino livre", "FINISHED", "2026-12-24T21:00:00Z", durationSeconds = 1800,
                        exerciseCount = 2, setCount = 6, volumeKg = 1200.0),
                ),
            ),
            onOpenSession = {}, onOpenStatus = {}, onPlanChange = {}, onRetry = {}, onLoadMore = {},
        )
    }
}
