package dev.gymtracker.app.plan

import dev.gymtracker.app.core.network.ApiCaller
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Contrato HTTP com a API de fichas. */
class PlanRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultPlanRepository

    private val detail = """
        {"id":"p1","name":"A","description":null,"displayOrder":1,"active":true,"createdAt":"2026-12-29T10:00:00Z",
         "items":[{"id":"i1","position":1,"sets":3,"repsMin":8,"repsMax":12,"restSeconds":90,"notes":null,
           "exercise":{"id":"e1","name":"Supino","muscleGroup":"PEITO","equipment":"BARRA","active":false}}]}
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
            .create(PlanApi::class.java)
        repository = DefaultPlanRepository(api, ApiCaller(json))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(body: String) = server.enqueue(
        MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build(),
    )

    @Test
    fun `lista arquivadas com active=false numa pagina so`() = runTest {
        enqueue("""{"content":[{"id":"p1","name":"A","itemCount":2,"muscleGroups":["PEITO"],"active":false}],
            "page":0,"size":100,"totalElements":1,"totalPages":1}""")

        val plans = repository.list(archived = true).getOrThrow()

        val url = server.takeRequest().url
        assertEquals("/api/v1/plans", url.encodedPath)
        assertEquals("false", url.queryParameter("active"))
        assertEquals("100", url.queryParameter("size"))
        assertEquals(listOf("PEITO"), plans.single().muscleGroups)
    }

    @Test
    fun `detalhe traz itens com o exercicio`() = runTest {
        enqueue(detail)

        val plan = repository.get("p1").getOrThrow()

        val item = plan.items.single()
        assertEquals("Supino", item.exercise.name)
        assertEquals(false, item.exercise.active)
        assertEquals("3 × 8–12 · descanso 1:30", item.prescription())
    }

    @Test
    fun `reordenar envia a lista de ids no corpo`() = runTest {
        enqueue(detail)

        repository.reorder("p1", listOf("i2", "i1"))

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/plans/p1/exercises/order", request.url.encodedPath)
        assertEquals("""["i2","i1"]""", request.body!!.utf8())
    }

    @Test
    fun `adicionar envia os valores padrao`() = runTest {
        enqueue(detail)

        repository.addItem("p1", PlanItemInput.defaults("e1"))

        val body = server.takeRequest().body!!.utf8()
        assertEquals("""{"exerciseId":"e1","sets":3,"repsMin":8,"repsMax":12,"restSeconds":90}""", body)
    }
}
