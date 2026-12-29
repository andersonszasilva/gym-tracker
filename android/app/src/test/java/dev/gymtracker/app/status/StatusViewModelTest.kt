package dev.gymtracker.app.status

import app.cash.turbine.test
import dev.gymtracker.app.core.network.ApiError
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatusViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val url = "http://10.0.2.2:8081/"

    private class FakeRepository(var next: Result<ConnectionReport>) : StatusRepository {
        override val baseUrl = "http://10.0.2.2:8081/"
        var calls = 0
        override suspend fun check(): Result<ConnectionReport> {
            calls++
            return next
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `verifica ao abrir e mostra conectado`() = runTest(dispatcher) {
        val repo = FakeRepository(Result.success(ConnectionReport(url, "UP", authenticated = true)))
        val vm = StatusViewModel(repo)

        vm.state.test {
            assertEquals(StatusUiState.Checking(url), awaitItem())
            assertEquals(StatusUiState.Connected(url, "UP"), awaitItem())
        }
        assertEquals(1, repo.calls)
    }

    @Test
    fun `falha de rede mostra mensagem amigavel e permite tentar de novo`() = runTest(dispatcher) {
        val repo = FakeRepository(Result.failure(ApiError.Network(IOException("refused"))))
        val vm = StatusViewModel(repo)

        vm.state.test {
            assertEquals(StatusUiState.Checking(url), awaitItem())
            assertEquals(
                StatusUiState.Failed(url, "Sem conexão com o servidor. Verifique se a API está rodando e, no Android 17+, se o app tem a permissão de dispositivos na rede local."),
                awaitItem(),
            )

            repo.next = Result.success(ConnectionReport(url, "UP", authenticated = true))
            vm.check()
            assertEquals(StatusUiState.Checking(url), awaitItem())
            assertEquals(StatusUiState.Connected(url, "UP"), awaitItem())
        }
        assertEquals(2, repo.calls)
    }

    @Test
    fun `credencial invalida e informada`() = runTest(dispatcher) {
        val vm = StatusViewModel(FakeRepository(Result.failure(ApiError.Unauthorized)))

        vm.state.test {
            skipItems(1)
            assertEquals(StatusUiState.Failed(url, "Usuário ou senha da API inválidos."), awaitItem())
        }
    }
}
