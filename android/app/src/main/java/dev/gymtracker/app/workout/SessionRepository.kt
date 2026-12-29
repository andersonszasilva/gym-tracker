package dev.gymtracker.app.workout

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
import retrofit2.HttpException
import retrofit2.Retrofit

interface SessionRepository {

    /** Emite após cada alteração bem-sucedida (inclusive pelo seletor de exercícios). */
    val changes: Flow<Unit>

    /** Treino em andamento, ou nulo se não houver. */
    suspend fun current(): Result<SessionDetail?>
    suspend fun get(id: String): Result<SessionDetail>
    suspend fun start(planId: String?): Result<SessionDetail>
    suspend fun updateNotes(id: String, notes: String): Result<SessionDetail>
    suspend fun finish(id: String): Result<SessionDetail>
    suspend fun cancel(id: String): Result<SessionDetail>
    suspend fun addExercise(id: String, exerciseId: String): Result<SessionDetail>
    suspend fun updateEntry(id: String, entryId: String, input: UpdateEntryInput): Result<SessionDetail>
    suspend fun removeEntry(id: String, entryId: String): Result<SessionDetail>
    suspend fun addSet(id: String, entryId: String, input: SetInput): Result<SetResult>
    suspend fun updateSet(id: String, entryId: String, setId: String, input: SetInput): Result<SessionDetail>
    suspend fun removeSet(id: String, entryId: String, setId: String): Result<SessionDetail>
}

@Singleton
class DefaultSessionRepository @Inject constructor(
    private val api: SessionApi,
    private val caller: ApiCaller,
) : SessionRepository {

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    override suspend fun current() = caller.call {
        val response = api.current()
        when {
            response.code() == 204 -> null
            response.isSuccessful -> response.body()
            else -> throw HttpException(response)
        }
    }

    override suspend fun get(id: String) = caller.call { api.get(id) }

    override suspend fun start(planId: String?) = mutation { api.start(StartInput(planId)) }
    override suspend fun updateNotes(id: String, notes: String) = mutation { api.updateNotes(id, NotesInput(notes)) }
    override suspend fun finish(id: String) = mutation { api.finish(id) }
    override suspend fun cancel(id: String) = mutation { api.cancel(id) }
    override suspend fun addExercise(id: String, exerciseId: String) =
        mutation { api.addExercise(id, AddExerciseInput(exerciseId)) }
    override suspend fun updateEntry(id: String, entryId: String, input: UpdateEntryInput) =
        mutation { api.updateEntry(id, entryId, input) }
    override suspend fun removeEntry(id: String, entryId: String) = mutation { api.removeEntry(id, entryId) }
    override suspend fun addSet(id: String, entryId: String, input: SetInput) = mutation { api.addSet(id, entryId, input) }
    override suspend fun updateSet(id: String, entryId: String, setId: String, input: SetInput) =
        mutation { api.updateSet(id, entryId, setId, input) }
    override suspend fun removeSet(id: String, entryId: String, setId: String) =
        mutation { api.removeSet(id, entryId, setId) }

    private suspend fun <T> mutation(block: suspend () -> T): Result<T> =
        caller.call(block).onSuccess { _changes.tryEmit(Unit) }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SessionModule {

    @Binds
    abstract fun repository(impl: DefaultSessionRepository): SessionRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): SessionApi = retrofit.create(SessionApi::class.java)
    }
}
