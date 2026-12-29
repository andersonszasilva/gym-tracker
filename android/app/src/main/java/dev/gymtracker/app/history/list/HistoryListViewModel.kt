package dev.gymtracker.app.history.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.Option
import dev.gymtracker.app.history.HistoryRepository
import dev.gymtracker.app.history.SessionSummary
import dev.gymtracker.app.plan.PlanRepository
import dev.gymtracker.app.workout.SessionRepository
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryListUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val sessions: List<SessionSummary> = emptyList(),
    val totalElements: Long = 0,
    val loadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val endReached: Boolean = false,
    /** Ficha do filtro; nulo = todas. */
    val planId: String? = null,
    /** Fichas para o filtro (ativas e arquivadas). */
    val plans: List<Option> = emptyList(),
)

/** Treinos finalizados, mais recentes primeiro, com filtro por ficha (F4.1). */
@HiltViewModel
class HistoryListViewModel @Inject constructor(
    private val repository: HistoryRepository,
    private val plans: PlanRepository,
    sessions: SessionRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HistoryListUiState())
    val state: StateFlow<HistoryListUiState> = _state.asStateFlow()

    private var loadedPage = -1
    private var job: Job? = null

    init {
        reload()
        viewModelScope.launch { loadPlans() }
        // Treino finalizado ou série corrigida: a lista muda.
        viewModelScope.launch { sessions.changes.collect { reload(silent = true) } }
    }

    fun onPlanChange(planId: String?) {
        if (planId == _state.value.planId) return
        _state.update { it.copy(planId = planId) }
        reload()
    }

    fun reload(silent: Boolean = false) {
        job?.cancel()
        if (!silent) _state.update { it.copy(loading = true, error = null, loadMoreError = null) }
        job = viewModelScope.launch {
            repository.sessions(_state.value.planId, page = 0).fold(
                onSuccess = { page ->
                    loadedPage = 0
                    _state.update {
                        it.copy(
                            loading = false,
                            error = null,
                            sessions = page.content,
                            totalElements = page.totalElements,
                            endReached = page.isLast,
                            loadingMore = false,
                        )
                    }
                },
                onFailure = { error ->
                    if (!silent || _state.value.sessions.isEmpty()) {
                        _state.update { it.copy(loading = false, error = messageFor(error)) }
                    }
                },
            )
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || s.endReached || s.error != null || job?.isActive == true) return
        val next = loadedPage + 1
        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        job = viewModelScope.launch {
            repository.sessions(s.planId, next).fold(
                onSuccess = { page ->
                    loadedPage = next
                    _state.update { st ->
                        val known = st.sessions.map { it.id }.toSet()
                        st.copy(
                            loadingMore = false,
                            sessions = st.sessions + page.content.filter { it.id !in known },
                            endReached = page.isLast,
                        )
                    }
                },
                onFailure = { error -> _state.update { it.copy(loadingMore = false, loadMoreError = messageFor(error)) } },
            )
        }
    }

    private suspend fun loadPlans() {
        val active = plans.list(archived = false).getOrNull().orEmpty()
        val archived = plans.list(archived = true).getOrNull().orEmpty()
        _state.update {
            it.copy(plans = (active + archived).map { p -> Option(p.id, if (p.active) p.name else "${p.name} (arquivada)") })
        }
    }
}
