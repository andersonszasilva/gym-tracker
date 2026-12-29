package dev.gymtracker.app.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.workout.SessionRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Seletor de período; até 6 meses agrupa por semana, 1 ano por mês. */
enum class DashboardPeriod(val label: String, val days: Long, val granularity: String) {
    DAYS_30("30 dias", 30, "WEEK"),
    DAYS_90("90 dias", 90, "WEEK"),
    MONTHS_6("6 meses", 182, "WEEK"),
    YEAR("1 ano", 365, "MONTH"),
    ;

    fun from(today: LocalDate): LocalDate = today.minusDays(days - 1)
}

data class DashboardUiState(
    val period: DashboardPeriod = DashboardPeriod.DAYS_90,
    val loading: Boolean = true,
    val error: String? = null,
    val data: DashboardData? = null,
)

/** Dashboard (F5): totais, frequência, volume, evolução de cargas e grupos musculares. */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: StatsRepository,
    sessions: SessionRepository,
) : ViewModel() {

    /** Substituível nos testes. */
    internal var today: () -> LocalDate = { LocalDate.now() }

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
        // Treino finalizado ou corrigido muda os números.
        viewModelScope.launch { sessions.changes.collect { load(silent = true) } }
    }

    fun onPeriodChange(period: DashboardPeriod) {
        if (period == _state.value.period) return
        _state.update { it.copy(period = period) }
        load()
    }

    fun load(silent: Boolean = false) {
        job?.cancel()
        val period = _state.value.period
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            val end = today()
            repository.dashboard(period.from(end), end, period.granularity).fold(
                onSuccess = { data -> _state.update { it.copy(loading = false, error = null, data = data) } },
                onFailure = { error ->
                    _state.update {
                        if (silent && it.data != null) it.copy(loading = false)
                        else it.copy(loading = false, error = messageFor(error))
                    }
                },
            )
        }
    }
}
