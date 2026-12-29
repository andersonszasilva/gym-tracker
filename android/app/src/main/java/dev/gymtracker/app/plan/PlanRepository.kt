package dev.gymtracker.app.plan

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
import retrofit2.Retrofit

interface PlanRepository {

    /** Emite após cada alteração bem-sucedida, para as telas abertas recarregarem. */
    val changes: Flow<Unit>

    /** Fichas ativas ou arquivadas. São poucas: vêm numa página só. */
    suspend fun list(archived: Boolean): Result<List<PlanSummary>>
    suspend fun get(id: String): Result<PlanDetail>
    suspend fun create(input: PlanInput): Result<PlanDetail>
    suspend fun update(id: String, input: PlanInput): Result<PlanDetail>
    suspend fun archive(id: String): Result<Unit>
    suspend fun restore(id: String): Result<PlanDetail>
    suspend fun duplicate(id: String): Result<PlanDetail>
    suspend fun addItem(planId: String, input: PlanItemInput): Result<PlanDetail>
    suspend fun updateItem(planId: String, itemId: String, input: PlanItemInput): Result<PlanDetail>
    suspend fun removeItem(planId: String, itemId: String): Result<PlanDetail>
    suspend fun reorder(planId: String, itemIds: List<String>): Result<PlanDetail>
}

@Singleton
class DefaultPlanRepository @Inject constructor(
    private val api: PlanApi,
    private val caller: ApiCaller,
) : PlanRepository {

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    override suspend fun list(archived: Boolean) =
        caller.call { api.list(active = (!archived).toString()).content }

    override suspend fun get(id: String) = caller.call { api.get(id) }

    override suspend fun create(input: PlanInput) = mutation { api.create(input) }

    override suspend fun update(id: String, input: PlanInput) = mutation { api.update(id, input) }

    override suspend fun archive(id: String) = mutation { api.archive(id) }

    override suspend fun restore(id: String) = mutation { api.restore(id) }

    override suspend fun duplicate(id: String) = mutation { api.duplicate(id) }

    override suspend fun addItem(planId: String, input: PlanItemInput) = mutation { api.addItem(planId, input) }

    override suspend fun updateItem(planId: String, itemId: String, input: PlanItemInput) =
        mutation { api.updateItem(planId, itemId, input) }

    override suspend fun removeItem(planId: String, itemId: String) = mutation { api.removeItem(planId, itemId) }

    override suspend fun reorder(planId: String, itemIds: List<String>) = mutation { api.reorder(planId, itemIds) }

    private suspend fun <T> mutation(block: suspend () -> T): Result<T> =
        caller.call(block).onSuccess { _changes.tryEmit(Unit) }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PlanModule {

    @Binds
    abstract fun repository(impl: DefaultPlanRepository): PlanRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): PlanApi = retrofit.create(PlanApi::class.java)
    }
}
