package dev.gymtracker.app.core.network

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/** Executa chamadas Retrofit convertendo qualquer falha em [ApiError]. */
@Singleton
class ApiCaller @Inject constructor(private val json: Json) {

    suspend fun <T> call(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        Result.failure(toApiError(e))
    } catch (e: IOException) {
        Result.failure(ApiError.Network(e))
    } catch (e: SerializationException) {
        Result.failure(ApiError.Unexpected(e))
    } catch (e: IllegalArgumentException) {
        Result.failure(ApiError.Unexpected(e))
    }

    private fun toApiError(e: HttpException): ApiError {
        if (e.code() == 401) return ApiError.Unauthorized
        val body = e.response()?.errorBody()?.string()
        val problem = body?.let { runCatching { json.decodeFromString<Problem>(it) }.getOrNull() }
        return ApiError.Http(e.code(), problem)
    }
}
