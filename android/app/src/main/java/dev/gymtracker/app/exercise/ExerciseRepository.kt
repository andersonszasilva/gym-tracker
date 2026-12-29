package dev.gymtracker.app.exercise

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gymtracker.app.core.network.ApiCaller
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit

interface ExerciseRepository {

    /** Emite após cada alteração bem-sucedida, para as telas abertas recarregarem. */
    val changes: Flow<Unit>

    suspend fun list(query: ExerciseQuery, page: Int, size: Int = PAGE_SIZE): Result<PageResponse<Exercise>>
    suspend fun get(id: String): Result<Exercise>
    suspend fun create(input: ExerciseInput): Result<Exercise>
    suspend fun update(id: String, input: ExerciseInput): Result<Exercise>
    suspend fun archive(id: String): Result<Unit>
    suspend fun restore(id: String): Result<Exercise>

    /** Grupos musculares e equipamentos; ficam em cache depois da primeira carga bem-sucedida. */
    suspend fun options(): Result<ExerciseOptions>

    companion object {
        const val PAGE_SIZE = 20
    }
}

@Singleton
class DefaultExerciseRepository @Inject constructor(
    private val api: ExerciseApi,
    private val caller: ApiCaller,
) : ExerciseRepository {

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    private val optionsMutex = Mutex()
    private var cachedOptions: ExerciseOptions? = null

    override suspend fun list(query: ExerciseQuery, page: Int, size: Int) = caller.call {
        api.list(
            text = query.text?.trim()?.takeIf { it.isNotEmpty() },
            muscleGroup = query.muscleGroup,
            equipment = query.equipment,
            active = query.active.param,
            page = page,
            size = size,
        )
    }

    override suspend fun get(id: String) = caller.call { api.get(id) }

    override suspend fun create(input: ExerciseInput) = mutation { api.create(input) }

    override suspend fun update(id: String, input: ExerciseInput) = mutation { api.update(id, input) }

    override suspend fun archive(id: String) = mutation { api.archive(id) }

    override suspend fun restore(id: String) = mutation { api.restore(id) }

    override suspend fun options(): Result<ExerciseOptions> = optionsMutex.withLock {
        cachedOptions?.let { return@withLock Result.success(it) }
        caller.call { ExerciseOptions(api.muscleGroups(), api.equipment()) }
            .onSuccess { cachedOptions = it }
    }

    private suspend fun <T> mutation(block: suspend () -> T): Result<T> =
        caller.call(block).onSuccess { _changes.tryEmit(Unit) }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExerciseModule {

    @Binds
    abstract fun repository(impl: DefaultExerciseRepository): ExerciseRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): ExerciseApi = retrofit.create(ExerciseApi::class.java)
    }
}
