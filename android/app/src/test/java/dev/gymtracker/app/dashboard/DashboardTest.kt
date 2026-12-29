package dev.gymtracker.app.dashboard

import dev.gymtracker.app.workout.FakeSessionRepository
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
import org.junit.Before
import org.junit.Test

private class FakeStatsRepository : StatsRepository {
    var failure: Throwable? = null
    val calls = mutableListOf<Triple<LocalDate, LocalDate, String>>()

    override suspend fun dashboard(from: LocalDate, to: LocalDate, granularity: String): Result<DashboardData> {
        calls += Triple(from, to, granularity)
        failure?.let { return Result.failure(it) }
        return Result.success(
            DashboardData(
                StatsSummary(from.toString(), to.toString(), sessions = 3, totalSessions = 10),
                PeriodSeries(granularity, from.toString(), to.toString()),
                emptyList(),
                emptyList(),
            ),
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardTest {

    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 29)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    private fun vm(repo: FakeStatsRepository, sessions: FakeSessionRepository = FakeSessionRepository()) =
        DashboardViewModel(repo, sessions).apply { today = { this@DashboardTest.today } }

    @Test
    fun `padrao sao 90 dias por semana e 1 ano agrupa por mes`() = test {
        val repo = FakeStatsRepository()
        val vm = vm(repo)
        advanceUntilIdle()
        // init roda antes de trocar o relógio no apply: vale a chamada seguinte
        vm.load()
        advanceUntilIdle()
        assertEquals(Triple(LocalDate.of(2026, 10, 1), today, "WEEK"), repo.calls.last())
        assertEquals(3, vm.state.value.data?.summary?.sessions)

        vm.onPeriodChange(DashboardPeriod.YEAR)
        advanceUntilIdle()
        assertEquals(Triple(LocalDate.of(2025, 12, 30), today, "MONTH"), repo.calls.last())
        assertEquals(DashboardPeriod.YEAR, vm.state.value.period)
    }

    @Test
    fun `falha mostra erro e treino finalizado recarrega`() = test {
        val repo = FakeStatsRepository().apply { failure = IOException("off") }
        val sessions = FakeSessionRepository()
        val vm = vm(repo, sessions)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)

        repo.failure = null
        sessions.changes.tryEmit(Unit)
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertNotNull(vm.state.value.data)
    }

    @Test
    fun `falha silenciosa mantem os dados`() = test {
        val repo = FakeStatsRepository()
        val sessions = FakeSessionRepository()
        val vm = vm(repo, sessions)
        advanceUntilIdle()
        repo.failure = IOException("off")
        sessions.changes.tryEmit(Unit)
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertNotNull(vm.state.value.data)
    }

    @Test
    fun `rotulos de periodo e eixo`() {
        assertEquals("sem. 01/06", periodLabel(PeriodPoint("2026-06-01"), weekly = true))
        assertEquals("jun/26", periodLabel(PeriodPoint("2026-06-01"), weekly = false))
        assertEquals("12,5 mil", compactKg(12_480.0))
        assertEquals("800", compactKg(800.0))
    }

    @Test
    fun `toque escolhe a coluna`() {
        assertEquals(0, indexAt(10f, 36f, 136f, 4)) // antes do eixo: primeira
        assertEquals(1, indexAt(70f, 36f, 136f, 4)) // colunas de 25px a partir de 36: 61–86
        assertEquals(3, indexAt(500f, 36f, 136f, 4))
    }

    @Test
    fun `evolucao vira pontos do grafico no mesmo dia`() {
        val progression = ExerciseProgression(
            StatsExerciseRef("e1", "Supino", "PEITO", "BARRA"),
            1,
            listOf(ProgressionPoint("2026-06-07", "s1", 62.5, 79.17)),
        )
        val point = progression.asHistoryPoints().single()
        assertEquals(62.5, point.maxWeightKg!!, 0.0)
        assertEquals(LocalDate.of(2026, 6, 7),
            java.time.Instant.parse(point.finishedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
    }
}
