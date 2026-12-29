package dev.gymtracker.app.exercise.list

import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.exercise.ActiveFilter
import dev.gymtracker.app.exercise.ExerciseInput
import dev.gymtracker.app.exercise.ExerciseQuery
import dev.gymtracker.app.exercise.FakeExerciseRepository
import dev.gymtracker.app.exercise.FakeExerciseRepository.Companion.exercise
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
class ExerciseListViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    private fun catalog(size: Int) = (1..size).map { exercise("$it", "Exercício %02d".format(it)) }

    @Test
    fun `carrega a primeira pagina e as opcoes ao abrir`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("2", "Supino"), exercise("1", "Crucifixo")))
        val vm = ExerciseListViewModel(repo)

        advanceUntilIdle()

        val state = vm.state.value
        assertFalse(state.loading)
        assertEquals(listOf("Crucifixo", "Supino"), state.items.map { it.name })
        assertEquals("Peito", state.options?.muscleGroupLabel("PEITO"))
        assertTrue(state.endReached)
        assertEquals(listOf(ExerciseQuery() to 0), repo.listCalls)
    }

    @Test
    fun `busca espera o usuario parar de digitar`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("1", "Supino"), exercise("2", "Remada", "COSTAS")))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()

        vm.onSearchTextChange("s")
        advanceTimeBy(100)
        vm.onSearchTextChange("su")
        advanceTimeBy(100)
        vm.onSearchTextChange("sup ")
        assertEquals("sup ", vm.state.value.searchText) // o campo atualiza na hora
        advanceUntilIdle()

        assertEquals(2, repo.listCalls.size)
        assertEquals("sup", repo.listCalls.last().first.text)
        assertEquals(listOf("Supino"), vm.state.value.items.map { it.name })
    }

    @Test
    fun `filtros recomecam da primeira pagina`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("1", "Supino"), exercise("2", "Remada", "COSTAS", "HALTER")))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()

        vm.onMuscleGroupChange("COSTAS")
        advanceUntilIdle()
        vm.onEquipmentChange("HALTER")
        advanceUntilIdle()

        val (query, page) = repo.listCalls.last()
        assertEquals(ExerciseQuery(muscleGroup = "COSTAS", equipment = "HALTER"), query)
        assertEquals(0, page)
        assertEquals(listOf("Remada"), vm.state.value.items.map { it.name })
        assertTrue(vm.state.value.hasFilters)

        vm.clearFilters()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.items.size)
        assertFalse(vm.state.value.hasFilters)
    }

    @Test
    fun `filtro arquivados mostra so os arquivados`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("1", "Supino"), exercise("2", "Crucifixo", active = false)))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()

        vm.onArchivedChange(true)
        advanceUntilIdle()

        assertEquals(ActiveFilter.ARCHIVED, repo.listCalls.last().first.active)
        assertEquals(listOf("Crucifixo"), vm.state.value.items.map { it.name })
    }

    @Test
    fun `carrega mais paginas ate o fim`() = test {
        val repo = FakeExerciseRepository(catalog(45))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()
        assertEquals(20, vm.state.value.items.size)
        assertFalse(vm.state.value.endReached)

        vm.loadMore()
        vm.loadMore() // ignorado: já há uma carga em andamento
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        vm.loadMore() // ignorado: chegou ao fim
        advanceUntilIdle()

        assertEquals(45, vm.state.value.items.size)
        assertEquals(45, vm.state.value.items.map { it.id }.distinct().size)
        assertTrue(vm.state.value.endReached)
        assertEquals(listOf(0, 1, 2), repo.listCalls.map { it.second })
    }

    @Test
    fun `falha ao carregar mais mantem os itens e permite tentar de novo`() = test {
        val repo = FakeExerciseRepository(catalog(25))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()

        repo.listFailure = ApiError.Network(IOException("timeout"))
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(20, vm.state.value.items.size)
        assertTrue(vm.state.value.loadMoreError!!.startsWith("Sem conexão"))

        repo.listFailure = null
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(25, vm.state.value.items.size)
        assertNull(vm.state.value.loadMoreError)
    }

    @Test
    fun `falha na primeira pagina mostra erro e recarregar recupera`() = test {
        val repo = FakeExerciseRepository(catalog(3)).apply { listFailure = ApiError.Unauthorized }
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()
        assertEquals("Usuário ou senha da API inválidos.", vm.state.value.error)

        repo.listFailure = null
        vm.reload()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(3, vm.state.value.items.size)
    }

    @Test
    fun `alteracao no catalogo recarrega a lista`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("1", "Supino")))
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()

        repo.create(ExerciseInput("Agachamento", "QUADRICEPS", "BARRA"))
        advanceUntilIdle()

        assertEquals(listOf("Agachamento", "Supino"), vm.state.value.items.map { it.name })
    }

    @Test
    fun `sem as opcoes a lista funciona e tenta de novo na proxima carga`() = test {
        val repo = FakeExerciseRepository(listOf(exercise("1", "Supino")))
            .apply { optionsFailure = ApiError.Network(IOException()) }
        val vm = ExerciseListViewModel(repo)
        advanceUntilIdle()
        assertNull(vm.state.value.options)
        assertEquals(1, vm.state.value.items.size)

        repo.optionsFailure = null
        vm.reload()
        advanceUntilIdle()
        assertEquals("Peito", vm.state.value.options?.muscleGroupLabel("PEITO"))
    }
}
