package dev.gymtracker.app.workout

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface SessionApi {

    @POST("api/v1/sessions")
    suspend fun start(@Body input: StartInput): SessionDetail

    /** 204 quando não há treino em andamento. */
    @GET("api/v1/sessions/current")
    suspend fun current(): Response<SessionDetail>

    @GET("api/v1/sessions/{id}")
    suspend fun get(@Path("id") id: String): SessionDetail

    @PATCH("api/v1/sessions/{id}")
    suspend fun updateNotes(@Path("id") id: String, @Body input: NotesInput): SessionDetail

    @POST("api/v1/sessions/{id}/finish")
    suspend fun finish(@Path("id") id: String): SessionDetail

    @POST("api/v1/sessions/{id}/cancel")
    suspend fun cancel(@Path("id") id: String): SessionDetail

    @POST("api/v1/sessions/{id}/exercises")
    suspend fun addExercise(@Path("id") id: String, @Body input: AddExerciseInput): SessionDetail

    @PATCH("api/v1/sessions/{id}/exercises/{entryId}")
    suspend fun updateEntry(@Path("id") id: String, @Path("entryId") entryId: String, @Body input: UpdateEntryInput): SessionDetail

    @DELETE("api/v1/sessions/{id}/exercises/{entryId}")
    suspend fun removeEntry(@Path("id") id: String, @Path("entryId") entryId: String): SessionDetail

    @POST("api/v1/sessions/{id}/exercises/{entryId}/sets")
    suspend fun addSet(@Path("id") id: String, @Path("entryId") entryId: String, @Body input: SetInput): SetResult

    @PUT("api/v1/sessions/{id}/exercises/{entryId}/sets/{setId}")
    suspend fun updateSet(
        @Path("id") id: String,
        @Path("entryId") entryId: String,
        @Path("setId") setId: String,
        @Body input: SetInput,
    ): SessionDetail

    @DELETE("api/v1/sessions/{id}/exercises/{entryId}/sets/{setId}")
    suspend fun removeSet(@Path("id") id: String, @Path("entryId") entryId: String, @Path("setId") setId: String): SessionDetail
}
