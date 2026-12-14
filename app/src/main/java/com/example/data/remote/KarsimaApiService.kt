package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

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
data class LogoutRequestDto(val refreshToken: String, val deviceId: String)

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

@JsonClass(generateAdapter = true)
data class CreateVoiceRoomRequestDto(
    val title: String,
    val topic: String = "",
    val category: String = "GENERAL",
    val capacity: Int,
    val pin: String? = null
)

@JsonClass(generateAdapter = true)
data class JoinVoiceRoomRequestDto(val pin: String? = null)

@JsonClass(generateAdapter = true)
data class VoiceRoomDto(
    val id: String,
    val title: String,
    val topic: String,
    val category: String,
    val hostId: String,
    val capacity: Int,
    val memberCount: Int,
    val isLocked: Boolean,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class VoiceRoomListResponseDto(val rooms: List<VoiceRoomDto>)

@JsonClass(generateAdapter = true)
data class LiveKitJoinDto(
    val url: String,
    val roomName: String,
    val token: String,
    val expiresAtMillis: Long
)

@JsonClass(generateAdapter = true)
data class VoiceRoomJoinResponseDto(
    val room: VoiceRoomDto,
    val liveKit: LiveKitJoinDto
)

@JsonClass(generateAdapter = true)
data class ReportUserRequestDto(val reason: String, val details: String = "")

@JsonClass(generateAdapter = true)
data class CreateMomentRequestDto(val body: String)

@JsonClass(generateAdapter = true)
data class MomentDto(
    val id: String,
    val authorId: String,
    val authorUsername: String?,
    val body: String,
    val likesCount: Int,
    val commentsCount: Int,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class MomentListResponseDto(val moments: List<MomentDto>)

@JsonClass(generateAdapter = true)
data class CreateMomentCommentRequestDto(val body: String)

@JsonClass(generateAdapter = true)
data class MomentCommentDto(
    val id: String, val postId: String, val userId: String,
    val username: String?, val body: String, val createdAt: String
)

@JsonClass(generateAdapter = true)
data class MomentCommentListResponseDto(val comments: List<MomentCommentDto>)

@JsonClass(generateAdapter = true)
data class FriendRequestDto(val userId: String, val username: String?, val createdAt: String)

@JsonClass(generateAdapter = true)
data class FriendRequestListResponseDto(val requests: List<FriendRequestDto>)

@JsonClass(generateAdapter = true)
data class SendDirectMessageRequestDto(val body: String)

@JsonClass(generateAdapter = true)
data class DirectMessageDto(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val body: String,
    val createdAt: String,
    val readAt: String?
)

@JsonClass(generateAdapter = true)
data class DirectMessageListResponseDto(val messages: List<DirectMessageDto>)

@JsonClass(generateAdapter = true)
data class FriendDto(val userId: String, val username: String?, val status: String)

@JsonClass(generateAdapter = true)
data class FriendListResponseDto(val friends: List<FriendDto>)


@JsonClass(generateAdapter = true)
data class AgencyCreateRequestDto(val name: String)

@JsonClass(generateAdapter = true)
data class AgencyAddMemberRequestDto(val userId: String, val role: String = "PUBLISHER")

@JsonClass(generateAdapter = true)
data class AgencyCommissionTierDto(val tier: String, val minDiamonds: String, val commissionRate: Int)

@JsonClass(generateAdapter = true)
data class PublisherWeeklyBonusPolicyDto(val bonusRate: Int, val minimumDiamonds: String, val thresholds: List<String>)

@JsonClass(generateAdapter = true)
data class AgencyPolicyResponseDto(
    val agencyCommission: List<AgencyCommissionTierDto>,
    val publisherWeeklyBonus: PublisherWeeklyBonusPolicyDto
)

@JsonClass(generateAdapter = true)
data class AgencyPeriodDto(
    val id: String, val startsAt: String, val endsAt: String, val totalDiamonds: String,
    val tier: String, val commissionRate: Int, val commissionDiamonds: String, val status: String
)

@JsonClass(generateAdapter = true)
data class PublisherWeeklyBonusDto(
    val id: String, val weekStartsAt: String, val weekEndsAt: String, val eligibleDiamonds: String,
    val bonusDiamonds: String, val isActivePublisher: Boolean, val status: String
)

@JsonClass(generateAdapter = true)
data class AgencyMembershipDto(val agencyId: String, val agencyName: String, val role: String, val joinedAt: String)

@JsonClass(generateAdapter = true)
data class AgencyDashboardDto(
    val membership: AgencyMembershipDto?,
    val agencyPeriods: List<AgencyPeriodDto>,
    val publisherWeeklyBonuses: List<PublisherWeeklyBonusDto>
)

/**
 * Node.js + PostgreSQL backend REST API sözleşmesi (Section 4.1 & 6).
 * Harici sunucu URL'si (KARSIMA_API_BASE_URL) tanımlandığında uzak API ile senkronize çalışır.
 */
interface KarsimaApiService {
    @GET("api/v1/agency/policies")
    suspend fun getAgencyPolicies(): Response<AgencyPolicyResponseDto>

    @GET("api/v1/agency/me")
    suspend fun getAgencyDashboard(@Header("Authorization") bearerToken: String): Response<AgencyDashboardDto>

    @POST("api/v1/agency")
    suspend fun createAgency(@Header("Authorization") bearerToken: String, @Body body: AgencyCreateRequestDto): Response<AgencyMembershipDto>

    @POST("api/v1/agency/{agencyId}/members")
    suspend fun addAgencyMember(@Header("Authorization") bearerToken: String, @Path("agencyId") agencyId: String, @Body body: AgencyAddMemberRequestDto): Response<ActionResponseDto>

    @GET("api/v1/users/me")
    suspend fun getCurrentUser(@retrofit2.http.Header("Authorization") bearerToken: String): Response<UserProfileDto>

    @GET("api/v1/moments")
    suspend fun listMoments(@Header("Authorization") bearerToken: String): Response<MomentListResponseDto>

    @POST("api/v1/moments")
    suspend fun createMoment(
        @Header("Authorization") bearerToken: String,
        @Body body: CreateMomentRequestDto
    ): Response<MomentDto>

    @GET("api/v1/moments/{postId}/comments")
    suspend fun listMomentComments(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<MomentCommentListResponseDto>

    @POST("api/v1/moments/{postId}/comments")
    suspend fun addMomentComment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Body body: CreateMomentCommentRequestDto
    ): Response<MomentCommentDto>

    @POST("api/v1/moments/{postId}/like")
    suspend fun likeMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<Unit>

    @retrofit2.http.DELETE("api/v1/moments/{postId}/like")
    suspend fun unlikeMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<Unit>

    @POST("api/v1/messages/{peerId}")
    suspend fun sendDirectMessage(
        @Header("Authorization") bearerToken: String,
        @Path("peerId") peerId: String,
        @Body body: SendDirectMessageRequestDto
    ): Response<DirectMessageDto>

    @GET("api/v1/messages/{peerId}")
    suspend fun getDirectMessages(
        @Header("Authorization") bearerToken: String,
        @Path("peerId") peerId: String
    ): Response<DirectMessageListResponseDto>

    @GET("api/v1/friends")
    suspend fun listFriends(@Header("Authorization") bearerToken: String): Response<FriendListResponseDto>

    @GET("api/v1/friends/requests")
    suspend fun listFriendRequests(@Header("Authorization") bearerToken: String): Response<FriendRequestListResponseDto>

    @POST("api/v1/friends/{peerId}/request")
    suspend fun requestFriend(
        @Header("Authorization") bearerToken: String,
        @Path("peerId") peerId: String
    ): Response<ActionResponseDto>

    @POST("api/v1/friends/{peerId}/accept")
    suspend fun acceptFriend(
        @Header("Authorization") bearerToken: String,
        @Path("peerId") peerId: String
    ): Response<ActionResponseDto>

    @POST("api/v1/reports/{targetUserId}")
    suspend fun reportUser(
        @Header("Authorization") bearerToken: String,
        @Path("targetUserId") targetUserId: String,
        @Body body: ReportUserRequestDto
    ): Response<ActionResponseDto>

    @GET("api/v1/rooms")
    suspend fun listVoiceRooms(@Header("Authorization") bearerToken: String): Response<VoiceRoomListResponseDto>

    @POST("api/v1/rooms")
    suspend fun createVoiceRoom(
        @Header("Authorization") bearerToken: String,
        @Body body: CreateVoiceRoomRequestDto
    ): Response<VoiceRoomDto>

    @POST("api/v1/rooms/{roomId}/join")
    suspend fun joinVoiceRoom(
        @Header("Authorization") bearerToken: String,
        @Path("roomId") roomId: String,
        @Body body: JoinVoiceRoomRequestDto
    ): Response<VoiceRoomJoinResponseDto>

    @retrofit2.http.DELETE("api/v1/rooms/{roomId}")
    suspend fun closeVoiceRoom(
        @Header("Authorization") bearerToken: String,
        @Path("roomId") roomId: String
    ): Response<Unit>

    @POST("api/v1/rooms/{roomId}/leave")
    suspend fun leaveVoiceRoom(
        @Header("Authorization") bearerToken: String,
        @Path("roomId") roomId: String
    ): Response<Unit>

    @POST("api/v1/auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/resend-verification")
    suspend fun resendEmailVerification(@retrofit2.http.Header("Authorization") bearerToken: String): Response<ActionResponseDto>

    @POST("api/v1/auth/password-reset/request")
    suspend fun requestPasswordReset(@Body body: PasswordResetRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body body: PasswordResetConfirmRequestDto): Response<ActionResponseDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequestDto): Response<Unit>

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
