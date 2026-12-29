package dev.gymtracker.app.dashboard

import dev.gymtracker.app.core.network.ApiCaller
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Contrato HTTP com a API do dashboard: as 4 consultas saem em paralelo com o mesmo período. */
class StatsRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var repository: DefaultStatsRepository
    private val targets = java.util.concurrent.CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val target = request.target
                targets += target
                val body = when {
                    target.startsWith("/api/v1/stats/summary") ->
                        """{"from":"2026-10-01","to":"2026-12-29","sessions":24,"totalSessions":80,"activeDays":24,
                           "sets":384,"reps":3840,"volumeKg":248760.00,"averageDurationSeconds":3720}"""
                    target.startsWith("/api/v1/stats/frequency") ->
                        """{"granularity":"WEEK","from":"2026-10-01","to":"2026-12-29",
                           "points":[{"periodStart":"2026-09-28","sessions":2,"sets":32,"volumeKg":19000.00}]}"""
                    target.startsWith("/api/v1/stats/muscle-groups") ->
                        """[{"muscleGroup":"PEITO","label":"Peito","sets":120,"volumeKg":60000.00}]"""
                    else ->
                        """[{"exercise":{"id":"e1","name":"Supino","muscleGroup":"PEITO","equipment":"BARRA"},"sessions":1,
                           "points":[{"date":"2026-12-28","sessionId":"s1","maxWeightKg":90.00,"bestEstimated1rmKg":114.00}]}]"""
                }
                return MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()
            }
        }
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(StatsApi::class.java)
        repository = DefaultStatsRepository(api, ApiCaller(json))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `carrega o dashboard do periodo`() = runTest {
        val data = repository.dashboard(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 29), "WEEK").getOrThrow()
        assertEquals(24, data.summary.sessions)
        assertEquals(19000.0, data.series.points.single().volumeKg, 0.0)
        assertEquals("Peito", data.muscleGroups.single().label)
        assertEquals(114.0, data.progression.single().points.single().bestEstimated1rmKg!!, 0.0)

        assertEquals(4, targets.size)
        assertTrue(targets.all { "from=2026-10-01" in it && "to=2026-12-29" in it })
        assertTrue(targets.any { it.startsWith("/api/v1/stats/frequency?granularity=WEEK") })
        assertTrue(targets.any { it.startsWith("/api/v1/stats/progression") && "limit=3" in it })
    }
}
