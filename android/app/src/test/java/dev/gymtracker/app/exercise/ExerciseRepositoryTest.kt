package dev.gymtracker.app.exercise

import dev.gymtracker.app.core.network.ApiCaller
import dev.gymtracker.app.core.network.ApiError
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Contrato HTTP com a API: parâmetros, corpos, códigos e cache das opções. */
class ExerciseRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultExerciseRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ExerciseApi::class.java)
        repository = DefaultExerciseRepository(api, ApiCaller(json))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueueJson(body: String, code: Int = 200) = server.enqueue(
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build(),
    )

    @Test
    fun `lista envia filtros e paginacao e ignora campos desconhecidos`() = runTest {
        enqueueJson(
            """{"content":[{"id":"1","name":"Supino reto","muscleGroup":"PEITO","equipment":"BARRA",
               "description":null,"instructions":null,"active":true,"createdAt":"2026-12-29T10:00:00Z"}],
               "page":1,"size":20,"totalElements":21,"totalPages":2}""",
        )

        val page = repository.list(
            ExerciseQuery(text = "  sup ", muscleGroup = "PEITO", active = ActiveFilter.ARCHIVED),
            page = 1,
        ).getOrThrow()

        val url = server.takeRequest().url
        assertEquals("/api/v1/exercises", url.encodedPath)
        assertEquals("sup", url.queryParameter("q"))
        assertEquals("PEITO", url.queryParameter("muscleGroup"))
        assertNull(url.queryParameter("equipment"))
        assertEquals("false", url.queryParameter("active"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals("20", url.queryParameter("size"))
        assertEquals("name,asc", url.queryParameter("sort"))
        assertEquals("Supino reto", page.content.single().name)
        assertTrue(page.isLast)
    }

    @Test
    fun `busca em branco nao envia q`() = runTest {
        enqueueJson("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")

        repository.list(ExerciseQuery(text = "   "), page = 0)

        assertNull(server.takeRequest().url.queryParameter("q"))
    }

    @Test
    fun `criar envia o corpo e avisa as telas`() = runTest {
        enqueueJson(
            """{"id":"9","name":"Remada","muscleGroup":"COSTAS","equipment":"HALTER","active":true}""",
            code = 201,
        )
        val changed = async(start = CoroutineStart.UNDISPATCHED) { repository.changes.first() }

        val created = repository.create(ExerciseInput("Remada", "COSTAS", "HALTER")).getOrThrow()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        val body = request.body!!.utf8()
        assertTrue(body, body.contains("\"name\":\"Remada\"") && body.contains("\"muscleGroup\":\"COSTAS\""))
        assertEquals("9", created.id)
        changed.await()
    }

    @Test
    fun `arquivar aceita 204 sem corpo`() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())

        val result = repository.archive("9")

        assertTrue(result.isSuccess)
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/exercises/9", request.url.encodedPath)
    }

    @Test
    fun `conflito de nome chega como problem com code`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(409)
                .addHeader("Content-Type", "application/problem+json")
                .body("""{"status":409,"detail":"Já existe um exercício chamado 'Remada'","code":"exercise-name-taken"}""")
                .build(),
        )

        val error = repository.create(ExerciseInput("Remada", "COSTAS", "HALTER")).exceptionOrNull()

        val http = error as ApiError.Http
        assertEquals(409, http.status)
        assertEquals("exercise-name-taken", http.problem?.code)
    }

    @Test
    fun `opcoes ficam em cache depois da primeira carga`() = runTest {
        enqueueJson("""[{"code":"PEITO","label":"Peito"}]""")
        enqueueJson("""[{"code":"BARRA","label":"Barra"}]""")

        val first = repository.options().getOrThrow()
        val second = repository.options().getOrThrow()

        assertEquals("Peito", first.muscleGroupLabel("PEITO"))
        assertEquals("Barra", second.equipmentLabel("BARRA"))
        assertEquals("CODIGO_NOVO", second.equipmentLabel("CODIGO_NOVO"))
        assertEquals(2, server.requestCount)
    }
}
