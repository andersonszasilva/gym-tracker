package dev.gymtracker.app.core.network

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET

class ApiCallerTest {

    @Serializable
    data class Item(val name: String)

    interface TestApi {
        @GET("item")
        suspend fun item(): Item
    }

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val caller = ApiCaller(json)
    private lateinit var server: MockWebServer
    private lateinit var api: TestApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().addInterceptor(BasicAuthInterceptor("dev", "dev")).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TestApi::class.java)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun respond(code: Int, body: String, contentType: String = "application/json") {
        server.enqueue(
            MockResponse.Builder().code(code).addHeader("Content-Type", contentType).body(body).build(),
        )
    }

    @Test
    fun `sucesso devolve o corpo e envia credencial Basic`() = runTest {
        respond(200, """{"name":"Supino","extra":true}""")

        val result = caller.call { api.item() }

        assertEquals(Item("Supino"), result.getOrThrow())
        assertEquals("Basic ZGV2OmRldg==", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `problem json vira ApiError Http com code e erros por campo`() = runTest {
        respond(
            409,
            """{"title":"Conflict","status":409,"detail":"Já existe um exercício chamado 'Supino'",
               "code":"exercise-name-taken","errors":{"name":"obrigatório"}}""",
            contentType = "application/problem+json",
        )

        val error = caller.call { api.item() }.exceptionOrNull()

        assertTrue(error is ApiError.Http)
        error as ApiError.Http
        assertEquals(409, error.status)
        assertEquals("exercise-name-taken", error.problem?.code)
        assertEquals(mapOf("name" to "obrigatório"), error.problem?.errors)
        assertEquals("Já existe um exercício chamado 'Supino'", error.userMessage())
    }

    @Test
    fun `erro sem problem json mantem status e mensagem generica`() = runTest {
        respond(503, "<html>indisponível</html>", contentType = "text/html")

        val error = caller.call { api.item() }.exceptionOrNull() as ApiError.Http

        assertEquals(503, error.status)
        assertEquals(null, error.problem)
        assertEquals("Erro no servidor (503).", error.userMessage())
    }

    @Test
    fun `401 vira Unauthorized`() = runTest {
        respond(401, "")

        assertEquals(ApiError.Unauthorized, caller.call { api.item() }.exceptionOrNull())
    }

    @Test
    fun `servidor fora do ar vira Network`() = runTest {
        server.close()

        assertTrue(caller.call { api.item() }.exceptionOrNull() is ApiError.Network)
    }

    @Test
    fun `json incompativel vira Unexpected`() = runTest {
        respond(200, """{"outro":1}""")

        assertTrue(caller.call { api.item() }.exceptionOrNull() is ApiError.Unexpected)
    }
}
