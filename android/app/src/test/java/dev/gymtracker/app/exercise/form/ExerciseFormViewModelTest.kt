package dev.gymtracker.app.exercise.form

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
class ExerciseFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeExerciseRepository(listOf(exercise("1", "Supino", description = "Básico")))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(id: String? = null) =
        ExerciseFormViewModel(SavedStateHandle(if (id == null) emptyMap() else mapOf("id" to id)), repo)

    private fun ExerciseFormViewModel.fillValid() {
        onNameChange("  Remada curvada ")
        onMuscleGroupChange("COSTAS")
        onEquipmentChange("BARRA")
    }

    @Test
    fun `valida no app antes de enviar`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        vm.onNameChange("   ")
        vm.save()

        val errors = vm.state.value.fieldErrors
        assertEquals(
            setOf(ExerciseField.NAME, ExerciseField.MUSCLE_GROUP, ExerciseField.EQUIPMENT),
            errors.keys,
        )
        assertEquals("Informe o nome.", errors[ExerciseField.NAME])
        assertNull(repo.lastInput)
    }

    @Test
    fun `limite de tamanho do nome`() {
        val state = ExerciseFormUiState(isEdit = false, name = "a".repeat(121), muscleGroup = "PEITO", equipment = "BARRA")
        assertEquals(
            mapOf(ExerciseField.NAME to "Use no máximo 120 caracteres."),
            ExerciseFormViewModel.validate(state),
        )
    }

    @Test
    fun `editar um campo limpa o erro dele`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.save()

        vm.onMuscleGroupChange("PEITO")

        assertFalse(ExerciseField.MUSCLE_GROUP in vm.state.value.fieldErrors)
        assertTrue(ExerciseField.NAME in vm.state.value.fieldErrors)
    }

    @Test
    fun `cria com o texto aparado e opcionais vazios como nulos`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertFalse(vm.state.value.isEdit)

        vm.fillValid()
        vm.onDescriptionChange("   ")
        vm.save()
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()

        assertEquals(ExerciseInput("Remada curvada", "COSTAS", "BARRA", null, null), repo.lastInput)
        assertTrue(vm.state.value.saved)
        assertEquals(2, repo.exercises.size)
    }

    @Test
    fun `edicao carrega os dados atuais e salva com PUT`() = runTest(dispatcher) {
        val vm = viewModel(id = "1")
        advanceUntilIdle()
        val loaded = vm.state.value
        assertTrue(loaded.isEdit)
        assertEquals("Supino", loaded.name)
        assertEquals("Básico", loaded.description)

        vm.onNameChange("Supino reto")
        vm.save()
        advanceUntilIdle()

        assertEquals("Supino reto", repo.exercises.single().name)
        assertTrue(vm.state.value.saved)
    }

    @Test
    fun `conflito de nome aparece no campo nome`() = runTest(dispatcher) {
        repo.saveFailure = ApiError.Http(
            409,
            Problem(detail = "Já existe um exercício chamado 'Remada curvada'", code = "exercise-name-taken"),
        )
        val vm = viewModel()
        advanceUntilIdle()

        vm.fillValid()
        vm.save()
        advanceUntilIdle()

        assertEquals(
            mapOf(ExerciseField.NAME to "Já existe um exercício chamado 'Remada curvada'"),
            vm.state.value.fieldErrors,
        )
        assertFalse(vm.state.value.saved)
        assertFalse(vm.state.value.saving)
    }

    @Test
    fun `erros por campo da API vao para os campos`() = runTest(dispatcher) {
        repo.saveFailure = ApiError.Http(
            400,
            Problem(errors = mapOf("instructions" to "tamanho deve ser entre 0 e 4000", "outro" to "ignorado")),
        )
        val vm = viewModel()
        advanceUntilIdle()

        vm.fillValid()
        vm.save()
        advanceUntilIdle()

        assertEquals(
            mapOf(ExerciseField.INSTRUCTIONS to "tamanho deve ser entre 0 e 4000"),
            vm.state.value.fieldErrors,
        )
    }

    @Test
    fun `falha de rede vira mensagem geral e permite salvar de novo`() = runTest(dispatcher) {
        repo.saveFailure = ApiError.Network(IOException())
        val vm = viewModel()
        advanceUntilIdle()

        vm.fillValid()
        vm.save()
        advanceUntilIdle()
        assertTrue(vm.state.value.saveError!!.startsWith("Sem conexão"))

        repo.saveFailure = null
        vm.save()
        advanceUntilIdle()
        assertNull(vm.state.value.saveError)
        assertTrue(vm.state.value.saved)
    }

    @Test
    fun `falha ao carregar as opcoes mostra erro com nova tentativa`() = runTest(dispatcher) {
        repo.optionsFailure = ApiError.Network(IOException())
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.state.value.loadError!!.startsWith("Sem conexão"))

        repo.optionsFailure = null
        vm.load()
        advanceUntilIdle()
        assertNull(vm.state.value.loadError)
        assertEquals(2, vm.state.value.options?.muscleGroups?.size)
    }
}
