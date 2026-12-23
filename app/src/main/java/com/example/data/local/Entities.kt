package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["email"], unique = true),
        Index(value = ["username"], unique = true),
        Index(value = ["googleId"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val email: String,
    val passwordHash: String? = null,
    val passwordSalt: String? = null,
    val googleId: String? = null,
    val username: String? = null,
    val birthDateIso: String = "",
    val gender: String = "PREFER_NOT_TO_SAY",
    val country: String = "Türkiye",
    val city: String = "İstanbul",
    val bio: String = "",
    val avatarUri: String? = null,
    val emailVerified: Boolean = false,
    val phoneVerified: Boolean = false,
    val phoneNumberMasked: String? = null,
    val biometricVerified: Boolean = false,
    val voiceVerified: Boolean = false,
    val agencyId: String? = null,
    val hostStatus: String = "NONE",
    val kvkkAcceptedAtMillis: Long = 0L,
    val status: String = "ACTIVE",
    val deletionScheduledAtMillis: Long? = null,
    val createdAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    val isOnline: Boolean = true,
    val hideOnlineStatus: Boolean = false,
    val isVip: Boolean = false,
    val role: String = "USER",
    val isSimulatedPeer: Boolean = false,
    val banExpiresAtMillis: Long? = null,
    val banReason: String? = null
)

@Entity(tableName = "interests")
data class InterestEntity(
    @PrimaryKey val id: String,
    val name: String
)

@Entity(
    tableName = "user_interests",
    primaryKeys = ["userId", "interestId"],
    indices = [Index(value = ["interestId"])]
)
data class UserInterestCrossRef(
    val userId: String,
    val interestId: String
)

data class UserWithInterests(
    @Embedded val user: UserEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = UserInterestCrossRef::class,
            parentColumn = "userId",
            entityColumn = "interestId"
        )
    )
    val interests: List<InterestEntity>
)

@Entity(
    tableName = "verification_codes",
    indices = [Index(value = ["userId", "purpose"])]
)
data class VerificationCodeEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val purpose: String,
    val target: String,
    val code: String,
    val expiresAtMillis: Long,
    val attempts: Int = 0,
    val consumed: Boolean = false
)

@Entity(tableName = "active_sessions")
data class SessionEntity(
    @PrimaryKey val userId: String,
    val deviceId: String,
    val refreshToken: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "biometric_profiles")
data class BiometricProfileEntity(
    @PrimaryKey val userId: String,
    val deviceBiometricPassed: Boolean = false,
    val voiceprintHash: String? = null,
    val livenessSelfieUri: String? = null,
    val verifiedAtMillis: Long? = null
)

@Entity(
    tableName = "agencies",
    indices = [Index(value = ["inviteCode"], unique = true)]
)
data class AgencyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val inviteCode: String,
    val ownerId: String,
    val city: String,
    val description: String,
    val commissionPercent: Int,
    val totalDiamondsEarned: Long = 0L,
    val isVerifiedAgency: Boolean = false,
    val createdAtMillis: Long
)

@Entity(
    tableName = "host_applications",
    indices = [
        Index(value = ["userId", "createdAtMillis"]),
        Index(value = ["agencyId", "status"])
    ]
)
data class HostApplicationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val agencyId: String,
    val specialty: String,
    val pitch: String,
    val biometricVerifiedAtApply: Boolean,
    val status: String, // PENDING, APPROVED, REJECTED
    val reviewerNote: String? = null,
    val reviewedBy: String? = null,
    val createdAtMillis: Long
)

@Entity(
    tableName = "diamond_payouts",
    indices = [Index(value = ["userId", "createdAtMillis"])]
)
data class DiamondPayoutEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val agencyId: String?,
    val grossDiamonds: Long,
    val agencyCommissionDiamonds: Long,
    val netDiamonds: Long,
    val ibanMasked: String,
    val status: String, // PENDING_REVIEW, APPROVED
    val createdAtMillis: Long
)

@Entity(
    tableName = "voice_rooms",
    indices = [Index(value = ["category", "createdAtMillis"])]
)
data class VoiceRoomEntity(
    @PrimaryKey val id: String,
    val title: String,
    val topic: String,
    val category: String,
    val hostId: String,
    val agencyName: String? = null,
    val roomLevel: Int = 3,
    val seatCapacity: Int = 8,
    val passwordPin: String? = null,
    val listenerCount: Int = 1,
    val isSimulatedRoom: Boolean = false,
    val isActive: Boolean = true,
    val rulesText: String = "Saygılı iletişim, taciz/hakaret yasağı ve +18 topluluk kuralları geçerlidir.",
    val isRoomLocked: Boolean = false,
    val createdAtMillis: Long
)

@Entity(
    tableName = "voice_room_seats",
    primaryKeys = ["roomId", "seatIndex"]
)
data class VoiceRoomSeatEntity(
    val roomId: String,
    val seatIndex: Int,
    val occupantId: String? = null,
    val occupantUsername: String? = null,
    val occupantAvatarUri: String? = null,
    val isHostSeat: Boolean = false,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val isVerifiedBiometric: Boolean = false
)

