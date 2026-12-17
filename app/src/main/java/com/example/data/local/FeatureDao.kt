package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FeatureDao {
    // --- Kullanıcı Havuzu ve Arama ---
    @Transaction
    @Query("SELECT * FROM users WHERE id != :currentUserId AND status = 'ACTIVE'")
    suspend fun getActivePeerCandidates(currentUserId: String): List<UserWithInterests>

    @Query("SELECT COUNT(*) FROM users WHERE status = 'ACTIVE' AND isOnline = 1")
    fun observeOnlineUsersCount(): Flow<Int>

    @Query(
        "SELECT * FROM users WHERE " +
            "(:query = '' OR LOWER(username) LIKE '%' || LOWER(:query) || '%' OR LOWER(email) LIKE '%' || LOWER(:query) || '%') " +
            "ORDER BY createdAtMillis DESC LIMIT 50"
    )
    suspend fun searchUsers(query: String): List<UserEntity>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserEntity?

    @Update
    suspend fun updateUser(user: UserEntity)

    // --- Biyometrik Doğrulama ---
    @Query("SELECT * FROM biometric_profiles WHERE userId = :userId LIMIT 1")
    fun observeBiometricProfile(userId: String): Flow<BiometricProfileEntity?>

    @Query("SELECT * FROM biometric_profiles WHERE userId = :userId LIMIT 1")
    suspend fun getBiometricProfile(userId: String): BiometricProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBiometricProfile(profile: BiometricProfileEntity)

    // --- Ajanslar ve Yayıncı Başvuruları ---
    @Query("SELECT * FROM agencies ORDER BY isVerifiedAgency DESC, totalDiamondsEarned DESC")
    fun observeAllAgencies(): Flow<List<AgencyEntity>>

    @Query("SELECT * FROM agencies WHERE id = :agencyId LIMIT 1")
    suspend fun getAgencyById(agencyId: String): AgencyEntity?

    @Query("SELECT * FROM agencies WHERE UPPER(inviteCode) = UPPER(:inviteCode) LIMIT 1")
    suspend fun getAgencyByInviteCode(inviteCode: String): AgencyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgency(agency: AgencyEntity)

    @Query("SELECT COUNT(*) FROM users WHERE agencyId = :agencyId AND hostStatus = 'APPROVED'")
    suspend fun countApprovedHostsInAgency(agencyId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHostApplication(application: HostApplicationEntity)

    @Query("SELECT * FROM host_applications WHERE id = :id LIMIT 1")
    suspend fun getHostApplicationById(id: String): HostApplicationEntity?

    @Query("SELECT * FROM host_applications ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END ASC, createdAtMillis DESC")
    fun observeAllHostApplications(): Flow<List<HostApplicationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiamondPayout(payout: DiamondPayoutEntity)

    @Query("SELECT * FROM diamond_payouts WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 30")
    fun observeDiamondPayouts(userId: String): Flow<List<DiamondPayoutEntity>>

    // --- JOYO Sesli Odalar ---
    @Query("SELECT * FROM voice_rooms WHERE isActive = 1 ORDER BY listenerCount DESC, createdAtMillis DESC")
    fun observeActiveVoiceRooms(): Flow<List<VoiceRoomEntity>>

    @Query("UPDATE voice_rooms SET isActive = 0")
    suspend fun deactivateAllVoiceRooms()

    @Query("SELECT * FROM voice_rooms WHERE id = :roomId LIMIT 1")
    suspend fun getVoiceRoomById(roomId: String): VoiceRoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVoiceRoom(room: VoiceRoomEntity)

    @Query("SELECT * FROM voice_room_seats WHERE roomId = :roomId ORDER BY seatIndex ASC")
    fun observeRoomSeats(roomId: String): Flow<List<VoiceRoomSeatEntity>>

    @Query(
        "SELECT s.roomId, s.seatIndex, s.occupantId, s.occupantUsername, s.occupantAvatarUri, " +
            "s.isHostSeat, s.isMuted, s.isLocked, s.isVerifiedBiometric, " +
            "COALESCE(e.invisibleRoomEntry, 0) AS isIdentityHidden " +
            "FROM voice_room_seats AS s " +
            "LEFT JOIN user_economy_progress AS e ON e.userId = s.occupantId " +
            "WHERE s.roomId = :roomId ORDER BY s.seatIndex ASC"
    )
    fun observeRoomSeatsWithPrivacy(roomId: String): Flow<List<VoiceRoomSeatPrivacyRow>>

    @Query(
        "SELECT s.roomId, s.seatIndex, s.occupantId, s.occupantUsername, s.occupantAvatarUri, " +
            "s.isHostSeat, s.isMuted, s.isLocked, s.isVerifiedBiometric, " +
            "COALESCE(e.invisibleRoomEntry, 0) AS isIdentityHidden " +
            "FROM voice_room_seats AS s " +
            "LEFT JOIN user_economy_progress AS e ON e.userId = s.occupantId " +
            "WHERE s.roomId = :roomId ORDER BY s.seatIndex ASC"
    )
    suspend fun getRoomSeatsWithPrivacy(roomId: String): List<VoiceRoomSeatPrivacyRow>

    @Query("SELECT * FROM voice_room_seats WHERE roomId = :roomId ORDER BY seatIndex ASC")
    suspend fun getRoomSeats(roomId: String): List<VoiceRoomSeatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomSeats(seats: List<VoiceRoomSeatEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomSeat(seat: VoiceRoomSeatEntity)

    @Query("SELECT COUNT(*) FROM voice_room_seats WHERE roomId = :roomId AND occupantId IS NOT NULL")
    suspend fun countOccupiedSeats(roomId: String): Int

    @Query("SELECT * FROM voice_room_messages WHERE roomId = :roomId ORDER BY createdAtMillis ASC")
    fun observeRoomMessages(roomId: String): Flow<List<VoiceRoomMessageEntity>>

    @Query(
        "SELECT m.id, m.roomId, m.senderUsername, m.text, m.isGiftSystem, m.createdAtMillis, " +
            "COALESCE(e.invisibleRoomEntry, 0) AS isIdentityHidden " +
            "FROM voice_room_messages AS m " +
            "LEFT JOIN users AS u ON u.username = m.senderUsername " +
            "LEFT JOIN user_economy_progress AS e ON e.userId = u.id " +
            "WHERE m.roomId = :roomId ORDER BY m.createdAtMillis ASC"
    )
    fun observeRoomMessagesWithPrivacy(roomId: String): Flow<List<VoiceRoomMessagePrivacyRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomMessage(message: VoiceRoomMessageEntity)

    @Query("DELETE FROM voice_room_seats WHERE roomId = :roomId AND seatIndex >= :seatCapacity")
    suspend fun trimRoomSeatsAbove(roomId: String, seatCapacity: Int)

    @Query("DELETE FROM voice_room_messages WHERE roomId = :roomId")
    suspend fun clearRoomMessages(roomId: String)

    // --- Takip Edilen JOYO Odaları, PK & Operasyon Günlüğü ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun followRoom(follow: RoomFollowEntity)

    @Query("DELETE FROM room_follows WHERE userId = :userId AND roomId = :roomId")
    suspend fun unfollowRoom(userId: String, roomId: String)

    @Query("SELECT roomId FROM room_follows WHERE userId = :userId")
    fun observeFollowedRoomIds(userId: String): Flow<List<String>>

    @Query("SELECT * FROM room_pk_battles WHERE roomId = :roomId LIMIT 1")
    fun observeRoomPk(roomId: String): Flow<RoomPkEntity?>

    @Query("SELECT * FROM room_pk_battles WHERE roomId = :roomId LIMIT 1")
    suspend fun getRoomPk(roomId: String): RoomPkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomPk(pk: RoomPkEntity)

    @Query("SELECT * FROM room_audit_logs WHERE roomId = :roomId ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeRoomAuditLogs(roomId: String): Flow<List<RoomAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomAuditLog(log: RoomAuditLogEntity)

    // --- Ekonomi (Wealth/Charm/Parıltı-İhtişam), Çantam & Görevler ---
    @Query("SELECT * FROM user_economy_progress WHERE userId = :userId LIMIT 1")
    fun observeEconomyProgress(userId: String): Flow<UserEconomyEntity?>

    @Query("SELECT * FROM user_economy_progress WHERE userId = :userId LIMIT 1")
    suspend fun getEconomyProgress(userId: String): UserEconomyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEconomyProgress(economy: UserEconomyEntity)

    @Query("SELECT * FROM user_inventory_items WHERE userId = :userId ORDER BY acquiredAtMillis DESC")
    fun observeInventory(userId: String): Flow<List<InventoryItemEntity>>

    @Query("SELECT * FROM user_inventory_items WHERE userId = :userId")
    suspend fun getInventory(userId: String): List<InventoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInventoryItem(item: InventoryItemEntity)

    @Query("UPDATE user_inventory_items SET isEquipped = 0 WHERE userId = :userId AND category = :category")
    suspend fun unequipCategory(userId: String, category: String)

    @Query("SELECT * FROM user_missions WHERE userId = :userId")
    fun observeMissions(userId: String): Flow<List<MissionTaskEntity>>

    @Query("SELECT * FROM user_missions WHERE userId = :userId")
    suspend fun getMissions(userId: String): List<MissionTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMissions(missions: List<MissionTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMission(mission: MissionTaskEntity)

    // --- Momentler / Sosyal Akış ---
    @Query("SELECT * FROM moment_posts ORDER BY createdAtMillis DESC")
    fun observeMomentPosts(): Flow<List<MomentPostEntity>>

    @Query("SELECT * FROM moment_posts WHERE id = :postId LIMIT 1")
    suspend fun getMomentPost(postId: String): MomentPostEntity?

    @Query("DELETE FROM moment_posts WHERE id = :postId")
    suspend fun deleteMomentPost(postId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMomentPost(post: MomentPostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMomentPosts(posts: List<MomentPostEntity>)

    // --- Engellemeler ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlock(block: BlockEntity)

    @Query("DELETE FROM blocks WHERE blockerId = :blockerId AND blockedId = :blockedId")
    suspend fun deleteBlock(blockerId: String, blockedId: String)

    @Query("SELECT blockedId FROM blocks WHERE blockerId = :userId UNION SELECT blockerId FROM blocks WHERE blockedId = :userId")
    suspend fun getMutuallyBlockedUserIds(userId: String): List<String>

    @Query("SELECT u.* FROM users u INNER JOIN blocks b ON u.id = b.blockedId WHERE b.blockerId = :blockerId ORDER BY b.createdAtMillis DESC")
    fun observeBlockedUsers(blockerId: String): Flow<List<UserEntity>>

    // --- Son Eşleşmeler & Görüşme Oturumları ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentMatch(match: RecentMatchEntity)

    @Query("SELECT matchedPeerId FROM recent_matches WHERE userId = :userId ORDER BY matchedAtMillis DESC LIMIT 10")
    suspend fun getRecentMatchedPeerIds(userId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallSession(session: CallSessionEntity)

    @Query("UPDATE call_sessions SET endedAtMillis = :endedAtMillis, endReason = :reason WHERE id = :sessionId")
    suspend fun finishCallSession(sessionId: String, endedAtMillis: Long, reason: String)

    @Query("SELECT COUNT(*) FROM call_sessions")
    suspend fun getTotalCallSessionsCount(): Int

    @Query("SELECT AVG(waitDurationMillis) FROM call_sessions")
    suspend fun getAverageMatchWaitMillis(): Double?

    // --- Şikayetler & Moderasyon ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: ReportEntity)

    @Query("SELECT COUNT(DISTINCT reporterId) FROM reports WHERE targetId = :targetId AND createdAtMillis >= :sinceMillis")
    suspend fun countDistinctReportersSince(targetId: String, sinceMillis: Long): Int

    @Query("SELECT COUNT(*) FROM reports WHERE targetId = :targetId")
    suspend fun countReportsForTarget(targetId: String): Int

    @Query("SELECT reporterId FROM reports WHERE targetId = :userId UNION SELECT targetId FROM reports WHERE reporterId = :userId")
    suspend fun getMutuallyReportedUserIds(userId: String): List<String>

    @Query("SELECT * FROM reports ORDER BY isCriticalPriority DESC, CASE WHEN status = 'OPEN' THEN 0 ELSE 1 END ASC, createdAtMillis DESC")
    fun observeAllReports(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
    suspend fun getReportById(reportId: String): ReportEntity?

    @Query("UPDATE reports SET status = :status, reviewedBy = :reviewedBy WHERE id = :reportId")
    suspend fun updateReportStatus(reportId: String, status: String, reviewedBy: String)

    @Query("UPDATE reports SET status = 'REVIEWED', reviewedBy = :reviewedBy WHERE targetId = :targetId AND status = 'OPEN'")
    suspend fun markAllOpenReportsReviewedForTarget(targetId: String, reviewedBy: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModerationAction(action: ModerationActionEntity)

    @Query("SELECT * FROM moderation_actions ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeModerationActions(): Flow<List<ModerationActionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBannedIdentifier(identifier: BannedIdentifierEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM banned_identifiers WHERE identifierType = :type AND LOWER(identifierValue) = LOWER(:value))")
    suspend fun isIdentifierBanned(type: String, value: String): Boolean

    @Query("SELECT COUNT(*) FROM users")
    suspend fun countTotalUsers(): Int

    @Query("SELECT COUNT(*) FROM users WHERE status = 'ACTIVE'")
    suspend fun countActiveUsers(): Int

    @Query("SELECT COUNT(*) FROM users WHERE status IN ('SUSPENDED', 'BANNED')")
    suspend fun countSuspendedOrBannedUsers(): Int

    @Query("SELECT COUNT(*) FROM reports WHERE status = 'OPEN'")
    suspend fun countOpenReports(): Int

    @Query("SELECT COUNT(*) FROM reports WHERE status = 'OPEN' AND isCriticalPriority = 1")
    suspend fun countCriticalOpenReports(): Int

    @Query("SELECT COUNT(*) FROM reports")
    suspend fun countTotalReports(): Int

    // --- Arkadaşlık & Mesajlaşma ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFriendship(friendship: FriendshipEntity)

    @Query("SELECT * FROM friendships WHERE userA = :userA AND userB = :userB LIMIT 1")
    suspend fun getFriendshipBetween(userA: String, userB: String): FriendshipEntity?

    @Query("SELECT * FROM friendships WHERE id = :id LIMIT 1")
    suspend fun getFriendshipById(id: String): FriendshipEntity?

    @Query("UPDATE friendships SET status = :status WHERE id = :id")
    suspend fun updateFriendshipStatus(id: String, status: String)

    @Query("SELECT * FROM friendships WHERE (userA = :userId OR userB = :userId) AND status != 'DECLINED' ORDER BY createdAtMillis DESC")
    fun observeUserFriendships(userId: String): Flow<List<FriendshipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDirectMessage(message: DirectMessageEntity)

    @Query("SELECT * FROM messages WHERE conversationKey = :conversationKey ORDER BY createdAtMillis ASC")
    fun observeConversation(conversationKey: String): Flow<List<DirectMessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationKey = :conversationKey ORDER BY createdAtMillis DESC LIMIT 1")
    suspend fun getLastMessage(conversationKey: String): DirectMessageEntity?

    @Query("SELECT COUNT(*) FROM messages WHERE conversationKey = :conversationKey AND toId = :viewerId AND readAtMillis IS NULL")
    suspend fun countUnreadInConversation(conversationKey: String, viewerId: String): Int

    @Query("UPDATE messages SET readAtMillis = :readAtMillis WHERE conversationKey = :conversationKey AND toId = :viewerId AND readAtMillis IS NULL")
    suspend fun markConversationRead(conversationKey: String, viewerId: String, readAtMillis: Long)

    // --- Bildirimler ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeNotifications(userId: String): Flow<List<NotificationEntity>>

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllNotificationsRead(userId: String)

    // --- Cüzdan ve İşlemler ---
    @Query("SELECT * FROM wallets WHERE userId = :userId LIMIT 1")
    fun observeWallet(userId: String): Flow<WalletEntity?>

    @Query("SELECT * FROM wallets WHERE userId = :userId LIMIT 1")
    suspend fun getWallet(userId: String): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallet(wallet: WalletEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun clearTransactions(userId: String)

    @Query("SELECT * FROM transactions WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeTransactions(userId: String): Flow<List<TransactionEntity>>

    // --- Konuşmacı İstekleri, Oda Üye Yetkileri, PK Geçmişi, Hediye Geçmişi & Anti-Replay ---
    @Query("SELECT * FROM room_speaker_requests WHERE roomId = :roomId AND status = 'PENDING' ORDER BY createdAtMillis ASC")
    fun observePendingSpeakerRequests(roomId: String): Flow<List<SpeakerRequestEntity>>

    @Query("SELECT * FROM room_speaker_requests WHERE id = :requestId LIMIT 1")
    suspend fun getSpeakerRequestById(requestId: String): SpeakerRequestEntity?

    @Query("SELECT * FROM room_speaker_requests WHERE roomId = :roomId AND userId = :userId AND status = 'PENDING' LIMIT 1")
    suspend fun getPendingSpeakerRequestForUser(roomId: String, userId: String): SpeakerRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeakerRequest(request: SpeakerRequestEntity)

    @Query("UPDATE room_speaker_requests SET status = :status WHERE id = :requestId")
    suspend fun updateSpeakerRequestStatus(requestId: String, status: String)

    @Query("UPDATE room_speaker_requests SET status = :nextStatus, processingStartedAtMillis = CASE WHEN :nextStatus = 'PROCESSING' THEN :processingStartedAtMillis ELSE NULL END WHERE id = :requestId AND roomId = :roomId AND status = 'PENDING'")
    suspend fun claimPendingSpeakerRequest(requestId: String, roomId: String, nextStatus: String, processingStartedAtMillis: Long): Int

    @Query("UPDATE room_speaker_requests SET status = :nextStatus, processingStartedAtMillis = NULL WHERE id = :requestId AND status = 'PROCESSING'")
    suspend fun finishSpeakerRequestProcessing(requestId: String, nextStatus: String): Int

    @Query("UPDATE room_speaker_requests SET status = 'PENDING', processingStartedAtMillis = NULL WHERE status = 'PROCESSING' AND processingStartedAtMillis IS NOT NULL AND processingStartedAtMillis <= :cutoffMillis")
    suspend fun recoverStaleSpeakerRequestClaims(cutoffMillis: Long): Int

    @Query("SELECT * FROM room_member_states WHERE roomId = :roomId ORDER BY updatedAtMillis DESC")
    fun observeRoomMemberStates(roomId: String): Flow<List<RoomMemberStateEntity>>

    @Query(
        "SELECT s.roomId, s.userId, s.username, s.role, s.isBannedFromChat, s.isKicked, s.updatedAtMillis, " +
            "COALESCE(e.invisibleRoomEntry, 0) AS isIdentityHidden " +
            "FROM room_member_states AS s " +
            "LEFT JOIN user_economy_progress AS e ON e.userId = s.userId " +
            "WHERE s.roomId = :roomId ORDER BY s.updatedAtMillis DESC"
    )
    fun observeRoomMemberStatesWithPrivacy(roomId: String): Flow<List<RoomMemberPrivacyRow>>

    @Query("SELECT * FROM room_member_states WHERE roomId = :roomId AND userId = :userId LIMIT 1")
    suspend fun getRoomMemberState(roomId: String, userId: String): RoomMemberStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomMemberState(state: RoomMemberStateEntity)

    @Query("SELECT * FROM room_pk_history WHERE roomId = :roomId ORDER BY endedAtMillis DESC LIMIT 30")
    fun observePkHistory(roomId: String): Flow<List<PkHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPkHistory(history: PkHistoryEntity)

    @Query("SELECT * FROM gift_history WHERE roomId = :roomId ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeRoomGiftHistory(roomId: String): Flow<List<GiftHistoryEntity>>

    @Query(
        "SELECT g.id, g.roomId, g.senderId, g.senderUsername, g.recipientId, g.recipientUsername, " +
            "g.giftName, g.coinCost, g.diamondReward, g.createdAtMillis, " +
            "COALESCE(se.invisibleRoomEntry, 0) AS isSenderIdentityHidden, " +
            "COALESCE(re.invisibleRoomEntry, 0) AS isRecipientIdentityHidden " +
            "FROM gift_history AS g " +
            "LEFT JOIN user_economy_progress AS se ON se.userId = g.senderId " +
            "LEFT JOIN user_economy_progress AS re ON re.userId = g.recipientId " +
            "WHERE g.roomId = :roomId ORDER BY g.createdAtMillis DESC LIMIT 100"
    )
    fun observeRoomGiftHistoryWithPrivacy(roomId: String): Flow<List<RoomGiftHistoryPrivacyRow>>

    @Query(
        "SELECT g.senderId AS userId, MAX(g.senderUsername) AS username, " +
            "SUM(g.coinCost) AS totalCoinsOrDiamonds, COUNT(*) AS giftCount, " +
            "COALESCE(MAX(e.invisibleRoomEntry), 0) AS isIdentityHidden " +
            "FROM gift_history AS g " +
            "LEFT JOIN user_economy_progress AS e ON e.userId = g.senderId " +
            "WHERE g.roomId = :roomId GROUP BY g.senderId " +
            "ORDER BY totalCoinsOrDiamonds DESC LIMIT 15"
    )
    fun observeRoomGiftLeaderboardWithPrivacy(roomId: String): Flow<List<RoomGiftLeaderboardPrivacyRow>>

    @Query("SELECT * FROM gift_history WHERE senderId = :userId OR recipientId = :userId ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeUserGiftHistory(userId: String): Flow<List<GiftHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGiftHistory(gift: GiftHistoryEntity)

    @Query("SELECT * FROM claimed_nonces WHERE nonceKey = :nonceKey LIMIT 1")
    suspend fun getClaimedNonce(nonceKey: String): ClaimedNonceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClaimedNonce(nonce: ClaimedNonceEntity)

    @Query("SELECT * FROM users WHERE agencyId = :agencyId ORDER BY lastSeenAtMillis DESC")
    fun observeUsersInAgency(agencyId: String): Flow<List<UserEntity>>
}
