package dev.gymtracker.app.history

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gymtracker.app.core.network.ApiCaller
import dev.gymtracker.app.exercise.PageResponse
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Retrofit

/** Leitura do histórico (F4). Alterações em treinos passam pelo SessionRepository. */
interface HistoryRepository {
    suspend fun sessions(planId: String?, page: Int): Result<PageResponse<SessionSummary>>
    suspend fun comparison(sessionId: String): Result<SessionComparison>
    suspend fun exerciseHistory(exerciseId: String, from: LocalDate?): Result<List<ExerciseHistoryPoint>>
    suspend fun records(exerciseId: String): Result<ExerciseRecords>

    companion object {
        const val PAGE_SIZE = 20
    }
}

@Singleton
class DefaultHistoryRepository @Inject constructor(
    private val api: HistoryApi,
    private val caller: ApiCaller,
) : HistoryRepository {

    override suspend fun sessions(planId: String?, page: Int) =
        caller.call { api.sessions(planId, page, HistoryRepository.PAGE_SIZE) }

    override suspend fun comparison(sessionId: String) = caller.call { api.comparison(sessionId) }

    override suspend fun exerciseHistory(exerciseId: String, from: LocalDate?) =
        caller.call { api.exerciseHistory(exerciseId, from?.toString()) }

    override suspend fun records(exerciseId: String) = caller.call { api.records(exerciseId) }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class HistoryModule {

    @Binds
    abstract fun repository(impl: DefaultHistoryRepository): HistoryRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): HistoryApi = retrofit.create(HistoryApi::class.java)
    }
}
