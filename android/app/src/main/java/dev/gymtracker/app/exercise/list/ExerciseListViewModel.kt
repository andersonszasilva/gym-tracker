package dev.gymtracker.app.exercise.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.ActiveFilter
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.ExerciseQuery
import dev.gymtracker.app.exercise.ExerciseRepository
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseListUiState(
    val searchText: String = "",
    val muscleGroup: String? = null,
    val equipment: String? = null,
    val archived: Boolean = false,
    val options: ExerciseOptions? = null,
    val items: List<Exercise> = emptyList(),
    /** Carregando a primeira página (troca de filtro, recarga ou tentativa). */
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    /** Falha na primeira página: a tela inteira mostra o erro. */
    val error: String? = null,
    /** Falha ao carregar mais: só o rodapé mostra o erro. */
    val loadMoreError: String? = null,
) {
    val hasFilters: Boolean get() = searchText.isNotBlank() || muscleGroup != null || equipment != null
}

/** Lista do catálogo com busca, filtros e paginação incremental (F1.3). */
@OptIn(FlowPreview::class)
@HiltViewModel
class ExerciseListViewModel @Inject constructor(
    private val repository: ExerciseRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ExerciseListUiState())
    val state: StateFlow<ExerciseListUiState> = _state.asStateFlow()

    private val searchText = MutableStateFlow("")
    private val filters = MutableStateFlow(ExerciseQuery())
    private val reloads = MutableStateFlow(0)

    private var currentQuery = ExerciseQuery()
    private var loadedPage = -1
    private var loadMoreJob: Job? = null

    init {
        viewModelScope.launch { repository.changes.collect { reload() } }
        viewModelScope.launch {
            val debouncedText = searchText
                .debounce(SEARCH_DEBOUNCE_MS)
                .map { it.trim() }
                .distinctUntilChanged()
            combine(debouncedText, filters, reloads) { text, query, _ ->
                query.copy(text = text.ifEmpty { null })
            }.collectLatest(::loadFirstPage)
        }
    }

    fun onSearchTextChange(text: String) {
        _state.update { it.copy(searchText = text) }
        searchText.value = text
    }

    fun onMuscleGroupChange(code: String?) {
        _state.update { it.copy(muscleGroup = code) }
        filters.update { it.copy(muscleGroup = code) }
    }

    fun onEquipmentChange(code: String?) {
        _state.update { it.copy(equipment = code) }
        filters.update { it.copy(equipment = code) }
    }

    fun onArchivedChange(archived: Boolean) {
        _state.update { it.copy(archived = archived) }
        filters.update { it.copy(active = if (archived) ActiveFilter.ARCHIVED else ActiveFilter.ACTIVE) }
    }

    fun clearFilters() {
        onSearchTextChange("")
        _state.update { it.copy(muscleGroup = null, equipment = null) }
        filters.update { it.copy(muscleGroup = null, equipment = null) }
    }

    /** Recarrega a partir da primeira página (botão "tentar novamente" e após alterações). */
    fun reload() {
        reloads.update { it + 1 }
    }

    /** Chamado quando a lista chega perto do fim. */
    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || s.endReached || s.error != null || loadMoreJob?.isActive == true) return
        val query = currentQuery
        val page = loadedPage + 1
        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        loadMoreJob = viewModelScope.launch {
            repository.list(query, page).fold(
                onSuccess = { result ->
                    loadedPage = page
                    _state.update {
                        it.copy(
                            items = (it.items + result.content).distinctBy(Exercise::id),
                            endReached = result.isLast,
                            loadingMore = false,
                        )
                    }
                },
                onFailure = { error ->
                    _state.update { it.copy(loadingMore = false, loadMoreError = messageFor(error)) }
                },
            )
        }
    }

    private suspend fun loadFirstPage(query: ExerciseQuery) {
        loadMoreJob?.cancel()
        currentQuery = query
        _state.update { it.copy(loading = true, loadingMore = false, error = null, loadMoreError = null) }
        if (_state.value.options == null) {
            // Sem as opções a lista ainda funciona (mostra os códigos); tenta de novo na próxima carga.
            repository.options().onSuccess { options -> _state.update { it.copy(options = options) } }
        }
        repository.list(query, page = 0).fold(
            onSuccess = { result ->
                loadedPage = 0
                _state.update {
                    it.copy(items = result.content, endReached = result.isLast, loading = false)
                }
            },
            onFailure = { error ->
                _state.update { it.copy(items = emptyList(), loading = false, error = messageFor(error)) }
            },
        )
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
