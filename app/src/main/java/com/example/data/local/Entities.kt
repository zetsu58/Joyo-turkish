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
    val status: String, // PENDING, ACCEPTED, DECLINED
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
    val identifierType: String, // EMAIL, DEVICE
    val identifierValue: String,
    val reason: String,
    val createdAtMillis: Long
)

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val userId: String,
    val coinBalance: Long = 0L,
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
