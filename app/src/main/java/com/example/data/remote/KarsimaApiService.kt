package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT

@JsonClass(generateAdapter = true)
data class RegisterRequestDto(
    val email: String,
    val password: String,
    val birthDateIso: String,
    val kvkkAccepted: Boolean,
    val deviceId: String
)

@JsonClass(generateAdapter = true)
data class LoginRequestDto(
    val email: String,
    val password: String,
    val deviceId: String
)

@JsonClass(generateAdapter = true)
data class GoogleLoginRequestDto(
    val idToken: String,
    val birthDateIso: String? = null,
    val kvkkAccepted: Boolean = false,
    val deviceId: String
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequestDto(
    val refreshToken: String,
    val deviceId: String
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAtMillis: Long,
    val emailVerified: Boolean,
    val profileComplete: Boolean
)

@JsonClass(generateAdapter = true)
data class VerifyEmailRequestDto(val email: String, val code: String)

@JsonClass(generateAdapter = true)
data class PasswordResetRequestDto(val email: String)

@JsonClass(generateAdapter = true)
data class PasswordResetConfirmRequestDto(val email: String, val code: String, val newPassword: String)

@JsonClass(generateAdapter = true)
data class LogoutRequestDto(val refreshToken: String)

@JsonClass(generateAdapter = true)
data class ActionResponseDto(val accepted: Boolean = false, val sent: Boolean = false, val verified: Boolean = false, val reset: Boolean = false)

@JsonClass(generateAdapter = true)
data class ProfileUpdateRequestDto(
    val username: String,
    val birthDateIso: String,
    val gender: String,
    val country: String,
    val city: String,
    val bio: String,
    val avatarUrl: String?,
    val interests: List<String>
)

@JsonClass(generateAdapter = true)
data class UserProfileDto(
    val id: String,
    val email: String,
    val username: String?,
    val birthDateIso: String,
    val gender: String,
    val country: String,
    val city: String,
    val bio: String,
    val avatarUrl: String?,
    val emailVerified: Boolean,
    val phoneVerified: Boolean,
    val status: String,
    val interests: List<String>
)

/**
 * Node.js + PostgreSQL backend REST API sözleşmesi (Section 4.1 & 6).
 * Harici sunucu URL'si (KARSIMA_API_BASE_URL) tanımlandığında uzak API ile senkronize çalışır.
 */
interface KarsimaApiService {
    @GET("api/v1/users/me")
    suspend fun getCurrentUser(@retrofit2.http.Header("Authorization") bearerToken: String): Response<UserProfileDto>

    @POST("api/v1/auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/resend-verification")
    suspend fun resendEmailVerification(@retrofit2.http.Header("Authorization") bearerToken: String): Response<ActionResponseDto>

    @POST("api/v1/auth/password-reset/request")
    suspend fun requestPasswordReset(@Body body: PasswordResetRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body body: PasswordResetConfirmRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(@retrofit2.http.Header("Authorization") bearerToken: String, @Body body: LogoutRequestDto): Response<Unit>

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleLoginRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/refresh")
    suspend fun refreshToken(@Body body: RefreshTokenRequestDto): Response<AuthResponseDto>

    @PUT("api/v1/users/me/profile")
    suspend fun updateProfile(
        @Header("Authorization") bearerToken: String,
        @Body body: ProfileUpdateRequestDto
    ): Response<UserProfileDto>

    @POST("api/v1/users/me/freeze")
    suspend fun freezeAccount(@Header("Authorization") bearerToken: String): Response<Unit>

    @DELETE("api/v1/users/me")
    suspend fun deleteAccount(@Header("Authorization") bearerToken: String): Response<Unit>
}
