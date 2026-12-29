package dev.gymtracker.app.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gymtracker.app.BuildConfig
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun apiConfig() = ApiConfig(
        baseUrl = BuildConfig.API_BASE_URL,
        username = BuildConfig.API_USERNAME,
        password = BuildConfig.API_PASSWORD,
    )

    @Provides
    @Singleton
    fun json() = Json {
        ignoreUnknownKeys = true // a API pode ganhar campos novos sem quebrar o app
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun okHttpClient(config: ApiConfig): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(BasicAuthInterceptor(config.username, config.password))
        // Mensagens de validação da API em português
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept-Language", "pt-BR").build())
        }
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                    },
                )
            }
        }
        .build()

    @Provides
    @Singleton
    fun retrofit(config: ApiConfig, client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(config.baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
