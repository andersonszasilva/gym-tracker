package dev.gymtracker.app.workout

import androidx.lifecycle.SavedStateHandle
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.Problem
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.plan.FakePlanRepository
import dev.gymtracker.app.plan.FakePlanRepository.Companion.item
import dev.gymtracker.app.plan.FakePlanRepository.Companion.plan
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.entry
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.exerciseRef
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.session
import dev.gymtracker.app.workout.picker.SessionPickerViewModel
import java.io.IOException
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val timer = FakeRestTimer()
    private val plans = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1)), plan("p2", "Velha", active = false)))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    private fun TestScope.vm(repo: FakeSessionRepository) = WorkoutViewModel(repo, plans, timer).also { advanceUntilIdle() }

    private val bench = exerciseRef("bench", "Supino")

    private fun withBench(sets: List<SetEntry> = emptyList(), previous: Previous? = null) =
        FakeSessionRepository(session("s", entry("x1", 1, bench, sets = sets, previous = previous, rest = 120)))

    @Test
    fun `sem treino mostra fichas ativas para iniciar`() = test {
        val vm = vm(FakeSessionRepository())
        assertFalse(vm.state.value.loading)
        assertNull(vm.state.value.session)
        assertEquals(listOf("A"), vm.state.value.plans.map { it.name })
    }

    @Test
    fun `falha ao carregar mostra erro e tenta de novo`() = test {
        val repo = FakeSessionRepository().apply { failure = IOException("off") }
        val vm = vm(repo)
        assertNotNull(vm.state.value.error)

        repo.failure = null
        vm.load()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
    }

    @Test
    fun `inicia treino da ficha ou livre`() = test {
        val repo = FakeSessionRepository()
        val vm = vm(repo)
        vm.start("p1")
        advanceUntilIdle()
        assertEquals("p1", vm.state.value.session?.planId)
    }

    @Test
    fun `iniciar com treino ja aberto em outro lugar abre o existente`() = test {
        val repo = FakeSessionRepository()
        val vm = vm(repo)
        repo.session = session("outro")
        repo.startFailure = ApiError.Http(409, Problem(code = "session-in-progress", detail = "Já existe"))
        vm.start(null)
        advanceUntilIdle()
        assertEquals("outro", vm.state.value.session?.id)
        assertEquals("Já existe um treino em andamento", vm.state.value.message)
    }

    @Test
    fun `registra serie sugerida com um toque e inicia o descanso`() = test {
        val repo = withBench(previous = Previous("old", "2026-12-22T10:00:00Z", listOf(PreviousSet(1, 80.0, 8))))
        val vm = vm(repo)
        val entry = vm.state.value.session!!.exercises.single()
        assertEquals(SetDraft("80", "8"), vm.state.value.draftFor(entry))

        vm.addSet("x1")
        advanceUntilIdle()

        assertEquals(listOf(SetInput(80.0, 8, false)), repo.addedSets)
        assertEquals(1, vm.state.value.session!!.exercises.single().sets.size)
        assertEquals(120, timer.state.value?.totalSeconds)
        assertEquals("Supino", timer.state.value?.label)
    }

    @Test
    fun `valores digitados valem para a serie e depois a sugestao volta`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.onDraftChange("x1", SetDraft("82,5", "6", warmup = true))
        vm.addSet("x1")
        advanceUntilIdle()

        assertEquals(SetInput(82.5, 6, true), repo.addedSets.single())
        val entry = vm.state.value.session!!.exercises.single()
        assertEquals(SetDraft("82,5", "6"), vm.state.value.draftFor(entry)) // repete a última, sem aquecimento
    }

    @Test
    fun `serie invalida nao chama a API`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.addSet("x1") // sem sugestão: campos vazios
        advanceUntilIdle()
        assertTrue(repo.addedSets.isEmpty())
        assertEquals("Informe a carga", vm.state.value.drafts["x1"]?.weightError)

        vm.onDraftChange("x1", SetDraft("80", ""))
        assertNull(vm.state.value.drafts["x1"]?.weightError) // editar limpa o erro
    }

    @Test
    fun `recorde vira aviso`() = test {
        val repo = withBench().apply { records["bench"] = listOf("MAX_WEIGHT") }
        val vm = vm(repo)
        vm.onDraftChange("x1", SetDraft("100", "5"))
        vm.addSet("x1")
        advanceUntilIdle()
        assertEquals("Novo recorde em Supino: maior carga!", vm.state.value.message)
    }

    @Test
    fun `descanso zero nao inicia timer`() = test {
        val repo = FakeSessionRepository(session("s", entry("x1", 1, bench, rest = 0)))
        val vm = vm(repo)
        vm.onDraftChange("x1", SetDraft("80", "8"))
        vm.addSet("x1")
        advanceUntilIdle()
        assertNull(timer.state.value)
    }

    @Test
    fun `ajusta e pula o descanso`() = test {
        val vm = vm(withBench())
        timer.start(90, "Supino")
        vm.addRest(30)
        assertEquals(120, timer.state.value?.totalSeconds)
        vm.skipRest()
        assertNull(timer.state.value)
    }

    @Test
    fun `edita e remove serie pelo dialogo`() = test {
        val repo = withBench(sets = listOf(SetEntry("a", 1, 80.0, 8), SetEntry("b", 2, 80.0, 7)))
        val vm = vm(repo)

        vm.openSet("x1", "b")
        assertEquals(SetDraft("80", "7"), vm.state.value.setForm?.draft)
        vm.onSetFormChange(SetDraft("80", "8"))
        vm.submitSet()
        advanceUntilIdle()
        assertNull(vm.state.value.setForm)
        assertEquals(8, repo.session!!.exercises.single().sets[1].reps)

        vm.openSet("x1", "a")
        vm.removeSet()
        advanceUntilIdle()
        assertEquals(listOf(1), repo.session!!.exercises.single().sets.map { it.setNumber })
        assertEquals("Série 1 removida", vm.state.value.message)
    }

    @Test
    fun `descanso e anotacao do exercicio`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.openEntry("x1")
        vm.onEntryFormChange("700", "banco no 3")
        vm.submitEntry()
        assertEquals("Entre 0 e 600 segundos", vm.state.value.entryForm?.restError)

        vm.onEntryFormChange("60", "banco no 3")
        vm.submitEntry()
        advanceUntilIdle()
        assertNull(vm.state.value.entryForm)
        assertEquals(UpdateEntryInput(restSeconds = 60, notes = "banco no 3"), repo.updates.single())
        assertEquals(60, vm.state.value.session!!.exercises.single().restSeconds)
    }

    @Test
    fun `remover exercicio pede confirmacao`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.openEntry("x1")
        vm.askRemoveEntry()
        assertEquals(WorkoutConfirm.RemoveEntry("x1", "Supino"), vm.state.value.confirm)
        assertNull(vm.state.value.entryForm)

        vm.confirm()
        advanceUntilIdle()
        assertTrue(vm.state.value.session!!.exercises.isEmpty())
        assertNull(vm.state.value.confirm)
    }

    @Test
    fun `finalizar mostra resumo e para o descanso`() = test {
        val repo = withBench(sets = listOf(SetEntry("a", 1, 80.0, 8)))
        val vm = vm(repo)
        timer.start(90, "Supino")

        vm.askFinish()
        vm.confirm()
        advanceUntilIdle()

        assertNull(vm.state.value.session)
        assertEquals("FINISHED", vm.state.value.finished?.status)
        assertNull(timer.state.value)

        vm.dismissFinished()
        assertNull(vm.state.value.finished)
    }

    @Test
    fun `cancelar descarta o treino`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.askCancel()
        vm.confirm()
        advanceUntilIdle()
        assertNull(vm.state.value.session)
        assertNull(repo.session)
        assertEquals("Treino cancelado", vm.state.value.message)
    }

    @Test
    fun `falha ao finalizar mantem o treino e avisa`() = test {
        val repo = withBench()
        val vm = vm(repo)
        repo.failure = ApiError.Http(409, Problem(code = "session-empty", detail = "Registre ao menos uma série"))
        vm.askFinish()
        vm.confirm()
        advanceUntilIdle()
        assertNotNull(vm.state.value.session)
        assertEquals("Registre ao menos uma série", vm.state.value.message)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `anotacao do treino`() = test {
        val repo = withBench()
        val vm = vm(repo)
        vm.openNotes()
        vm.onNotesChange("  dormi mal ")
        vm.submitNotes()
        advanceUntilIdle()
        assertNull(vm.state.value.notesForm)
        assertEquals("dormi mal", vm.state.value.session?.notes)
    }

    @Test
    fun `exercicio adicionado pelo seletor aparece no treino`() = test {
        val repo = withBench()
        val vm = vm(repo)
        val picker = SessionPickerViewModel(SavedStateHandle(mapOf("sessionId" to "s")), repo)
        picker.pick(Exercise(id = "row", name = "Remada", muscleGroup = "COSTAS", equipment = "BARRA"))
        advanceUntilIdle()

        assertEquals(1, picker.state.value.added["row"])
        assertFalse(picker.state.value.done)
        assertEquals(listOf("bench", "row"), vm.state.value.session!!.exercises.map { it.exercise.id })
    }

    @Test
    fun `trocar exercicio escolhe um e fecha`() = test {
        val repo = withBench()
        val picker = SessionPickerViewModel(SavedStateHandle(mapOf("sessionId" to "s", "entryId" to "x1")), repo)
        assertTrue(picker.state.value.replacing)
        picker.pick(Exercise(id = "incline", name = "Supino inclinado", muscleGroup = "PEITO", equipment = "BARRA"))
        advanceUntilIdle()

        assertTrue(picker.state.value.done)
        assertEquals("incline", repo.session!!.exercises.single().exercise.id)
        assertEquals(UpdateEntryInput(exerciseId = "incline"), repo.updates.single())
    }

    @Test
    fun `retoma treino em andamento ao abrir o app`() = test {
        val resume = ResumeWorkoutViewModel(withBench())
        advanceUntilIdle()
        assertTrue(resume.resume.value)
        resume.onResumed()
        assertFalse(resume.resume.value)

        val none = ResumeWorkoutViewModel(FakeSessionRepository())
        advanceUntilIdle()
        assertFalse(none.resume.value)
    }
}
