package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        InterestEntity::class,
        UserInterestCrossRef::class,
        VerificationCodeEntity::class,
        SessionEntity::class,
        BiometricProfileEntity::class,
        AgencyEntity::class,
        HostApplicationEntity::class,
        DiamondPayoutEntity::class,
        VoiceRoomEntity::class,
        VoiceRoomSeatEntity::class,
        VoiceRoomMessageEntity::class,
        UserEconomyEntity::class,
        InventoryItemEntity::class,
        MomentPostEntity::class,
        RoomPkEntity::class,
        RoomAuditLogEntity::class,
        MissionTaskEntity::class,
        RoomFollowEntity::class,
        ReportEntity::class,
        BlockEntity::class,
        FriendshipEntity::class,
        DirectMessageEntity::class,
        CallSessionEntity::class,
        RecentMatchEntity::class,
        ModerationActionEntity::class,
        BannedIdentifierEntity::class,
        WalletEntity::class,
        TransactionEntity::class,
        NotificationEntity::class,
        SpeakerRequestEntity::class,
        RoomMemberStateEntity::class,
        PkHistoryEntity::class,
        GiftHistoryEntity::class,
        ClaimedNonceEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class KarsimaDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun featureDao(): FeatureDao

    companion object {
        @Volatile
        private var instance: KarsimaDatabase? = null

        fun getInstance(context: Context): KarsimaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KarsimaDatabase::class.java,
                    "karsima.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
