package dev.gymtracker.app.dashboard

import retrofit2.http.GET
import retrofit2.http.Query

/** Datas em ISO (aaaa-mm-dd). */
interface StatsApi {

    @GET("api/v1/stats/summary")
    suspend fun summary(@Query("from") from: String, @Query("to") to: String): StatsSummary

    @GET("api/v1/stats/frequency")
    suspend fun perPeriod(
        @Query("granularity") granularity: String,
        @Query("from") from: String,
        @Query("to") to: String,
    ): PeriodSeries

    @GET("api/v1/stats/muscle-groups")
    suspend fun muscleGroups(@Query("from") from: String, @Query("to") to: String): List<MuscleGroupShare>

    @GET("api/v1/stats/progression")
    suspend fun progression(@Query("from") from: String, @Query("to") to: String, @Query("limit") limit: Int): List<ExerciseProgression>
}
