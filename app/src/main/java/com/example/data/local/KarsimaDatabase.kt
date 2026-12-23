package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 7,
    exportSchema = false
)
abstract class KarsimaDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun featureDao(): FeatureDao

    companion object {
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE room_speaker_requests ADD COLUMN processingStartedAtMillis INTEGER")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE moment_posts ADD COLUMN actorRef TEXT")
            }
        }

        @Volatile
        private var instance: KarsimaDatabase? = null

        fun getInstance(context: Context): KarsimaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KarsimaDatabase::class.java,
                    "karsima.db"
                )
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
