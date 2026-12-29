package dev.gymtracker.app.status

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET

interface StatusApi {

    /** Público: indica se a API e o banco estão prontos. */
    @GET("actuator/health/readiness")
    suspend fun readiness(): Health

    /** Autenticado: confirma que as credenciais do app são aceitas. */
    @GET("api/v1/meta/muscle-groups")
    suspend fun authenticatedProbe(): List<JsonElement>

    @Serializable
    data class Health(val status: String)
}
