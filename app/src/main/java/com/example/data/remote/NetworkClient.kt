package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.SessionDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

sealed interface BackendConnectionStatus {
    data class Configured(val baseUrl: String) : BackendConnectionStatus
    data class Unconfigured(val reasonTr: String) : BackendConnectionStatus
}

class BackendUnavailableException(
    message: String = "Sunucu adresi (KARSIMA_API_BASE_URL) yapılandırılmadı. Bu işlem sunucu doğrulaması gerektirir."
) : IllegalStateException(message)

/**
 * Güvenli Retrofit/OkHttp ağ istemcisi:
 * - Authorization başlıklarını ve gizli bilgileri loglamaz.
 * - Base URL tanımlı değilse veya yer tutucu ise sahte 200 OK üretmez; açıkça BackendUnavailable döndürür.
 * - 401 yanıtında refresh token akışı için Authenticator içerir.
 */
object NetworkClient {
    fun resolveBaseUrl(rawUrl: String = BuildConfig.KARSIMA_API_BASE_URL): String? =
        BackendUrlPolicy.resolve(rawUrl, BuildConfig.DEBUG)

    fun getConnectionStatus(): BackendConnectionStatus {
        val url = resolveBaseUrl()
        return if (url == null) {
            BackendConnectionStatus.Unconfigured(
                "Uzak backend adresi (KARSIMA_API_BASE_URL) tanımlı değil. Finansal, moderasyon ve yetki işlemleri sunucu bağlantısı olmadan onaylanmaz."
            )
        } else {
            BackendConnectionStatus.Configured(url)
        }
    }

    fun createApiService(sessionDataStore: SessionDataStore): KarsimaApiService? {
        val baseUrl = resolveBaseUrl() ?: return null
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

        val logging = HttpLoggingInterceptor().apply {
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("X-Device-Id")
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }

        val authInterceptor = Interceptor { chain ->
            val session = runBlocking { sessionDataStore.sessionFlow.first() }
            val original = chain.request()
            val builder = original.newBuilder()
            if (original.header("Authorization").isNullOrBlank() && !session.accessToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer ${session.accessToken}")
            }
            if (session.deviceId.isNotBlank()) {
                builder.header("X-Device-Id", session.deviceId)
            }
            chain.proceed(builder.build())
        }

        val tokenAuthenticator = TokenRefreshAuthenticator(baseUrl, moshi, sessionDataStore)

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .authenticator(tokenAuthenticator)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(KarsimaApiService::class.java)
    }

    private class TokenRefreshAuthenticator(
        private val baseUrl: String,
        private val moshi: Moshi,
        private val sessionDataStore: SessionDataStore
    ) : Authenticator {
        private val refreshClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        // OkHttp may invoke authenticate concurrently for several 401 responses.
        // Serialize refresh-token rotation so only one request can consume the token.
        private val refreshLock = Any()

        private val refreshService: KarsimaApiService by lazy {
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(refreshClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(KarsimaApiService::class.java)
        }

        override fun authenticate(route: Route?, response: Response): Request? =
            synchronized(refreshLock) {
                if (responseCount(response) >= 2) return@synchronized null

                val session = runBlocking { sessionDataStore.sessionFlow.first() }
                val refreshToken = session.refreshToken ?: return@synchronized null
                if (session.deviceId.isBlank()) return@synchronized null

                // Another 401 may already have refreshed the session while this response waited.
                // Reuse the newer access token instead of rotating the refresh token a second time.
                val failedAuthorization = response.request.header("Authorization")
                val currentAuthorization = session.accessToken?.let { "Bearer $it" }
                if (!currentAuthorization.isNullOrBlank() &&
                    currentAuthorization != failedAuthorization
                ) {
                    return@synchronized response.request.newBuilder()
                        .header("Authorization", currentAuthorization)
                        .build()
                }

                val refreshResp = runBlocking {
                    runCatching {
                        refreshService.refreshToken(
                            RefreshTokenRequestDto(refreshToken = refreshToken, deviceId = session.deviceId)
                        )
                    }.getOrNull()
                } ?: return@synchronized null

                if (!refreshResp.isSuccessful) return@synchronized null
                val dto = refreshResp.body() ?: return@synchronized null
                runBlocking {
                    sessionDataStore.saveSession(
                        com.example.domain.model.SessionTokens(
                            userId = dto.userId,
                            accessToken = dto.accessToken,
                            refreshToken = dto.refreshToken,
                            accessExpiresAtMillis = dto.accessExpiresAtMillis,
                            deviceId = session.deviceId
                        )
                    )
                }
                response.request.newBuilder()
                    .header("Authorization", "Bearer ${dto.accessToken}")
                    .build()
            }

        private fun responseCount(response: Response): Int {
            var count = 1
            var prior = response.priorResponse
            while (prior != null) {
                count++
                prior = prior.priorResponse
            }
            return count
        }
    }
}
