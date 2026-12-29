package dev.gymtracker.app.core.network

/** Endereço e credenciais da API, definidos por variante de build (ver app/build.gradle.kts). */
data class ApiConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
)
