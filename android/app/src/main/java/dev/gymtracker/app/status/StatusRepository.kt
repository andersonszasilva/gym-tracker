package dev.gymtracker.app.status

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gymtracker.app.core.network.ApiCaller
import dev.gymtracker.app.core.network.ApiConfig
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Retrofit

/** Resultado da verificação de conexão com a API. */
data class ConnectionReport(
    val baseUrl: String,
    val serverStatus: String,
    val authenticated: Boolean,
)

interface StatusRepository {
    val baseUrl: String
    suspend fun check(): Result<ConnectionReport>
}

class DefaultStatusRepository @Inject constructor(
    private val api: StatusApi,
    private val caller: ApiCaller,
    config: ApiConfig,
) : StatusRepository {

    override val baseUrl: String = config.baseUrl

    override suspend fun check(): Result<ConnectionReport> = caller.call {
        val health = api.readiness()
        api.authenticatedProbe()
        ConnectionReport(baseUrl, health.status, authenticated = true)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StatusModule {

    @Binds
    abstract fun repository(impl: DefaultStatusRepository): StatusRepository

    companion object {
        @Provides
        @Singleton
        fun api(retrofit: Retrofit): StatusApi = retrofit.create(StatusApi::class.java)
    }
}