/** Read-only projection: room clients can mask identity while moderators retain account visibility. */
data class VoiceRoomSeatPrivacyRow(
    val roomId: String,
    val seatIndex: Int,
    val occupantId: String?,
    val occupantUsername: String?,
    val occupantAvatarUri: String?,
    val isHostSeat: Boolean,
    val isMuted: Boolean,
    val isLocked: Boolean,
    val isVerifiedBiometric: Boolean,
    val isIdentityHidden: Boolean
)

@Entity(
    tableName = "voice_room_messages",
    indices = [Index(value = ["roomId", "createdAtMillis"])]
)
data class VoiceRoomMessageEntity(
    @PrimaryKey val id: String,
    val roomId: String,
    val senderUsername: String,
    val text: String,
    val isGiftSystem: Boolean = false,
    val createdAtMillis: Long
)

/** Read-only room chat projection used to mask the sender when hidden identity mode is active. */
data class VoiceRoomMessagePrivacyRow(
    val id: String,
    val roomId: String,
    val senderUsername: String,
    val text: String,
    val isGiftSystem: Boolean,
    val createdAtMillis: Long,
    val isIdentityHidden: Boolean
)

@Entity(tableName = "user_economy_progress")
data class UserEconomyEntity(
    @PrimaryKey val userId: String,
    val wealthXp: Long = 0L,
    val charmXp: Long = 0L,
    val gamePoints: Long = 250L,
    val dailyFreeTextMatchesLeft: Int = 5,
    val luckyId: String? = null,
    val equippedFrameTitle: String? = null,
    val equippedVehicleTitle: String? = null,
    val equippedBubbleTitle: String? = null,
    val ringPartnerUsername: String? = null,
    val invisibleRoomEntry: Boolean = false
)

@Entity(
    tableName = "user_inventory_items",
    indices = [Index(value = ["userId", "itemId"])]
)
data class InventoryItemEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val itemId: String,
    val title: String,
    val category: String,
    val emoji: String,
    val isEquipped: Boolean = false,
    val expiresAtMillis: Long? = null,
    val luckyIdValue: String? = null,
    val acquiredAtMillis: Long
)

@Entity(
    tableName = "moment_posts",
    indices = [Index(value = ["createdAtMillis"])]
)
data class MomentPostEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val actorRef: String? = null,
    val authorUsername: String,
    val authorCity: String,
    val authorVipLevel: Int = 1,
    val body: String,
    val photoUri: String? = null,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val activeRoomId: String? = null,
    val createdAtMillis: Long
)

@Entity(tableName = "room_pk_battles")
data class RoomPkEntity(
    @PrimaryKey val roomId: String,
    val isActive: Boolean = false,
    val mode: String = "TEAM_PK",
    val durationLabel: String = "5 dk",
    val redScore: Long = 0L,
    val blueScore: Long = 0L,
    val endsAtMillis: Long? = null
)

@Entity(
    tableName = "room_audit_logs",
    indices = [Index(value = ["roomId", "createdAtMillis"])]
)
data class RoomAuditLogEntity(
    @PrimaryKey val id: String,
    val roomId: String,
    val actorUsername: String,
    val actionSummary: String,
    val createdAtMillis: Long
)

@Entity(tableName = "user_missions")
data class MissionTaskEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val subtitle: String,
    val period: String,
    val targetCount: Int,
    val currentCount: Int = 0,
    val rewardAmount: Long,
    val rewardUnitLabel: String,
    val isClaimed: Boolean = false
)

@Entity(
    tableName = "room_follows",
    primaryKeys = ["userId", "roomId"]
)
data class RoomFollowEntity(
    val userId: String,
    val roomId: String,
    val createdAtMillis: Long
)

@Entity(
    tableName = "reports",
    indices = [
        Index(value = ["targetId"]),
        Index(value = ["reporterId"]),
        Index(value = ["status", "isCriticalPriority", "createdAtMillis"])
    ]
)
data class ReportEntity(
    @PrimaryKey val id: String,
    val reporterId: String,
    val targetId: String,
    val reason: String,
    val note: String,
    val sessionId: String?,
    val status: String = "OPEN",
    val isCriticalPriority: Boolean = false,
    val reviewedBy: String? = null,
    val createdAtMillis: Long
)

@Entity(
    tableName = "blocks",
    primaryKeys = ["blockerId", "blockedId"],
    indices = [Index(value = ["blockedId"])]
)
data class BlockEntity(
    val blockerId: String,
    val blockedId: String,
    val createdAtMillis: Long
)

@Entity(
    tableName = "friendships",
    indices = [
        Index(value = ["userA", "userB"], unique = true),
        Index(value = ["userA", "status"]),
        Index(value = ["userB", "status"])
    ]
)
data class FriendshipEntity(
    @PrimaryKey val id: String,
    val userA: String,
    val userB: String,
    val requesterId: String,
    val status: String,
    val createdAtMillis: Long
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["conversationKey", "createdAtMillis"]),
        Index(value = ["toId", "readAtMillis"])
    ]
)
data class DirectMessageEntity(
    @PrimaryKey val id: String,
    val fromId: String,
    val toId: String,
    val conversationKey: String,
    val body: String,
    val readAtMillis: Long? = null,
    val createdAtMillis: Long
)

