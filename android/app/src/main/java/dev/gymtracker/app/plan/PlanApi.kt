package dev.gymtracker.app.plan

import dev.gymtracker.app.exercise.PageResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface PlanApi {

    @GET("api/v1/plans")
    suspend fun list(
        @Query("active") active: String,
        @Query("size") size: Int = 100,
    ): PageResponse<PlanSummary>

    @GET("api/v1/plans/{id}")
    suspend fun get(@Path("id") id: String): PlanDetail

    @POST("api/v1/plans")
    suspend fun create(@Body input: PlanInput): PlanDetail

    @PUT("api/v1/plans/{id}")
    suspend fun update(@Path("id") id: String, @Body input: PlanInput): PlanDetail

    @DELETE("api/v1/plans/{id}")
    suspend fun archive(@Path("id") id: String)

    @POST("api/v1/plans/{id}/restore")
    suspend fun restore(@Path("id") id: String): PlanDetail

    @POST("api/v1/plans/{id}/duplicate")
    suspend fun duplicate(@Path("id") id: String): PlanDetail

    @POST("api/v1/plans/{id}/exercises")
    suspend fun addItem(@Path("id") id: String, @Body input: PlanItemInput): PlanDetail

    @PUT("api/v1/plans/{id}/exercises/{itemId}")
    suspend fun updateItem(@Path("id") id: String, @Path("itemId") itemId: String, @Body input: PlanItemInput): PlanDetail

    @DELETE("api/v1/plans/{id}/exercises/{itemId}")
    suspend fun removeItem(@Path("id") id: String, @Path("itemId") itemId: String): PlanDetail

    @PUT("api/v1/plans/{id}/exercises/order")
    suspend fun reorder(@Path("id") id: String, @Body itemIds: List<String>): PlanDetail
}
