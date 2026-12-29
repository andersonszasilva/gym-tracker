package dev.gymtracker.app.dashboard

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gymtracker.app.core.network.ApiCaller
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import retrofit2.Retrofit

/** Tudo o que o dashboard mostra para um período. */
data class DashboardData(
    val summary: StatsSummary,
    val series: PeriodSeries,
    val muscleGroups: List<MuscleGroupShare>,
    val progression: List<ExerciseProgression>,
)

interface StatsRepository {
    suspend fun dashboard(from: LocalDate, to: LocalDate, granularity: String): Result<DashboardData>

    companion object {
        /** Exercícios mais feitos na evolução de cargas (F5.4). */
        const val TOP_EXERCISES = 3
    }
}

@Singleton
class DefaultStatsRepository @Inject constructor(
    private val api: StatsApi,
    private val caller: ApiCaller,
) : StatsRepository {

    override suspend fun dashboard(from: LocalDate, to: LocalDate, granularity: String) = caller.call {
        val f = from.toString()
        val t = to.toString()
        coroutineScope {
            val summary = async { api.summary(f, t) }
            val series = async { api.perPeriod(granularity, f, t) }
            val groups = async { api.muscleGroups(f, t) }
            val progression = async { api.progression(f, t, StatsRepository.TOP_EXERCISES) }
            DashboardData(summary.await(), series.await(), groups.await(), progression.await())
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StatsModule {

    @Binds
    abstract fun repository(impl: DefaultStatsRepository): StatsRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): StatsApi = retrofit.create(StatsApi::class.java)
    }
}
