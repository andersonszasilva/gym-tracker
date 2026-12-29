package dev.gymtracker.app.history

import dev.gymtracker.app.core.network.ApiCaller
import java.time.LocalDate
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

/** Contrato HTTP com a API de histórico. */
class HistoryRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultHistoryRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(HistoryApi::class.java)
        repository = DefaultHistoryRepository(api, ApiCaller(json))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(body: String) = server.enqueue(
        MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build(),
    )

    @Test
    fun `historico de treinos paginado com filtro de ficha`() = runTest {
        enqueue("""{"content":[{"id":"s1","planId":"p1","title":"A","status":"FINISHED","startedAt":"2026-12-28T21:00:00Z",
            "finishedAt":"2026-12-28T22:00:00Z","durationSeconds":3600,"exerciseCount":5,"setCount":18,"volumeKg":5400.00,
            "muscleGroups":["PEITO","TRICEPS"]}],"page":1,"size":20,"totalElements":21,"totalPages":2}""")
        val page = repository.sessions("p1", 1).getOrThrow()
        assertEquals(5400.0, page.content.single().volumeKg, 0.0)
        assertEquals(true, page.isLast)
        assertEquals("/api/v1/sessions?planId=p1&page=1&size=20", server.takeRequest().target)

        enqueue("""{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""")
        repository.sessions(null, 0).getOrThrow()
        assertEquals("/api/v1/sessions?page=0&size=20", server.takeRequest().target)
    }

    @Test
    fun `historico do exercicio envia o inicio do periodo`() = runTest {
        enqueue("""[{"sessionId":"s1","title":"A","finishedAt":"2026-12-28T22:00:00Z","maxWeightKg":90.00,
            "bestEstimated1rmKg":114.00,"volumeKg":2070.00,"totalReps":23,
            "sets":[{"setNumber":1,"weightKg":40,"reps":12,"warmup":true}]}]""")
        val points = repository.exerciseHistory("e1", LocalDate.of(2026, 6, 29)).getOrThrow()
        assertEquals(114.0, points.single().bestEstimated1rmKg!!, 0.0)
        assertEquals("/api/v1/exercises/e1/history?from=2026-06-29", server.takeRequest().target)
    }

    @Test
    fun `recordes e comparacao sem anterior`() = runTest {
        enqueue("""{"exerciseId":"e1","maxWeight":{"value":90.00,"weightKg":90.00,"reps":8,"sessionId":"s1",
            "achievedAt":"2026-12-14T22:00:00Z"},"maxEstimated1rm":null,"maxSessionVolume":{"value":2070.00,
            "weightKg":null,"reps":null,"sessionId":"s1","achievedAt":"2026-12-14T22:00:00Z"},"repsAtWeight":[]}""")
        val records = repository.records("e1").getOrThrow()
        assertEquals(8, records.maxWeight?.reps)
        assertEquals(null, records.maxSessionVolume?.reps)

        enqueue("""{"sessionId":"s1","previousSessionId":null,"volumeKg":640.0,"previousVolumeKg":null,"volumeDeltaKg":null,
            "durationSeconds":3600,"exercises":[{"exercise":{"id":"e1","name":"Supino","muscleGroup":"PEITO","equipment":"BARRA",
            "active":true},"current":{"maxWeightKg":80.0,"volumeKg":640.0,"setCount":1,"totalReps":8},"previous":null}],
            "missing":[]}""")
        val comparison = repository.comparison("s1").getOrThrow()
        assertEquals(null, comparison.forExercise("e1")?.previous)
        assertEquals("/api/v1/sessions/s1/comparison", server.run { takeRequest(); takeRequest().target })
    }
}