@Entity(
    tableName = "call_sessions",
    indices = [
        Index(value = ["userA", "startedAtMillis"]),
        Index(value = ["userB", "startedAtMillis"])
    ]
)
data class CallSessionEntity(
    @PrimaryKey val id: String,
    val userA: String,
    val userB: String,
    val mode: String,
    val waitDurationMillis: Long = 0L,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val endReason: String? = null
)

@Entity(
    tableName = "recent_matches",
    primaryKeys = ["userId", "matchedPeerId"],
    indices = [Index(value = ["userId", "matchedAtMillis"])]
)
data class RecentMatchEntity(
    val userId: String,
    val matchedPeerId: String,
    val matchedAtMillis: Long
)

@Entity(
    tableName = "moderation_actions",
    indices = [
        Index(value = ["userId", "createdAtMillis"]),
        Index(value = ["adminId"])
    ]
)
data class ModerationActionEntity(
    @PrimaryKey val id: String,
    val adminId: String,
    val userId: String,
    val action: String,
    val reason: String,
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long
)

@Entity(
    tableName = "banned_identifiers",
    primaryKeys = ["identifierType", "identifierValue"]
)
data class BannedIdentifierEntity(
    val identifierType: String,
    val identifierValue: String,
    val reason: String,
    val createdAtMillis: Long
)

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val userId: String,
    val coinBalance: Long = 0L,
    val diamondBalance: Long = 0L,
    val isVip: Boolean = false,
    val vipExpiresAtMillis: Long? = null,
    val updatedAtMillis: Long = 0L
)

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["userId", "createdAtMillis"])]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val peerId: String? = null,
    val type: String,
    val amount: Long,
    val description: String,
    val status: String = "COMPLETED",
    val referenceCode: String? = null,
    val createdAtMillis: Long
)

@Entity(
    tableName = "notifications",
    indices = [Index(value = ["userId", "createdAtMillis"])]
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val type: String,
    val title: String,
    val body: String,
    val isRead: Boolean = false,
    val createdAtMillis: Long
)

@Entity(
    tableName = "room_speaker_requests",
    indices = [Index(value = ["roomId", "status", "createdAtMillis"])]
)
data class SpeakerRequestEntity(
    @PrimaryKey val id: String,
    val roomId: String,
    val userId: String,
    val username: String,
    val desiredSeatIndex: Int? = null,
    val status: String = "PENDING", // PENDING, PROCESSING, APPROVED, REJECTED
    val createdAtMillis: Long,
    val processingStartedAtMillis: Long? = null
)

@Entity(
    tableName = "room_member_states",
    primaryKeys = ["roomId", "userId"]
)
data class RoomMemberStateEntity(
    val roomId: String,
    val userId: String,
    val username: String,
    val role: String = "LISTENER", // HOST, MODERATOR, SPEAKER, LISTENER
    val isBannedFromChat: Boolean = false,
    val isKicked: Boolean = false,
    val updatedAtMillis: Long
)

data class RoomMemberPrivacyRow(
    val roomId: String,
    val userId: String,
    val username: String,
    val role: String,
    val isBannedFromChat: Boolean,
    val isKicked: Boolean,
    val updatedAtMillis: Long,
    val isIdentityHidden: Boolean
)

@Entity(
    tableName = "room_pk_history",
    indices = [Index(value = ["roomId", "endedAtMillis"])]
)
data class PkHistoryEntity(
    @PrimaryKey val id: String,
    val roomId: String,
    val mode: String,
    val durationLabel: String,
    val redScore: Long,
    val blueScore: Long,
    val winnerSummaryTr: String,
    val endedAtMillis: Long
)

@Entity(
    tableName = "gift_history",
    indices = [
        Index(value = ["roomId", "createdAtMillis"]),
        Index(value = ["senderId", "createdAtMillis"]),
        Index(value = ["recipientId", "createdAtMillis"])
    ]
)
data class GiftHistoryEntity(
    @PrimaryKey val id: String,
    val roomId: String? = null,
    val senderId: String,
    val senderUsername: String,
    val recipientId: String,
    val recipientUsername: String,
    val giftName: String,
    val coinCost: Long,
    val diamondReward: Long,
    val createdAtMillis: Long
)

data class RoomGiftHistoryPrivacyRow(
    val id: String,
    val roomId: String?,
    val senderId: String,
    val senderUsername: String,
    val recipientId: String,
    val recipientUsername: String,
    val giftName: String,
    val coinCost: Long,
    val diamondReward: Long,
    val createdAtMillis: Long,
    val isSenderIdentityHidden: Boolean,
    val isRecipientIdentityHidden: Boolean
)

data class RoomGiftLeaderboardPrivacyRow(
    val userId: String,
    val username: String,
    val totalCoinsOrDiamonds: Long,
    val giftCount: Int,
    val isIdentityHidden: Boolean
)

@Entity(tableName = "claimed_nonces")
data class ClaimedNonceEntity(
    @PrimaryKey val nonceKey: String,
    val userId: String,
    val purpose: String,
    val createdAtMillis: Long
)
