package dev.gymtracker.app.history

import dev.gymtracker.app.exercise.PageResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface HistoryApi {

    @GET("api/v1/sessions")
    suspend fun sessions(
        @Query("planId") planId: String?,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): PageResponse<SessionSummary>

    @GET("api/v1/sessions/{id}/comparison")
    suspend fun comparison(@Path("id") id: String): SessionComparison

    /** `from` em ISO (aaaa-mm-dd); nulo = desde o início. */
    @GET("api/v1/exercises/{id}/history")
    suspend fun exerciseHistory(@Path("id") id: String, @Query("from") from: String?): List<ExerciseHistoryPoint>

    @GET("api/v1/exercises/{id}/records")
    suspend fun records(@Path("id") id: String): ExerciseRecords
}
