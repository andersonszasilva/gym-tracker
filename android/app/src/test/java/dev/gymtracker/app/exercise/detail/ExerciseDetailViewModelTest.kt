package dev.gymtracker.app.exercise.detail

import androidx.lifecycle.SavedStateHandle
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.Problem
import dev.gymtracker.app.exercise.ExerciseInput
import dev.gymtracker.app.exercise.FakeExerciseRepository
import dev.gymtracker.app.exercise.FakeExerciseRepository.Companion.exercise
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class ExerciseDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeExerciseRepository(listOf(exercise("1", "Supino")))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(id: String = "1") = ExerciseDetailViewModel(SavedStateHandle(mapOf("id" to id)), repo)

    @Test
    fun `carrega o exercicio e as opcoes`() = runTest(dispatcher) {
        val vm = viewModel()
        assertTrue(vm.state.value.loading)

        advanceUntilIdle()

        assertFalse(vm.state.value.loading)
        assertEquals("Supino", vm.state.value.exercise?.name)
        assertEquals("Barra", vm.state.value.options?.equipmentLabel("BARRA"))
    }

    @Test
    fun `nao encontrado mostra erro e tentar de novo recupera`() = runTest(dispatcher) {
        repo.getFailure = ApiError.Http(404, Problem(detail = "Exercício não encontrado"))
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("Exercício não encontrado", vm.state.value.error)

        repo.getFailure = null
        vm.load()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals("Supino", vm.state.value.exercise?.name)
    }

    @Test
    fun `arquivar e restaurar`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        vm.archive()
        assertTrue(vm.state.value.busy)
        advanceUntilIdle()
        assertFalse(vm.state.value.busy)
        assertFalse(vm.state.value.exercise!!.active)

        vm.restore()
        advanceUntilIdle()
        assertTrue(vm.state.value.exercise!!.active)
    }

    @Test
    fun `falha ao arquivar vira mensagem e mantem o exercicio`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        repo.actionFailure = ApiError.Network(IOException())

        vm.archive()
        advanceUntilIdle()

        assertTrue(vm.state.value.actionError!!.startsWith("Sem conexão"))
        assertTrue(vm.state.value.exercise!!.active)
        vm.dismissActionError()
        assertNull(vm.state.value.actionError)
    }

    @Test
    fun `edicao salva em outra tela atualiza o detalhe`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        repo.update("1", ExerciseInput("Supino inclinado", "PEITO", "HALTER"))
        advanceUntilIdle()

        assertEquals("Supino inclinado", vm.state.value.exercise?.name)
        assertFalse(vm.state.value.loading)
    }
}
