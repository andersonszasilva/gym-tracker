package dev.gymtracker.app.plan

import androidx.lifecycle.SavedStateHandle
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.Problem
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.FakeExerciseRepository
import dev.gymtracker.app.plan.FakePlanRepository.Companion.item
import dev.gymtracker.app.plan.FakePlanRepository.Companion.plan
import dev.gymtracker.app.plan.editor.PlanEditorViewModel
import dev.gymtracker.app.plan.list.PlanListViewModel
import dev.gymtracker.app.plan.picker.ExercisePickerViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModelsTest {

    private val dispatcher = StandardTestDispatcher()
    private val exercises = FakeExerciseRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    private fun editor(repo: FakePlanRepository, id: String = "p1") =
        PlanEditorViewModel(SavedStateHandle(mapOf("id" to id)), repo, exercises)

    // ---------- lista ----------

    @Test
    fun `lista ativas e alterna para arquivadas`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1)), plan("p2", "Velha", active = false)))
        val vm = PlanListViewModel(repo, exercises)
        advanceUntilIdle()
        assertEquals(listOf("A"), vm.state.value.plans.map { it.name })
        assertEquals(1, vm.state.value.plans.single().itemCount)

        vm.onArchivedChange(true)
        advanceUntilIdle()
        assertEquals(listOf("Velha"), vm.state.value.plans.map { it.name })
    }

    @Test
    fun `criar ficha valida, salva e pede para abrir o editor`() = test {
        val repo = FakePlanRepository()
        val vm = PlanListViewModel(repo, exercises)
        advanceUntilIdle()

        vm.startCreate()
        vm.submitCreate()
        assertEquals("Informe o nome.", vm.state.value.createForm?.nameError)

        vm.onCreateFormChange(" A ", "Peito")
        assertNull(vm.state.value.createForm?.nameError) // editar limpa o erro
        vm.submitCreate()
        advanceUntilIdle()

        assertNull(vm.state.value.createForm)
        assertEquals(repo.plans.single().id, vm.state.value.openPlanId)
        assertEquals(PlanInput("A", "Peito").name, repo.plans.single().name)
        assertEquals(listOf("A"), vm.state.value.plans.map { it.name }) // recarregou
        vm.onPlanOpened()
        assertNull(vm.state.value.openPlanId)
    }

    @Test
    fun `nome em uso fica no dialogo`() = test {
        val repo = FakePlanRepository()
        val vm = PlanListViewModel(repo, exercises)
        advanceUntilIdle()
        repo.failure = ApiError.Http(409, Problem(detail = "Já existe uma ficha ativa chamada 'A'", code = "plan-name-taken"))

        vm.startCreate()
        vm.onCreateFormChange("A", "")
        vm.submitCreate()
        advanceUntilIdle()

        assertEquals("Já existe uma ficha ativa chamada 'A'", vm.state.value.createForm?.nameError)
        assertNull(vm.state.value.openPlanId)
    }

    // ---------- editor ----------

    @Test
    fun `editor carrega a ficha e as opcoes`() = test {
        val vm = editor(FakePlanRepository(listOf(plan("p1", "A", item("i1", 1), item("i2", 2)))))
        advanceUntilIdle()

        assertEquals("A", vm.state.value.plan?.name)
        assertEquals(listOf("i1", "i2"), vm.state.value.items.map { it.id })
        assertEquals("Peito", vm.state.value.options?.muscleGroupLabel("PEITO"))
    }

    @Test
    fun `arrastar muda a ordem local e soltar salva uma vez`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1), item("i2", 2), item("i3", 3))))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.moveItem("i1", "i2")
        vm.moveItem("i1", "i3")
        assertEquals(listOf("i2", "i3", "i1"), vm.state.value.items.map { it.id })
        assertTrue(repo.reorders.isEmpty())

        vm.commitOrder()
        advanceUntilIdle()

        assertEquals(listOf(listOf("i2", "i3", "i1")), repo.reorders)
        assertEquals(listOf(1, 2, 3), vm.state.value.plan!!.items.map { it.position })
        assertEquals(listOf("i2", "i3", "i1"), vm.state.value.plan!!.items.map { it.id })
    }

    @Test
    fun `soltar sem mudar a ordem nao chama a API`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1), item("i2", 2))))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.moveItem("i1", "i2")
        vm.moveItem("i1", "i2") // volta ao lugar
        vm.commitOrder()
        advanceUntilIdle()

        assertTrue(repo.reorders.isEmpty())
    }

    @Test
    fun `falha ao salvar a ordem volta para a ordem do servidor`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1), item("i2", 2))))
        val vm = editor(repo)
        advanceUntilIdle()
        repo.reorderFailure = ApiError.Network(IOException())

        vm.moveItem("i2", "i1")
        vm.commitOrder()
        advanceUntilIdle()

        assertEquals(listOf("i1", "i2"), vm.state.value.items.map { it.id })
        assertTrue(vm.state.value.message!!.startsWith("Não foi possível salvar a ordem"))
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `editar item valida e salva os parametros`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1))))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.openItem("i1")
        vm.onItemFieldChange(ItemField.REPS_MIN, "15")
        vm.submitItem()
        assertEquals("Menor que o mínimo.", vm.state.value.itemForm?.errors?.get(ItemField.REPS_MAX))

        vm.onItemFieldChange(ItemField.REPS_MAX, "15")
        vm.onItemFieldChange(ItemField.SETS, "5")
        vm.onItemFieldChange(ItemField.NOTES, "  pausa  ")
        vm.submitItem()
        advanceUntilIdle()

        assertNull(vm.state.value.itemForm)
        val saved = repo.plans.single().items.single()
        assertEquals(5, saved.sets)
        assertEquals(15, saved.repsMin)
        assertEquals(15, saved.repsMax)
        assertEquals("pausa", saved.notes)
        assertEquals("5 × 15 · descanso 1:30", vm.state.value.items.single().prescription())
    }

    @Test
    fun `remover item pelo dialogo`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1), item("i2", 2))))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.openItem("i1")
        vm.removeItem()
        advanceUntilIdle()

        assertNull(vm.state.value.itemForm)
        assertEquals(listOf("i2"), vm.state.value.items.map { it.id })
        assertEquals(1, vm.state.value.items.single().position)
        assertEquals("Exercício ei1 removido da ficha", vm.state.value.message)
    }

    @Test
    fun `renomear ficha`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A")))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.startRename()
        assertEquals("A", vm.state.value.nameForm?.name)
        vm.onNameFormChange("A — Peito", "Peito e tríceps")
        vm.submitRename()
        advanceUntilIdle()

        assertNull(vm.state.value.nameForm)
        assertEquals("A — Peito", vm.state.value.plan?.name)
        assertEquals("Peito e tríceps", vm.state.value.plan?.description)
    }

    @Test
    fun `duplicar pede para abrir a copia`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A", item("i1", 1))))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.duplicate()
        advanceUntilIdle()

        val copy = repo.plans.last()
        assertEquals("A (cópia)", copy.name)
        assertEquals(copy.id, vm.state.value.openPlanId)
    }

    @Test
    fun `arquivar e restaurar`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A")))
        val vm = editor(repo)
        advanceUntilIdle()

        vm.archive()
        advanceUntilIdle()
        assertFalse(vm.state.value.plan!!.active)
        assertEquals("Ficha arquivada", vm.state.value.message)

        vm.dismissMessage()
        vm.restore()
        advanceUntilIdle()
        assertTrue(vm.state.value.plan!!.active)
        assertEquals("Ficha restaurada", vm.state.value.message)
    }

    @Test
    fun `falha numa acao vira mensagem`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A")))
        val vm = editor(repo)
        advanceUntilIdle()
        repo.failure = ApiError.Network(IOException())

        vm.duplicate()
        advanceUntilIdle()

        assertTrue(vm.state.value.message!!.startsWith("Sem conexão"))
        assertNull(vm.state.value.openPlanId)
        assertFalse(vm.state.value.busy)
    }

    // ---------- seletor de exercícios ----------

    @Test
    fun `seletor adiciona com valores padrao e conta repeticoes`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A")))
        val picker = ExercisePickerViewModel(SavedStateHandle(mapOf("planId" to "p1")), repo)
        val editorVm = editor(repo)
        advanceUntilIdle()
        val supino = Exercise("e1", "Supino", "PEITO", "BARRA")

        picker.add(supino)
        picker.add(supino) // ignorado: ainda adicionando
        advanceUntilIdle()
        picker.add(supino)
        advanceUntilIdle()

        assertEquals(2, repo.plans.single().items.size)
        assertEquals(mapOf("e1" to 2), picker.state.value.added)
        assertEquals("Supino adicionado à ficha", picker.state.value.message)
        val added = repo.plans.single().items.first()
        assertEquals(listOf(3, 8, 12, 90), listOf(added.sets, added.repsMin, added.repsMax, added.restSeconds))
        // O editor, aberto por baixo, recarrega sozinho
        assertEquals(2, editorVm.state.value.items.size)
    }

    @Test
    fun `seletor mostra a falha`() = test {
        val repo = FakePlanRepository(listOf(plan("p1", "A"))).apply {
            failure = ApiError.Http(409, Problem(detail = "O exercício 'Supino' está arquivado", code = "exercise-archived"))
        }
        val picker = ExercisePickerViewModel(SavedStateHandle(mapOf("planId" to "p1")), repo)

        picker.add(Exercise("e1", "Supino", "PEITO", "BARRA"))
        advanceUntilIdle()

        assertEquals("O exercício 'Supino' está arquivado", picker.state.value.message)
        assertTrue(picker.state.value.added.isEmpty())
        assertTrue(picker.state.value.adding.isEmpty())
    }
}
