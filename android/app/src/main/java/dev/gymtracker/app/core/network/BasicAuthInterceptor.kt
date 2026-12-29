package dev.gymtracker.app.core.network

import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.Response

/** MVP (decisão D2): usuário único autenticado por HTTP Basic em todas as requisições. */
class BasicAuthInterceptor(username: String, password: String) : Interceptor {

    private val header = Credentials.basic(username, password, Charsets.UTF_8)

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("Authorization", header).build())
}
