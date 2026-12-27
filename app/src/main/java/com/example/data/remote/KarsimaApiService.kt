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
import retrofit2.http.Query


@JsonClass(generateAdapter = true)
data class MediaPresignRequestDto(
    val mimeType: String,
    val sizeBytes: Long
)

@JsonClass(generateAdapter = true)
data class MediaPresignResponseDto(
    val assetId: String,
    val uploadUrl: String,
    val method: String,
    val requiredHeaders: Map<String, String>,
    val expiresInSeconds: Int
)

@JsonClass(generateAdapter = true)
data class MediaCompleteResponseDto(
    val assetId: String,
    val status: String,
    val mimeType: String? = null,
    val sizeBytes: Long? = null
)

@JsonClass(generateAdapter = true)
data class MomentCreateRequestDto(
    val body: String = "",
    val mediaAssetId: String? = null,
    val activeRoomId: String? = null
)

@JsonClass(generateAdapter = true)
data class MomentPostDto(
    val id: String,
    val authorId: String,
    val actorRef: String? = null,
    val authorUsername: String?,
    val authorCity: String = "",
    val body: String,
    val mediaAssetId: String? = null,
    val activeRoomId: String? = null,
    val isLikedByMe: Boolean = false,
    val likesCount: Int,
    val commentsCount: Int,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class MomentFeedResponseDto(val moments: List<MomentPostDto>)

@JsonClass(generateAdapter = true)
data class MomentCommentCreateRequestDto(val body: String)

@JsonClass(generateAdapter = true)
data class MomentReportRequestDto(val reason: String, val details: String = "")

@JsonClass(generateAdapter = true)
data class BlockedPeerDto(val userId: String, val username: String?, val createdAt: String, val city: String = "", val country: String = "Türkiye", val actorRef: String? = null)

@JsonClass(generateAdapter = true)
data class BlockListResponseDto(val blocks: List<BlockedPeerDto>)

@JsonClass(generateAdapter = true)
data class MomentCommentDto(
    val id: String,
    val postId: String,
    val userId: String,
    val actorRef: String? = null,
    val username: String?,
    val body: String,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class MomentCommentsResponseDto(val comments: List<MomentCommentDto>)

@JsonClass(generateAdapter = true)
data class SocialActorMessageDto(
    val id: String,
    val direction: String,
    val body: String,
    val createdAt: String,
    val readAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SocialActorMessagesResponseDto(val messages: List<SocialActorMessageDto>)

@JsonClass(generateAdapter = true)
data class SocialActorMessageCreateRequestDto(val body: String)

@JsonClass(generateAdapter = true)
data class SocialActorReportRequestDto(val reason: String, val details: String = "")

@JsonClass(generateAdapter = true)
data class ActorFriendDto(
    val actorRef: String,
    val username: String?,
    val status: String,
    val city: String = "",
    val country: String = "TR"
)

@JsonClass(generateAdapter = true)
data class ActorFriendListResponseDto(val friends: List<ActorFriendDto>)

@JsonClass(generateAdapter = true)
data class ActorFriendRequestDto(
    val actorRef: String,
    val username: String?,
    val createdAt: String,
    val city: String = "",
    val country: String = "TR"
)

@JsonClass(generateAdapter = true)
data class ActorFriendRequestsResponseDto(val requests: List<ActorFriendRequestDto>)
@JsonClass(generateAdapter = true)
data class PushDeviceTokenRequestDto(val token: String, val platform: String = "ANDROID")

@JsonClass(generateAdapter = true)
data class DirectCallInviteCreateRequestDto(val mode: String = "AUDIO")
@JsonClass(generateAdapter = true)
data class DirectCallInviteDto(val id: String, val callerRef: String? = null, val displayName: String? = null, val mode: String = "AUDIO", val status: String? = null, val createdAt: String? = null, val expiresAt: String? = null)
@JsonClass(generateAdapter = true)
data class DirectCallInviteStatusDto(val id: String, val status: String, val mode: String = "AUDIO", val createdAt: String? = null, val expiresAt: String? = null)
@JsonClass(generateAdapter = true)
data class DirectCallInvitesResponseDto(val invites: List<DirectCallInviteDto> = emptyList())
@JsonClass(generateAdapter = true)
data class DirectCallInviteResponseRequestDto(val decision: String)
@JsonClass(generateAdapter = true)
data class DirectCallMediaTokenDto(val url: String, val roomName: String, val token: String, val expiresAtMillis: Long, val audioOnly: Boolean = true)

@JsonClass(generateAdapter = true)
data class SocialActorActionResponseDto(
    val sent: Boolean? = null,
    val accepted: Boolean? = null,
    val blocked: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class DiscoveryUserDto(
    val actorRef: String,
    val username: String?,
    val bio: String = "",
    val gender: String = "UNSPECIFIED",
    val city: String = "",
    val country: String = "TR",
    val interests: List<String> = emptyList(),
    val age: Int? = null,
    val avatarAssetId: String? = null
)

@JsonClass(generateAdapter = true)
data class DiscoveryUsersResponseDto(val users: List<DiscoveryUserDto>, val page: Int, val limit: Int)

@JsonClass(generateAdapter = true)
data class DiscoverySwipeRequestDto(val actorRef: String, val action: String)

@JsonClass(generateAdapter = true)
data class DiscoverySwipeResponseDto(
    val action: String,
    val matched: Boolean,
    val matchedAt: String? = null,
    val actorRef: String? = null
)

@JsonClass(generateAdapter = true)
data class DiscoveryMatchDto(
    val actorRef: String,
    val username: String?,
    val age: Int? = null,
    val city: String = "",
    val country: String = "TR",
    val avatarAssetId: String? = null,
    val matchedAt: String
)

@JsonClass(generateAdapter = true)
data class DiscoveryMatchesResponseDto(val matches: List<DiscoveryMatchDto>)


@JsonClass(generateAdapter = true)
data class MediaAssetAttachRequestDto(val assetId: String)

@JsonClass(generateAdapter = true)
data class MediaAssetAttachResponseDto(val avatarAssetId: String)

@JsonClass(generateAdapter = true)
data class MediaUrlResponseDto(
    val assetId: String,
    val url: String,
    val expiresInSeconds: Int
)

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
data class VerifyEmailRequestDto(val email: String, val code: String)
@JsonClass(generateAdapter = true)
data class PasswordResetRequestDto(val email: String)
@JsonClass(generateAdapter = true)
data class PasswordResetConfirmRequestDto(val email: String, val code: String, val newPassword: String)
@JsonClass(generateAdapter = true)
data class LogoutRequestDto(val refreshToken: String, val deviceId: String)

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
data class ProfileUpdateRequestDto(
    val username: String,
    val birthDateIso: String,
    val gender: String,
    val country: String,
    val city: String,
    val bio: String,
    val avatarUrl: String?,
    val interests: List<String>,
    val avatarAssetId: String? = null
)

@JsonClass(generateAdapter = true)
data class PublicProfileDto(
    val displayName: String,
    val city: String,
    val country: String,
    val bio: String,
    val avatarAssetId: String?,
    val age: Int?,
    val charmLevelVisible: Boolean,
    val publisherBadgeVisible: Boolean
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
    val avatarAssetId: String? = null,
    val emailVerified: Boolean,
    val phoneVerified: Boolean,
    val status: String,
    val interests: List<String>
)

@JsonClass(generateAdapter = true)
data class WalletSnapshotDto(
    val userId: String,
    val coinBalance: Long,
    val diamondBalance: Long,
    val vipTier: String,
    val vipExpiresAtMillis: Long?
)

@JsonClass(generateAdapter = true)
data class WalletTransactionDto(
    val id: String,
    val type: String,
    val category: String,
    val status: String,
    val amount: Long,
    val description: String,
    val referenceCode: String?,
    val createdAtMillis: Long
)

@JsonClass(generateAdapter = true)
data class WithdrawalRequestDto(
    val ibanOrAccount: String,
    val diamondsAmount: Long
)

@JsonClass(generateAdapter = true)
data class PlayPurchaseVerifyRequestDto(
    val productId: String,
    val purchaseToken: String,
    val orderId: String?,
    val packageName: String
)

@JsonClass(generateAdapter = true)
data class PlayPurchaseVerifyResponseDto(
    val verified: Boolean,
    val transactionId: String,
    val newCoinBalance: Long?,
    val vipTier: String?,
    val vipExpiresAtMillis: Long?,
    val vipAutoRenewing: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class VoiceRoomCreateRequestDto(
    val title: String,
    val topic: String,
    val category: String,
    val capacity: Int,
    val pin: String? = null
)

@JsonClass(generateAdapter = true)
data class VoiceRoomJoinRequestDto(val pin: String? = null)

@JsonClass(generateAdapter = true)
data class VoiceRoomJoinLiveKitDto(
    val url: String,
    val roomName: String,
    val token: String,
    val expiresAtMillis: Long
)

@JsonClass(generateAdapter = true)
data class VoiceRoomJoinResponseDto(
    val room: VoiceRoomListItemDto,
    val liveKit: VoiceRoomJoinLiveKitDto,
    val grantedRole: String,
    val canPublishAudio: Boolean,
    val seatIndex: Int?
)

@JsonClass(generateAdapter = true)
data class VoiceRoomListItemDto(
    val id: String,
    val title: String,
    val topic: String = "",
    val category: String = "GENERAL",
    val hostId: String,
    val capacity: Int,
    val memberCount: Int,
    val isLocked: Boolean = false,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class VoiceRoomParticipantDto(
    val participantKey: String,
    val displayName: String,
    val role: String,
    val seatIndex: Int?,
    val joinedAt: String,
    val isMuted: Boolean = false
)

@JsonClass(generateAdapter = true)
data class VoiceRoomParticipantsResponseDto(
    val roomId: String,
    val participants: List<VoiceRoomParticipantDto>
)

@JsonClass(generateAdapter = true)
data class RoomModerationRequestDto(
    val participantKey: String,
    val reason: String = "",
    val muted: Boolean? = null,
    val durationHours: Int? = null
)

@JsonClass(generateAdapter = true)
data class RoomModeratorRequestDto(
    val participantKey: String,
    val moderator: Boolean,
    val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class RoomUnbanRequestDto(val actionId: String)

@JsonClass(generateAdapter = true)
data class RoomModerationActionDto(
    val id: String,
    val participantKey: String,
    val action: String,
    val reason: String,
    val createdAt: String,
    val expiresAt: String? = null,
    val revokedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class RoomBanResponseDto(
    val accepted: Boolean,
    val actionId: String,
    val expiresAt: String? = null
)

@JsonClass(generateAdapter = true)
data class RoomModerationActionsResponseDto(val actions: List<RoomModerationActionDto>)

@JsonClass(generateAdapter = true)
data class VoiceRoomListResponseDto(val rooms: List<VoiceRoomListItemDto>)

@JsonClass(generateAdapter = true)
data class RoomLiveKitTokenRequestDto(
    val roomId: String,
    val requestedRole: String
)

@JsonClass(generateAdapter = true)
data class RoomLiveKitTokenResponseDto(
    val roomId: String,
    val serverUrl: String,
    val participantToken: String,
    val grantedRole: String,
    val canPublishAudio: Boolean,
    val expiresAtMillis: Long,
    val seatIndex: Int? = null
)

@JsonClass(generateAdapter = true)
data class SeatAuthorityActionRequestDto(
    val targetUserId: String? = null,
    val participantKey: String? = null,
    val seatIndex: Int?,
    val reason: String? = null
)

@JsonClass(generateAdapter = true)
data class RoomParticipantKeyResponseDto(
    val participantKey: String
)

@JsonClass(generateAdapter = true)
data class SeatAuthorityActionResponseDto(
    val accepted: Boolean,
    val participantKey: String? = null,
    val seatIndex: Int? = null
)

@JsonClass(generateAdapter = true)
data class ResolveRoomParticipantKeyRequestDto(
    val targetUserId: String
)

@JsonClass(generateAdapter = true)
data class RoomGiftRequestDto(
    val recipientId: String,
    val giftType: String
)

@JsonClass(generateAdapter = true)
data class RoomGiftResponseDto(
    val duplicate: Boolean,
    val giftId: String,
    val coinCost: String,
    val diamondReward: String,
    val senderCoinBalance: String,
    val recipientDiamondBalance: String
)

@JsonClass(generateAdapter = true)
data class AgencyTierPolicyDto(
    val grade: String,
    val commissionPercent: Int,
    val minWeeklyDiamonds: Long
)

@JsonClass(generateAdapter = true)
data class WeeklyBonusThresholdDto(
    val stepIndex: Int,
    val requiredDiamonds: Long,
    val rewardLabel: String,
    val isReached: Boolean
)

@JsonClass(generateAdapter = true)
data class WeeklyBonusStateDto(
    val periodId: String,
    val periodLabel: String,
    val currentWeekDiamonds: Long,
    val maxBonusPercent: Int,
    val claimableBonusDiamonds: Long,
    val thresholds: List<WeeklyBonusThresholdDto>
)

@JsonClass(generateAdapter = true)
data class ClaimNonceRequestDto(
    val claimNonce: String
)

@JsonClass(generateAdapter = true)
data class MiniGamePlayRequestDto(
    val gameId: String,
    val choiceLabel: String,
    val requestNonce: String
)

@JsonClass(generateAdapter = true)
data class ProgressionSnapshotDto(
    val wealthXp: String,
    val charmXp: String,
    val hiddenIdentityUnlocked: Boolean,
    val hiddenIdentityEnabled: Boolean
)

@JsonClass(generateAdapter = true)
data class HiddenIdentityUpdateRequestDto(val enabled: Boolean)

@JsonClass(generateAdapter = true)
data class PrivacySettingsDto(
    val anonymousEverywhere: Boolean? = null,
    val anonymousLeaderboard: Boolean? = null,
    val invisibleRoomEntry: Boolean? = null,
    val hideWinnerNotifications: Boolean? = null,
    val protectProfile: Boolean? = null,
    val hideAge: Boolean? = null,
    val messageCloudSyncEnabled: Boolean? = null,
    val hideCharmLevel: Boolean? = null,
    val hidePublisherBadge: Boolean? = null,
    val hideProfileViewHistory: Boolean? = null,
    val disableGreeting: Boolean? = null
)

/**
 * Node.js / REST backend sözleşmesi.
 * KARSIMA_API_BASE_URL tanımlı değilken uzak onay çağrıları sahte 200 OK üretmez.
 */

@JsonClass(generateAdapter = true)
data class AgencyCommissionRowDto(val id: String, val periodKey: String, val kind: String, val sourceAgency: AgencyCommissionAgencyDto, val beneficiaryAgency: AgencyCommissionAgencyDto, val eligibleDiamonds: String, val rateBps: Int, val commissionDiamonds: String, val status: String, val createdAt: String)
@JsonClass(generateAdapter = true)
data class AgencyCommissionAgencyDto(val id: String, val name: String, val hierarchyRole: String)
@JsonClass(generateAdapter = true)
data class AgencyCommissionListDto(val agencyId: String, val periodKey: String?, val commissions: List<AgencyCommissionRowDto>)
@JsonClass(generateAdapter = true)
data class CoinBankMovementDto(val id: String, val type: String, val direction: String, val amountCoins: String, val amountMinor: String? = null, val currency: String? = null, val creditedCoins: String? = null, val creditedDiamonds: String? = null, val conversionRateBps: Int? = null, val status: String, val actorUserId: String? = null, val reviewedByUserId: String? = null, val senderUserId: String? = null, val recipientUserId: String? = null, val dealerUserId: String? = null, val customerUserId: String? = null, val createdAt: String, val reviewedAt: String? = null)
@JsonClass(generateAdapter = true)
data class CoinBankMovementsResponseDto(val agencyId: String, val limit: Int, val coinBalance: String, val inventoryUpdatedAt: String?, val movements: List<CoinBankMovementDto>)

interface KarsimaApiService {
    @POST("api/v1/push/devices")
    suspend fun registerPushDevice(@Body body: PushDeviceTokenRequestDto): Response<Unit>

    @retrofit2.http.HTTP(method = "DELETE", path = "api/v1/push/devices", hasBody = true)
    suspend fun unregisterPushDevice(@Body body: PushDeviceTokenRequestDto): Response<Unit>

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleLoginRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/refresh")
    suspend fun refreshToken(@Body body: RefreshTokenRequestDto): Response<AuthResponseDto>

    @POST("api/v1/auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequestDto): Response<Unit>

    @POST("api/v1/auth/resend-verification")
    suspend fun resendEmailVerification(@Header("Authorization") bearerToken: String): Response<Unit>

    @POST("api/v1/auth/password-reset/request")
    suspend fun requestPasswordReset(@Body body: PasswordResetRequestDto): Response<Unit>

    @POST("api/v1/auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body body: PasswordResetConfirmRequestDto): Response<Unit>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequestDto): Response<Unit>


    @GET("api/v1/progression/me")
    suspend fun fetchMyProgression(
        @Header("Authorization") bearerToken: String
    ): Response<ProgressionSnapshotDto>

    @PUT("api/v1/progression/me/hidden-identity")
    suspend fun updateHiddenIdentity(
        @Header("Authorization") bearerToken: String,
        @Body body: HiddenIdentityUpdateRequestDto
    ): Response<ProgressionSnapshotDto>

    @GET("api/v1/discover")
    suspend fun fetchDiscoveryUsers(
        @Header("Authorization") bearerToken: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("gender") gender: String? = null,
        @Query("country") country: String? = null,
        @Query("city") city: String? = null,
        @Query("interest") interest: String? = null,
        @Query("minAge") minAge: Int? = null,
        @Query("maxAge") maxAge: Int? = null
    ): Response<DiscoveryUsersResponseDto>

    @POST("api/v1/discover/swipes")
    suspend fun submitDiscoverySwipe(
        @Header("Authorization") bearerToken: String,
        @Body body: DiscoverySwipeRequestDto
    ): Response<DiscoverySwipeResponseDto>

    @GET("api/v1/discover/matches")
    suspend fun fetchDiscoveryMatches(
        @Header("Authorization") bearerToken: String
    ): Response<DiscoveryMatchesResponseDto>

    @GET("api/v1/social/actors/{actorRef}/profile")
    suspend fun fetchPublicProfileByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<PublicProfileDto>

    @GET("api/v1/social/actors/{actorRef}/messages")
    suspend fun fetchMessagesByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorMessagesResponseDto>

    @POST("api/v1/social/actors/{actorRef}/messages")
    suspend fun sendMessageByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String,
        @Body body: SocialActorMessageCreateRequestDto
    ): Response<SocialActorMessageDto>

    @POST("api/v1/social/actors/{actorRef}/friend-request")
    suspend fun sendFriendRequestByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorActionResponseDto>

    @POST("api/v1/social/actors/{actorRef}/friend-accept")
    suspend fun acceptFriendRequestByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorActionResponseDto>

    @POST("api/v1/social/actors/{actorRef}/friend-decline")
    suspend fun declineFriendRequestByActorRef(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorActionResponseDto>

    @POST("api/v1/social/actors/{actorRef}/block")
    suspend fun blockActorByReference(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorActionResponseDto>

    @DELETE("api/v1/social/actors/{actorRef}/block")
    suspend fun unblockActorByReference(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String
    ): Response<SocialActorActionResponseDto>

    @POST("api/v1/social/actors/{actorRef}/report")
    suspend fun reportActorByReference(
        @Header("Authorization") bearerToken: String,
        @Path("actorRef", encoded = true) actorRef: String,
        @Body body: SocialActorReportRequestDto
    ): Response<SocialActorActionResponseDto>

    @GET("api/v1/profiles/{userId}")
    suspend fun fetchPublicProfile(
        @Header("Authorization") bearerToken: String,
        @Path("userId") userId: String
    ): Response<PublicProfileDto>

    @GET("api/v1/privacy/me")
    suspend fun fetchPrivacySettings(@Header("Authorization") bearerToken: String): Response<PrivacySettingsDto>

    @retrofit2.http.PATCH("api/v1/privacy/me")
    suspend fun updatePrivacySettings(
        @Header("Authorization") bearerToken: String,
        @Body body: PrivacySettingsDto
    ): Response<PrivacySettingsDto>

    @GET("api/v1/users/me")
    suspend fun getCurrentUser(
        @Header("Authorization") bearerToken: String
    ): Response<UserProfileDto>

    @PUT("api/v1/users/me/profile")
    suspend fun updateProfile(
        @Header("Authorization") bearerToken: String,
        @Body body: ProfileUpdateRequestDto
    ): Response<UserProfileDto>

    @POST("api/v1/users/me/freeze")
    suspend fun freezeAccount(@Header("Authorization") bearerToken: String): Response<Unit>

    @DELETE("api/v1/users/me")
    suspend fun deleteAccount(@Header("Authorization") bearerToken: String): Response<Unit>

    // --- Cüzdan, Ödeme & Play Billing Doğrulama ---
    @GET("api/v1/wallet")
    suspend fun fetchWallet(): Response<WalletSnapshotDto>

    @GET("api/v1/wallet/transactions")
    suspend fun fetchWalletTransactions(
        @Query("category") category: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<List<WalletTransactionDto>>

    @POST("api/v1/wallet/withdrawals")
    suspend fun requestWithdrawal(
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: WithdrawalRequestDto
    ): Response<WalletTransactionDto>

    @POST("api/v1/billing/play/verify")
    suspend fun verifyPlayPurchase(
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: PlayPurchaseVerifyRequestDto
    ): Response<PlayPurchaseVerifyResponseDto>


    // --- Güvenli medya yükleme ---
    @POST("api/v1/media/presign")
    suspend fun createMediaUpload(@Header("Authorization") bearerToken: String, @Body body: MediaPresignRequestDto): Response<MediaPresignResponseDto>

    @POST("api/v1/media/{assetId}/complete")
    suspend fun completeMediaUpload(@Header("Authorization") bearerToken: String, @Path("assetId") assetId: String): Response<MediaCompleteResponseDto>

    @GET("api/v1/media/{assetId}/url")
    suspend fun getMediaUrl(@Header("Authorization") bearerToken: String, @Path("assetId") assetId: String): Response<MediaUrlResponseDto>

    @POST("api/v1/social/actors/{actorRef}/call-invites")
    suspend fun createActorCallInvite(@Header("Authorization") bearerToken: String, @Path(value = "actorRef", encoded = true) actorRef: String, @Body body: DirectCallInviteCreateRequestDto): Response<DirectCallInviteDto>

    @GET("api/v1/social/call-invites/incoming")
    suspend fun fetchIncomingCallInvites(@Header("Authorization") bearerToken: String): Response<DirectCallInvitesResponseDto>

    @POST("api/v1/social/call-invites/{inviteId}/respond")
    suspend fun respondToCallInvite(@Header("Authorization") bearerToken: String, @Path("inviteId") inviteId: String, @Body body: DirectCallInviteResponseRequestDto): Response<DirectCallInviteDto>

    @GET("api/v1/social/call-invites/{inviteId}")
    suspend fun fetchDirectCallInviteStatus(@Header("Authorization") bearerToken: String, @Path("inviteId") inviteId: String): Response<DirectCallInviteStatusDto>

    @POST("api/v1/social/call-invites/{inviteId}/media-token")
    suspend fun fetchDirectCallMediaToken(@Header("Authorization") bearerToken: String, @Path("inviteId") inviteId: String): Response<DirectCallMediaTokenDto>

    @POST("api/v1/social/call-invites/{inviteId}/end")
    suspend fun endDirectCall(@Header("Authorization") bearerToken: String, @Path("inviteId") inviteId: String): Response<Unit>

    @POST("api/v1/social/call-invites/{inviteId}/cancel")
    suspend fun cancelCallInvite(@Header("Authorization") bearerToken: String, @Path("inviteId") inviteId: String): Response<Unit>

    @GET("api/v1/friends")
    suspend fun fetchActorFriends(
        @Header("Authorization") bearerToken: String
    ): Response<ActorFriendListResponseDto>

    @GET("api/v1/friends/requests")
    suspend fun fetchActorFriendRequests(
        @Header("Authorization") bearerToken: String
    ): Response<ActorFriendRequestsResponseDto>

    @GET("api/v1/blocks")
    suspend fun fetchBlockedUsers(@Header("Authorization") bearerToken: String): Response<BlockListResponseDto>

    @POST("api/v1/blocks/{targetUserId}")
    suspend fun blockUser(
        @Header("Authorization") bearerToken: String,
        @Path("targetUserId") targetUserId: String
    ): Response<Unit>

    @DELETE("api/v1/blocks/{targetUserId}")
    suspend fun unblockUser(
        @Header("Authorization") bearerToken: String,
        @Path("targetUserId") targetUserId: String
    ): Response<Unit>

    @GET("api/v1/moments")
    suspend fun fetchMoments(
        @Header("Authorization") bearerToken: String
    ): Response<MomentFeedResponseDto>

    @POST("api/v1/moments")
    suspend fun createMoment(
        @Header("Authorization") bearerToken: String,
        @Body body: MomentCreateRequestDto
    ): Response<MomentPostDto>

    @DELETE("api/v1/moments/{postId}")
    suspend fun deleteMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<Unit>

    @POST("api/v1/moments/{postId}/report")
    suspend fun reportMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Body body: MomentReportRequestDto
    ): Response<Unit>

    @POST("api/v1/moments/{postId}/like")
    suspend fun likeMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<MomentLikeResponseDto>

    @DELETE("api/v1/moments/{postId}/like")
    suspend fun unlikeMoment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<MomentLikeResponseDto>

    @GET("api/v1/moments/{postId}/comments")
    suspend fun fetchMomentComments(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): Response<MomentCommentsResponseDto>

    @POST("api/v1/moments/{postId}/comments")
    suspend fun createMomentComment(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Body body: MomentCommentCreateRequestDto
    ): Response<MomentCommentDto>

    @JsonClass(generateAdapter = true)
    data class MomentLikeResponseDto(val liked: Boolean, val likesCount: Int)

    @PUT("api/v1/users/me/avatar")
    suspend fun attachProfileAvatar(
        @Header("Authorization") bearerToken: String,
        @Body body: MediaAssetAttachRequestDto
    ): Response<MediaAssetAttachResponseDto>

    // --- Sesli Oda Yetki, LiveKit Token & Hediye ---
    @GET("api/v1/rooms")
    suspend fun fetchVoiceRooms(): Response<VoiceRoomListResponseDto>

    @POST("api/v1/rooms")
    suspend fun createVoiceRoom(@Body body: VoiceRoomCreateRequestDto): Response<VoiceRoomListItemDto>

    @GET("api/v1/rooms/{roomId}/participants")
    suspend fun fetchVoiceRoomParticipants(
        @Path("roomId") roomId: String
    ): Response<VoiceRoomParticipantsResponseDto>

    @POST("api/v1/rooms/{roomId}/join")
    suspend fun joinVoiceRoom(
        @Path("roomId") roomId: String,
        @Body body: VoiceRoomJoinRequestDto
    ): Response<VoiceRoomJoinResponseDto>

    @POST("api/v1/rooms/{roomId}/leave")
    suspend fun leaveVoiceRoom(@Path("roomId") roomId: String): Response<Unit>

    @DELETE("api/v1/rooms/{roomId}")
    suspend fun closeVoiceRoom(@Path("roomId") roomId: String): Response<Unit>

    @POST("api/v1/rooms/{roomId}/token")
    suspend fun requestRoomToken(
        @Path("roomId") roomId: String,
        @Body body: RoomLiveKitTokenRequestDto
    ): Response<RoomLiveKitTokenResponseDto>

    @POST("api/v1/rooms/{roomId}/participants/key")
    suspend fun resolveRoomParticipantKey(
        @Path("roomId") roomId: String,
        @Body body: ResolveRoomParticipantKeyRequestDto
    ): Response<RoomParticipantKeyResponseDto>

    @POST("api/v1/rooms/{roomId}/seats/promote")
    suspend fun promoteSpeaker(
        @Path("roomId") roomId: String,
        @Body body: SeatAuthorityActionRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @POST("api/v1/rooms/{roomId}/seats/demote")
    suspend fun demoteSpeaker(
        @Path("roomId") roomId: String,
        @Body body: SeatAuthorityActionRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @POST("api/v1/rooms/{roomId}/moderation/mute")
    suspend fun setRoomParticipantMute(
        @Path("roomId") roomId: String,
        @Body body: RoomModerationRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @POST("api/v1/rooms/{roomId}/moderation/kick")
    suspend fun kickRoomParticipant(
        @Path("roomId") roomId: String,
        @Body body: RoomModerationRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @POST("api/v1/rooms/{roomId}/moderation/ban")
    suspend fun banRoomParticipant(
        @Path("roomId") roomId: String,
        @Body body: RoomModerationRequestDto
    ): Response<RoomBanResponseDto>

    @POST("api/v1/rooms/{roomId}/moderation/unban")
    suspend fun unbanRoomParticipant(
        @Path("roomId") roomId: String,
        @Body body: RoomUnbanRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @POST("api/v1/rooms/{roomId}/moderation/moderator")
    suspend fun setRoomModerator(
        @Path("roomId") roomId: String,
        @Body body: RoomModeratorRequestDto
    ): Response<SeatAuthorityActionResponseDto>

    @GET("api/v1/rooms/{roomId}/moderation/actions")
    suspend fun fetchRoomModerationActions(
        @Path("roomId") roomId: String,
        @Query("limit") limit: Int = 30
    ): Response<RoomModerationActionsResponseDto>

    @POST("api/v1/rooms/{roomId}/gifts")
    suspend fun sendRoomGift(
        @Path("roomId") roomId: String,
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: RoomGiftRequestDto
    ): Response<RoomGiftResponseDto>


    // --- Ajans Komisyon Raporu & Coin Bank Hareketleri ---
    @GET("api/v1/agency/commissions")
    suspend fun fetchAgencyCommissions(@Query("agencyId") agencyId: String, @Query("periodKey") periodKey: String? = null): Response<AgencyCommissionListDto>

    @GET("api/v1/agency/coin-bank/movements")
    suspend fun fetchAgencyCoinBankMovements(@Query("agencyId") agencyId: String, @Query("limit") limit: Int = 30): Response<CoinBankMovementsResponseDto>

    // --- Yayıncı haftalık kota ve ödül ---
    @GET("api/v1/publisher/quota")
    suspend fun fetchPublisherQuota(): Response<PublisherQuotaSnapshotDto>

    @POST("api/v1/publisher/quota/{planId}/claim")
    suspend fun claimPublisherQuota(@Path("planId") planId: String): Response<PublisherQuotaClaimResponseDto>

    @GET("api/v1/publisher/quota/history")
    suspend fun fetchPublisherQuotaHistory(@Query("page") page: Int = 1, @Query("pageSize") pageSize: Int = 20): Response<PublisherQuotaHistoryResponseDto>

    // --- Monthly agency P2/P3 incentives ---
    @GET("api/v1/agency/{agencyId}/incentives/monthly")
    suspend fun fetchAgencyMonthlyIncentives(@Path("agencyId") agencyId: String): Response<AgencyIncentiveSnapshotDto>

    // --- Ajans Seviye Politikası & Haftalık Bonus ---
    @GET("api/v1/agencies/tier-policy")
    suspend fun fetchAgencyTierPolicy(): Response<List<AgencyTierPolicyDto>>

    @GET("api/v1/agencies/weekly-bonus")
    suspend fun fetchWeeklyBonusState(): Response<WeeklyBonusStateDto>

    @POST("api/v1/agencies/weekly-bonus/claim")
    suspend fun claimWeeklyBonus(
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: ClaimNonceRequestDto
    ): Response<WalletTransactionDto>

    // --- Görev & Mini Oyun Sunucu Doğrulaması ---
    @POST("api/v1/missions/{missionId}/claim")
    suspend fun claimMission(
        @Path("missionId") missionId: String,
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: ClaimNonceRequestDto
    ): Response<WalletTransactionDto>

    @POST("api/v1/minigames/play")
    suspend fun playMiniGame(
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Body body: MiniGamePlayRequestDto
    ): Response<WalletTransactionDto>
}
