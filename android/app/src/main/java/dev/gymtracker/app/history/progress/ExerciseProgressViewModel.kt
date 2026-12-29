package dev.gymtracker.app.history.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.history.ExerciseHistoryPoint
import dev.gymtracker.app.history.ExerciseRecords
import dev.gymtracker.app.history.HistoryRepository
import dev.gymtracker.app.workout.SessionRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Períodos do gráfico. */
enum class ProgressPeriod(val label: String, val months: Long?) {
    THREE_MONTHS("3 meses", 3),
    SIX_MONTHS("6 meses", 6),
    YEAR("1 ano", 12),
    ALL("Tudo", null),
    ;

    fun from(today: LocalDate): LocalDate? = months?.let { today.minusMonths(it) }
}

data class ExerciseProgressUiState(
    val name: String = "",
    val period: ProgressPeriod = ProgressPeriod.YEAR,
    val loading: Boolean = true,
    val error: String? = null,
    /** Ordem cronológica (para o gráfico); a lista mostra do mais recente para o mais antigo. */
    val points: List<ExerciseHistoryPoint> = emptyList(),
    val records: ExerciseRecords? = null,
)

/** Histórico do exercício (F1.5 / F4.3) com gráfico de evolução e recordes (F4.6). */
@HiltViewModel
class ExerciseProgressViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: HistoryRepository,
    sessions: SessionRepository,
) : ViewModel() {

    /** Argumentos de [dev.gymtracker.app.core.navigation.ExerciseProgressRoute]. */
    private val exerciseId: String = checkNotNull(savedStateHandle["exerciseId"]) { "id do exercício ausente" }

    /** Substituível nos testes. */
    internal var today: () -> LocalDate = { LocalDate.now() }

    private val _state = MutableStateFlow(ExerciseProgressUiState(name = savedStateHandle["name"] ?: ""))
    val state: StateFlow<ExerciseProgressUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
        // Série corrigida num treino passado muda o histórico e os recordes.
        viewModelScope.launch { sessions.changes.collect { load(silent = true) } }
    }

    fun onPeriodChange(period: ProgressPeriod) {
        if (period == _state.value.period) return
        _state.update { it.copy(period = period) }
        retry()
    }

    fun retry() {
        viewModelScope.launch { load() }
    }

    private suspend fun load(silent: Boolean = false) {
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        val period = _state.value.period
        val history = repository.exerciseHistory(exerciseId, period.from(today()))
        val records = repository.records(exerciseId)
        _state.update { s ->
            if (s.period != period) return@update s // trocou de período no meio: vale a carga nova
            val error = history.exceptionOrNull() ?: records.exceptionOrNull()
            s.copy(
                loading = false,
                error = error?.let(::messageFor)?.takeIf { !silent || s.points.isEmpty() },
                points = history.getOrDefault(s.points),
                records = records.getOrDefault(s.records),
            )
        }
    }
}
