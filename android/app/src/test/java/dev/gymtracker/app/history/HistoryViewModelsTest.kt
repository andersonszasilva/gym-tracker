package dev.gymtracker.app.history

import androidx.lifecycle.SavedStateHandle
import dev.gymtracker.app.history.FakeHistoryRepository.Companion.summary
import dev.gymtracker.app.history.detail.SessionHistoryViewModel
import dev.gymtracker.app.history.list.HistoryListViewModel
import dev.gymtracker.app.history.progress.ExerciseProgressViewModel
import dev.gymtracker.app.history.progress.ProgressPeriod
import dev.gymtracker.app.plan.FakePlanRepository
import dev.gymtracker.app.plan.FakePlanRepository.Companion.plan
import dev.gymtracker.app.workout.FakeSessionRepository
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.entry
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.exerciseRef
import dev.gymtracker.app.workout.SetDraft
import dev.gymtracker.app.workout.SetEntry
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelsTest {

    private val dispatcher = StandardTestDispatcher()
    private val plans = FakePlanRepository(listOf(plan("p1", "A"), plan("p2", "Velha", active = false)))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    // ---------- lista ----------

    @Test
    fun `lista pagina e filtra por ficha`() = test {
        val history = FakeHistoryRepository(sessions = (0 until 45).map { summary(it, if (it % 3 == 0) "p2" else "p1") })
        val vm = HistoryListViewModel(history, plans, FakeSessionRepository())
        advanceUntilIdle()
        assertEquals(20, vm.state.value.sessions.size)
        assertEquals(45L, vm.state.value.totalElements)
        assertEquals(listOf("A", "Velha (arquivada)"), vm.state.value.plans.map { it.label })

        vm.loadMore()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(45, vm.state.value.sessions.size)
        assertTrue(vm.state.value.endReached)

        vm.onPlanChange("p2")
        advanceUntilIdle()
        assertEquals(15, vm.state.value.sessions.size)
        assertEquals("p2" to 0, history.sessionQueries.last())
    }

    @Test
    fun `falha mostra erro e treino finalizado recarrega a lista`() = test {
        val history = FakeHistoryRepository().apply { failure = IOException("off") }
        val sessions = FakeSessionRepository()
        val vm = HistoryListViewModel(history, plans, sessions)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)

        history.failure = null
        history.sessions = listOf(summary(1))
        sessions.changes.tryEmit(Unit)
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.sessions.size)
    }

    // ---------- detalhe ----------

    private val bench = exerciseRef("bench", "Supino")

    private fun pastSession() = FakeSessionRepository().apply {
        past += FakeSessionRepository.session("old", entry("x1", 1, bench, sets = listOf(SetEntry("a", 1, 80.0, 8))))
            .copy(status = "FINISHED", finishedAt = "2026-12-28T22:00:00Z", durationSeconds = 3600)
    }

    @Test
    fun `detalhe traz o treino e a comparacao`() = test {
        val history = FakeHistoryRepository(comparison = SessionComparison("old", previousSessionId = "older", volumeDeltaKg = 40.0))
        val vm = SessionHistoryViewModel(SavedStateHandle(mapOf("id" to "old")), pastSession(), history)
        advanceUntilIdle()
        assertEquals("old", vm.state.value.session?.id)
        assertEquals(40.0, vm.state.value.comparison?.volumeDeltaKg)
    }

    @Test
    fun `corrigir serie de treino passado atualiza a comparacao`() = test {
        val sessions = pastSession()
        val history = FakeHistoryRepository()
        val vm = SessionHistoryViewModel(SavedStateHandle(mapOf("id" to "old")), sessions, history)
        advanceUntilIdle()

        vm.openSet("x1", "a")
        vm.onSetFormChange(SetDraft("82,5", "8"))
        vm.submitSet()
        advanceUntilIdle()

        assertNull(vm.state.value.setForm)
        assertEquals(82.5, sessions.past.single().exercises.single().sets.single().weightKg, 0.0)
        assertEquals("Série 1 corrigida", vm.state.value.message)
        assertEquals(2, history.comparisonCalls)
    }

    @Test
    fun `treino inexistente mostra erro`() = test {
        val vm = SessionHistoryViewModel(SavedStateHandle(mapOf("id" to "nada")), FakeSessionRepository(), FakeHistoryRepository())
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)
    }

    // ---------- evolução ----------

    private fun progress(history: FakeHistoryRepository, sessions: FakeSessionRepository = FakeSessionRepository()) =
        ExerciseProgressViewModel(SavedStateHandle(mapOf("exerciseId" to "e1", "name" to "Supino")), history, sessions)
            .apply { today = { LocalDate.of(2026, 12, 29) } }

    @Test
    fun `evolucao carrega um ano por padrao e troca de periodo`() = test {
        val history = FakeHistoryRepository(
            points = listOf(ExerciseHistoryPoint("s1", "A", "2026-12-28T21:00:00Z", 80.0, 101.33, 1840.0, 23)),
            records = ExerciseRecords("e1", maxWeight = RecordMark(80.0, 80.0, 8, "s1", "2026-12-28T21:00:00Z")),
        )
        val vm = progress(history)
        advanceUntilIdle()
        assertEquals("Supino", vm.state.value.name)
        assertEquals(1, vm.state.value.points.size)
        assertEquals(80.0, vm.state.value.records?.maxWeight?.value)

        vm.onPeriodChange(ProgressPeriod.THREE_MONTHS)
        advanceUntilIdle()
        vm.onPeriodChange(ProgressPeriod.ALL)
        advanceUntilIdle()
        assertEquals(listOf(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 9, 29), null), history.historyFroms.take(3))
        assertEquals(ProgressPeriod.ALL, vm.state.value.period)
    }

    @Test
    fun `falha na evolucao mostra erro e tenta de novo`() = test {
        val history = FakeHistoryRepository().apply { failure = IOException("off") }
        val vm = progress(history)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        history.failure = null
        vm.retry()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
    }
}
