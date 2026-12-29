package dev.gymtracker.app.core.network

import kotlinx.serialization.Serializable

/**
 * Corpo de erro RFC 9457 (`application/problem+json`) devolvido pela API.
 * `code` identifica regras de negócio (ex.: `exercise-name-taken`); `errors` traz os erros por campo.
 */
@Serializable
data class Problem(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val code: String? = null,
    val errors: Map<String, String> = emptyMap(),
)

/** Falhas de chamada à API, já classificadas para a interface. */
sealed class ApiError(message: String?, cause: Throwable? = null) : Exception(message, cause) {

    /** Sem resposta do servidor: sem rede, servidor parado, timeout. */
    class Network(cause: Throwable) : ApiError(cause.message, cause)

    /** Credenciais ausentes ou inválidas (401). */
    data object Unauthorized : ApiError("Não autorizado") {
        private fun readResolve(): Any = Unauthorized
    }

    /** Resposta HTTP de erro; `problem` é nulo se o corpo não for problem+json. */
    class Http(val status: Int, val problem: Problem?) : ApiError(problem?.detail ?: "HTTP $status")

    /** Resposta inesperada (ex.: JSON incompatível). */
    class Unexpected(cause: Throwable) : ApiError(cause.message, cause)
}

/** Mensagem em português para exibir ao usuário. */
fun ApiError.userMessage(): String = when (this) {
    is ApiError.Network -> "Sem conexão com o servidor. Verifique se a API está rodando e, no Android 17+, se o app tem a permissão de dispositivos na rede local."
    ApiError.Unauthorized -> "Usuário ou senha da API inválidos."
    is ApiError.Http -> problem?.detail ?: when (status) {
        404 -> "Não encontrado."
        in 500..599 -> "Erro no servidor ($status)."
        else -> "Erro na requisição ($status)."
    }
    is ApiError.Unexpected -> "Resposta inesperada do servidor."
}

/** Mensagem para qualquer falha devolvida por um repositório. */
fun messageFor(error: Throwable): String =
    (error as? ApiError)?.userMessage() ?: "Erro inesperado: ${error.message}"
