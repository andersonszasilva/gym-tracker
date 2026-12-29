package dev.gymtracker.app.workout

import dev.gymtracker.app.core.network.ApiCaller
import dev.gymtracker.app.core.network.ApiError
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

/** Contrato HTTP com a API de treinos. */
class SessionRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultSessionRepository

    private val detail = """
        {"id":"s1","planId":"p1","title":"A","status":"IN_PROGRESS","startedAt":"2026-12-29T10:00:00Z",
         "finishedAt":null,"durationSeconds":null,"stale":false,"notes":null,"volumeKg":640.0,
         "exercises":[{"id":"x1","position":1,"planItemId":"i1","targetSets":3,"targetRepsMin":8,"targetRepsMax":12,
           "restSeconds":90,"planNotes":"Pegada média","notes":null,"volumeKg":640.0,
           "exercise":{"id":"e1","name":"Supino","muscleGroup":"PEITO","equipment":"BARRA","active":true},
           "sets":[{"id":"t1","setNumber":1,"weightKg":80.00,"reps":8,"warmup":false,"completedAt":"2026-12-29T10:05:00Z"}],
           "previous":{"sessionId":"s0","finishedAt":"2026-12-22T11:00:00Z",
             "sets":[{"setNumber":1,"weightKg":77.5,"reps":8,"warmup":false}]}}]}
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SessionApi::class.java)
        repository = DefaultSessionRepository(api, ApiCaller(json))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(body: String, code: Int = 200) = server.enqueue(
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build(),
    )

    @Test
    fun `sem treino em andamento a API responde 204`() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        assertNull(repository.current().getOrThrow())
        assertEquals("/api/v1/sessions/current", server.takeRequest().target)
    }

    @Test
    fun `le o treino com alvos, series e ultima vez`() = runTest {
        enqueue(detail)
        val session = repository.current().getOrThrow()!!
        val entry = session.exercises.single()
        assertTrue(session.inProgress)
        assertEquals(1, session.setCount)
        assertEquals(12, entry.targetRepsMax)
        assertEquals(80.0, entry.sets.single().weightKg, 0.0)
        assertEquals(77.5, entry.previous!!.sets.single().weightKg, 0.0)
    }

    @Test
    fun `treino livre envia corpo vazio`() = runTest {
        enqueue(detail)
        repository.start(null).getOrThrow()
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("{}", request.body?.utf8())
    }

    @Test
    fun `serie sempre envia aquecimento e devolve recordes`() = runTest {
        enqueue("""{"id":"t2","setNumber":2,"weightKg":82.5,"reps":8,"warmup":false,"restSeconds":90,"newRecords":["MAX_WEIGHT"]}""", 201)
        val result = repository.addSet("s1", "x1", SetInput(82.5, 8, false)).getOrThrow()
        assertEquals(listOf("MAX_WEIGHT"), result.newRecords)
        val request = server.takeRequest()
        assertEquals("/api/v1/sessions/s1/exercises/x1/sets", request.target)
        assertEquals("""{"weightKg":82.5,"reps":8,"warmup":false}""", request.body?.utf8())
    }

    @Test
    fun `alterar exercicio envia so os campos informados`() = runTest {
        enqueue(detail)
        repository.updateEntry("s1", "x1", UpdateEntryInput(restSeconds = 60)).getOrThrow()
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("""{"restSeconds":60}""", request.body?.utf8())
    }

    @Test
    fun `regra de negocio chega com o codigo`() = runTest {
        server.enqueue(
            MockResponse.Builder().code(409).addHeader("Content-Type", "application/problem+json")
                .body("""{"status":409,"code":"session-empty","detail":"Registre ao menos uma série"}""").build(),
        )
        val error = repository.finish("s1").exceptionOrNull() as ApiError.Http
        assertEquals("session-empty", error.problem?.code)
    }
}
