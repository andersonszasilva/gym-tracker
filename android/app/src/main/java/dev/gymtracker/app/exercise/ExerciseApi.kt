package dev.gymtracker.app.exercise

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ExerciseApi {

    /** Parâmetros nulos são omitidos da URL. */
    @GET("api/v1/exercises")
    suspend fun list(
        @Query("q") text: String?,
        @Query("muscleGroup") muscleGroup: String?,
        @Query("equipment") equipment: String?,
        @Query("active") active: String,
        @Query("page") page: Int,
        @Query("size") size: Int,
        @Query("sort") sort: String = "name,asc",
    ): PageResponse<Exercise>

    @GET("api/v1/exercises/{id}")
    suspend fun get(@Path("id") id: String): Exercise

    @POST("api/v1/exercises")
    suspend fun create(@Body input: ExerciseInput): Exercise

    @PUT("api/v1/exercises/{id}")
    suspend fun update(@Path("id") id: String, @Body input: ExerciseInput): Exercise

    /** Soft delete (204). */
    @DELETE("api/v1/exercises/{id}")
    suspend fun archive(@Path("id") id: String)

    @POST("api/v1/exercises/{id}/restore")
    suspend fun restore(@Path("id") id: String): Exercise

    @GET("api/v1/meta/muscle-groups")
    suspend fun muscleGroups(): List<Option>

    @GET("api/v1/meta/equipment")
    suspend fun equipment(): List<Option>
}
