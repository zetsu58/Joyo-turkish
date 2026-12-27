package com.example.data.repository

import android.app.Activity
import com.android.billingclient.api.Purchase
import com.example.data.billing.BillingAvailability
import com.example.data.billing.PlayBillingCoordinator
import com.example.data.billing.PlayPurchaseOutcome
import com.example.data.local.AccountDao
import com.example.data.local.BannedIdentifierEntity
import com.example.data.local.BlockEntity
import com.example.data.local.CallSessionEntity
import com.example.data.local.ClaimedNonceEntity
import com.example.data.local.DirectMessageEntity
import com.example.data.local.FeatureDao
import com.example.data.local.FriendshipEntity
import com.example.data.local.GiftHistoryEntity
import com.example.data.local.InterestEntity
import com.example.data.local.ModerationActionEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.RecentMatchEntity
import com.example.data.local.ReportEntity
import com.example.data.local.SessionDataStore
import com.example.data.local.TransactionEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserInterestCrossRef
import com.example.data.local.UserWithInterests
import com.example.data.local.WalletEntity
import com.example.data.remote.BlockedPeerDto
import com.example.data.remote.DirectCallInviteCreateRequestDto
import com.example.data.remote.DirectCallInviteDto
import com.example.data.remote.DirectCallInviteResponseRequestDto
import com.example.data.remote.DirectCallInviteStatusDto
import com.example.data.remote.DirectCallMediaTokenDto
import com.example.data.remote.PublicProfileDto
import com.example.data.remote.SocialActorMessagesResponseDto
import com.example.data.remote.SocialActorMessageDto
import com.example.data.remote.SocialActorMessageCreateRequestDto
import com.example.data.remote.KarsimaApiService
import com.example.domain.matching.MatchingEngine
import com.example.domain.matching.NextSwipeDecision
import com.example.domain.matching.NextSwipeRateLimiter
import com.example.domain.model.AccountStatus
import com.example.domain.model.ActiveCallSession
import com.example.domain.model.CallMode
import com.example.domain.model.CoinCatalog
import com.example.domain.model.CoinPackage
import com.example.domain.model.DirectMessage
import com.example.domain.model.FilterRelaxLevel
import com.example.domain.model.FriendItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.Gender
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.GiftType
import com.example.domain.model.HostStatus
import com.example.domain.model.MatchFilter
import com.example.domain.model.ModerationActionType
import com.example.domain.model.ModerationAuditEntry
import com.example.domain.model.ModerationStats
import com.example.domain.model.NotificationItem
import com.example.domain.model.PeerCandidate
import com.example.domain.model.PlayBillingProductSpec
import com.example.domain.model.ReportItem
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportStatus
import com.example.domain.model.TransactionStatus
import com.example.domain.model.UserProfile
import com.example.domain.model.UserSettingsPreferences
import com.example.domain.model.VoiceIcebreakerCatalog
import com.example.domain.model.VoiceVibe
import com.example.domain.model.WalletSummary
import com.example.domain.model.WalletTransaction
import com.example.safety.SafetyModerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.util.UUID

class JoyoFeatureRepository(
    private val accountDao: AccountDao,
    private val featureDao: FeatureDao,
    private val sessionDataStore: SessionDataStore,
    private val nextRateLimiter: NextSwipeRateLimiter = NextSwipeRateLimiter(),
    private val reportRateLimiter: SimpleRateLimiter = SimpleRateLimiter(maxAttempts = 8, windowMillis = 60_000L),
    private val messageRateLimiter: SimpleRateLimiter = SimpleRateLimiter(maxAttempts = 25, windowMillis = 60_000L),
    private val apiService: KarsimaApiService? = null,
    private val playBillingCoordinator: PlayBillingCoordinator? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    val settingsFlow: Flow<UserSettingsPreferences> = sessionDataStore.settingsFlow

    fun observeOnlineCount(): Flow<Int> = featureDao.observeOnlineUsersCount()

    fun observeBlockedUsers(userId: String): Flow<List<UserProfile>> =
        featureDao.observeBlockedUsers(userId).map { list ->
            list.map { it.toProfile(emptyList()) }
        }

    suspend fun fetchPublicProfile(targetUserId: String): Result<PublicProfileDto> = runCatching {
        require(targetUserId.isNotBlank()) { "Profil kimliği boş olamaz." }
        val api = apiService
            ?: throw IllegalStateException("Herkese açık profil için sunucu bağlantısı gerekli.")
        val token = sessionDataStore.sessionFlow.first().accessToken
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Profili görüntülemek için yeniden giriş yap.")
        val response = api.fetchPublicProfile("Bearer " + token, targetUserId)
        if (!response.isSuccessful) {
            val message = when (response.code()) {
                401, 403 -> "Bu profili görüntüleme yetkin yok veya oturumun sona ermiş."
                404 -> "Profil referansının süresi dolmuş olabilir. Moment akışını yenile."
                429 -> "Çok sık profil görüntülüyorsun. Biraz sonra tekrar dene."
                else -> "Profil sunucudan alınamadı (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body() ?: throw IllegalStateException("Profil sunucusu boş yanıt döndürdü.")
    }


    suspend fun fetchPublicProfileByActorRef(actorRef: String): Result<PublicProfileDto> = runCatching {
        require(actorRef.isNotBlank() && actorRef.length <= 2048) { "Profil referansı geçersiz." }
        val api = apiService ?: throw IllegalStateException("Profil için sunucu bağlantısı gerekli.")
        val token = sessionDataStore.sessionFlow.first().accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val response = api.fetchPublicProfileByActorRef("Bearer " + token, actorRef)
        if (!response.isSuccessful) {
            val message = when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Bu profili görüntüleme yetkin yok veya kullanıcı engellenmiş."
                404 -> "Profil referansının süresi dolmuş. Akışı yenile."
                429 -> "Çok sık profil görüntülüyorsun. Biraz sonra tekrar dene."
                else -> "Profil sunucudan alınamadı (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body() ?: throw IllegalStateException("Profil sunucusu boş yanıt döndürdü.")
    }

    suspend fun fetchMessagesByActorRef(actorRef: String): Result<List<SocialActorMessageDto>> = runCatching {
        require(actorRef.isNotBlank() && actorRef.length <= 2048) { "Kullanıcı referansı geçersiz." }
        val api = apiService ?: throw IllegalStateException("Mesajlar için sunucu bağlantısı gerekli.")
        val token = sessionDataStore.sessionFlow.first().accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val response = api.fetchMessagesByActorRef("Bearer " + token, actorRef)
        if (!response.isSuccessful) {
            val message = when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Bu kullanıcıyla sohbet engellenmiş."
                404 -> "Sohbet referansının süresi dolmuş. Moment akışını yenileyip tekrar aç."
                429 -> "Çok sık mesaj isteği gönderildi. Biraz sonra tekrar dene."
                else -> "Mesajlar alınamadı (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body()?.messages ?: throw IllegalStateException("Mesaj sunucusu boş yanıt döndürdü.")
    }

    suspend fun sendMessageByActorRef(actorRef: String, body: String): Result<SocialActorMessageDto> = runCatching {
        val cleanBody = body.trim().take(500)
        require(actorRef.isNotBlank() && actorRef.length <= 2048 && cleanBody.isNotBlank()) {
            "Mesaj veya kullanıcı referansı geçersiz."
        }
        val api = apiService ?: throw IllegalStateException("Mesaj göndermek için sunucu bağlantısı gerekli.")
        val token = sessionDataStore.sessionFlow.first().accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val response = api.sendMessageByActorRef(
            "Bearer " + token, actorRef, SocialActorMessageCreateRequestDto(cleanBody)
        )
        if (!response.isSuccessful) {
            val message = when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Bu kullanıcıyla mesajlaşma engellenmiş."
                404 -> "Sohbet referansının süresi dolmuş. Moment akışını yenileyip tekrar dene."
                429 -> "Mesaj sınırına ulaştın. Biraz sonra tekrar dene."
                else -> "Mesaj gönderilemedi (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body() ?: throw IllegalStateException("Mesaj sunucusu boş yanıt döndürdü.")
    }

    suspend fun fetchActorFriends(): Result<List<com.example.data.remote.ActorFriendDto>> = runCatching {
        val api = apiService ?: throw IllegalStateException("Arkadaş listesi için sunucu bağlantısı gerekli.")
        val token = actorActionToken()
        val response = api.fetchActorFriends("Bearer " + token)
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Arkadaş listesine erişim izni yok."
                429 -> "Çok sık istek gönderildi. Biraz sonra tekrar dene."
                else -> "Arkadaş listesi alınamadı (HTTP ${response.code()})."
            }
        )
        response.body()?.friends?.also { list ->
            require(list.all { it.actorRef.startsWith("v1.") && it.actorRef.length <= 2048 }) {
                "Sunucudan geçersiz arkadaş referansı alındı."
            }
        } ?: throw IllegalStateException("Arkadaş listesi boş yanıt döndürdü.")
    }

    suspend fun fetchActorFriendRequests(): Result<List<com.example.data.remote.ActorFriendRequestDto>> = runCatching {
        val api = apiService ?: throw IllegalStateException("Arkadaşlık istekleri için sunucu bağlantısı gerekli.")
        val token = actorActionToken()
        val response = api.fetchActorFriendRequests("Bearer " + token)
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Arkadaşlık isteklerine erişim izni yok."
                429 -> "Çok sık istek gönderildi. Biraz sonra tekrar dene."
                else -> "Arkadaşlık istekleri alınamadı (HTTP ${response.code()})."
            }
        )
        response.body()?.requests?.also { list ->
            require(list.all { it.actorRef.startsWith("v1.") && it.actorRef.length <= 2048 }) {
                "Sunucudan geçersiz istek referansı alındı."
            }
        } ?: throw IllegalStateException("Arkadaşlık istekleri boş yanıt döndürdü.")
    }

    suspend fun fetchBlockedUsers(userId: String): Result<List<BlockedPeerDto>> = runCatching {
        if (apiService == null) {
            return@runCatching featureDao.observeBlockedUsers(userId).first().map { user ->
                BlockedPeerDto(
                    userId = user.id,
                    username = user.username,
                    createdAt = "",
                    city = user.city,
                    country = user.country
                )
            }
        }
        val token = sessionDataStore.sessionFlow.first().accessToken
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Engellenenler listesi için yeniden giriş yap.")
        val response = apiService.fetchBlockedUsers("Bearer " + token)
        if (!response.isSuccessful) {
            throw IllegalStateException("Engellenenler listesi sunucudan alınamadı (HTTP ${response.code()}).")
        }
        response.body()?.blocks
            ?: throw IllegalStateException("Engellenenler listesi boş yanıt döndürdü.")
    }

    fun observeAllReports(): Flow<List<ReportItem>> =
        featureDao.observeAllReports().map { entities ->
            entities.map { entity ->
                val reporterName = featureDao.getUserById(entity.reporterId)?.username ?: "anonim"
                val targetName = featureDao.getUserById(entity.targetId)?.username ?: "kullanıcı"
                ReportItem(
                    id = entity.id,
                    reporterId = entity.reporterId,
                    reporterUsername = reporterName,
                    targetId = entity.targetId,
                    targetUsername = targetName,
                    reason = ReportReason.entries.firstOrNull { it.name == entity.reason } ?: ReportReason.OTHER,
                    note = entity.note,
                    sessionId = entity.sessionId,
                    status = ReportStatus.entries.firstOrNull { it.name == entity.status } ?: ReportStatus.OPEN,
                    isCriticalPriority = entity.isCriticalPriority,
                    reviewedBy = entity.reviewedBy,
                    createdAtMillis = entity.createdAtMillis
                )
            }
        }

    fun observeModerationActions(): Flow<List<ModerationAuditEntry>> =
        featureDao.observeModerationActions().map { list ->
            list.map { entity ->
                val targetName = featureDao.getUserById(entity.userId)?.username ?: entity.userId.take(8)
                ModerationAuditEntry(
                    id = entity.id,
                    adminId = entity.adminId,
                    userId = entity.userId,
                    targetUsername = targetName,
                    action = ModerationActionType.entries.firstOrNull { it.name == entity.action }
                        ?: ModerationActionType.WARNING,
                    reason = entity.reason,
                    expiresAtMillis = entity.expiresAtMillis,
                    createdAtMillis = entity.createdAtMillis
                )
            }
        }

    fun observeFriends(currentUserId: String): Flow<List<FriendItem>> =
        featureDao.observeUserFriendships(currentUserId).map { friendships ->
            friendships.mapNotNull { fs ->
                val peerId = if (fs.userA == currentUserId) fs.userB else fs.userA
                val peerWithInterests = accountDao.getUserWithInterests(peerId) ?: return@mapNotNull null
                val peerUser = peerWithInterests.user
                if (peerUser.status == AccountStatus.BANNED.name ||
                    peerUser.status == AccountStatus.PENDING_DELETION.name
                ) {
                    return@mapNotNull null
                }
                val convKey = conversationKey(currentUserId, peerId)
                val lastMsg = featureDao.getLastMessage(convKey)
                val unread = featureDao.countUnreadInConversation(convKey, currentUserId)
                val status = when (fs.status) {
                    "ACCEPTED" -> FriendshipStatus.ACCEPTED
                    "PENDING" -> if (fs.requesterId == currentUserId) {
                        FriendshipStatus.PENDING_OUTGOING
                    } else {
                        FriendshipStatus.PENDING_INCOMING
                    }
                    else -> return@mapNotNull null
                }
                FriendItem(
                    friendshipId = fs.id,
                    peer = peerWithInterests.toProfile(),
                    status = status,
                    isOnlineVisible = peerUser.isOnline && !peerUser.hideOnlineStatus,
                    lastMessagePreview = lastMsg?.body,
                    unreadCount = unread
                )
            }
        }

    fun observeConversation(userId: String, peerId: String): Flow<List<DirectMessage>> =
        featureDao.observeConversation(conversationKey(userId, peerId)).map { list ->
            list.map {
                DirectMessage(
                    id = it.id,
                    fromId = it.fromId,
                    toId = it.toId,
                    body = it.body,
                    readAtMillis = it.readAtMillis,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    fun observeNotifications(userId: String): Flow<List<NotificationItem>> =
        featureDao.observeNotifications(userId).map { list ->
            list.map {
                NotificationItem(
                    id = it.id,
                    type = it.type,
                    title = it.title,
                    body = it.body,
                    isRead = it.isRead,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    fun observeWallet(userId: String): Flow<WalletSummary> =
        featureDao.observeWallet(userId).map { wallet ->
            WalletSummary(
                userId = userId,
                coinBalance = wallet?.coinBalance ?: 0L,
                diamondBalance = wallet?.diamondBalance ?: 0L,
                isVip = wallet?.isVip ?: false,
                vipExpiresAtMillis = wallet?.vipExpiresAtMillis
            )
        }

    fun observeTransactions(userId: String): Flow<List<WalletTransaction>> =
        featureDao.observeTransactions(userId).map { list ->
            list.map {
                WalletTransaction(
                    id = it.id,
                    type = it.type,
                    amount = it.amount,
                    description = it.description,
                    createdAtMillis = it.createdAtMillis,
                    status = it.status,
                    referenceCode = it.referenceCode
                )
            }
        }

    fun observeUserGiftHistory(userId: String): Flow<List<GiftHistoryEntry>> =
        featureDao.observeUserGiftHistory(userId).map { list ->
            list.map { row ->
                GiftHistoryEntry(
                    id = row.id,
                    roomId = row.roomId,
                    senderId = row.senderId,
                    senderUsername = row.senderUsername,
                    recipientId = row.recipientId,
                    recipientUsername = row.recipientUsername,
                    giftType = GiftType.entries.firstOrNull { it.name == row.giftName } ?: GiftType.COFFEE,
                    coinCost = row.coinCost,
                    diamondReward = row.diamondReward,
                    createdAtMillis = row.createdAtMillis
                )
            }
        }

    suspend fun syncPrivacySettingsFromServer(userId: String) {
        val service = apiService ?: return
        if (userId.isBlank()) return
        val token = sessionDataStore.sessionFlow.first().accessToken
            ?.takeIf { it.isNotBlank() }
            ?: return
        val response = service.fetchPrivacySettings("Bearer $token")
        if (!response.isSuccessful) {
            throw IllegalStateException("Gizlilik ayarları sunucudan alınamadı (HTTP ${response.code()}).")
        }
        val remote = response.body()
            ?: throw IllegalStateException("Sunucudan boş gizlilik ayarı yanıtı geldi.")
        val local = sessionDataStore.settingsFlow.first()
        sessionDataStore.saveSettings(
            local.copy(
                anonymousEverywhere = remote.anonymousEverywhere ?: local.anonymousEverywhere,
                anonymousLeaderboard = remote.anonymousLeaderboard ?: local.anonymousLeaderboard,
                invisibleRoomEntry = remote.invisibleRoomEntry ?: local.invisibleRoomEntry,
                hideWinnerNotifications = remote.hideWinnerNotifications ?: local.hideWinnerNotifications,
                protectProfile = remote.protectProfile ?: local.protectProfile,
                hideAge = remote.hideAge ?: local.hideAge,
                messageCloudSyncEnabled = remote.messageCloudSyncEnabled ?: local.messageCloudSyncEnabled,
                hideCharmLevel = remote.hideCharmLevel ?: local.hideCharmLevel,
                hidePublisherBadge = remote.hidePublisherBadge ?: local.hidePublisherBadge,
                hideProfileViewHistory = remote.hideProfileViewHistory ?: local.hideProfileViewHistory,
                disableGreeting = remote.disableGreeting ?: local.disableGreeting
            )
        )
    }

    suspend fun saveSettings(settings: UserSettingsPreferences, userId: String?) {
        val service = apiService
        if (service != null && !userId.isNullOrBlank()) {
            val token = sessionDataStore.sessionFlow.first().accessToken
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Oturum süresi dolmuş. Gizlilik ayarları sunucuya kaydedilemedi.")
            val previous = sessionDataStore.settingsFlow.first()
            val privacyPatch = com.example.data.remote.PrivacySettingsDto(
                anonymousEverywhere = settings.anonymousEverywhere.takeIf { it != previous.anonymousEverywhere },
                anonymousLeaderboard = settings.anonymousLeaderboard.takeIf { it != previous.anonymousLeaderboard },
                invisibleRoomEntry = settings.invisibleRoomEntry.takeIf { it != previous.invisibleRoomEntry },
                hideWinnerNotifications = settings.hideWinnerNotifications.takeIf { it != previous.hideWinnerNotifications },
                protectProfile = settings.protectProfile.takeIf { it != previous.protectProfile },
                hideAge = settings.hideAge.takeIf { it != previous.hideAge },
                messageCloudSyncEnabled = settings.messageCloudSyncEnabled.takeIf { it != previous.messageCloudSyncEnabled },
                hideCharmLevel = settings.hideCharmLevel.takeIf { it != previous.hideCharmLevel },
                hidePublisherBadge = settings.hidePublisherBadge.takeIf { it != previous.hidePublisherBadge },
                hideProfileViewHistory = settings.hideProfileViewHistory.takeIf { it != previous.hideProfileViewHistory },
                disableGreeting = settings.disableGreeting.takeIf { it != previous.disableGreeting }
            )
            if (listOf(
                privacyPatch.anonymousEverywhere, privacyPatch.anonymousLeaderboard,
                privacyPatch.invisibleRoomEntry, privacyPatch.hideWinnerNotifications,
                privacyPatch.protectProfile, privacyPatch.hideAge, privacyPatch.messageCloudSyncEnabled,
                privacyPatch.hideCharmLevel, privacyPatch.hidePublisherBadge,
                privacyPatch.hideProfileViewHistory, privacyPatch.disableGreeting
            ).any { it != null }) {
                val response = service.updatePrivacySettings("Bearer $token", privacyPatch)
                if (!response.isSuccessful) {
                    throw IllegalStateException("Gizlilik ayarları sunucuya kaydedilemedi (HTTP ${response.code()}).")
                }
            }
        }
        sessionDataStore.saveSettings(settings)
        if (!userId.isNullOrBlank()) {
            featureDao.getUserById(userId)?.let { user ->
                featureDao.updateUser(user.copy(hideOnlineStatus = settings.hideOnlineStatus))
            }
        }
    }

    suspend fun ensureWalletInitialized(userId: String) {
        val service = apiService
        if (service != null) {
            val response = runCatching { service.fetchWallet() }.getOrNull()
            val serverWallet = response?.takeIf { it.isSuccessful }?.body()
            if (serverWallet != null && serverWallet.userId == userId) {
                val now = clock()
                featureDao.upsertWallet(
                    WalletEntity(
                        userId = userId,
                        coinBalance = serverWallet.coinBalance.coerceAtLeast(0L),
                        diamondBalance = serverWallet.diamondBalance.coerceAtLeast(0L),
                        isVip = serverWallet.vipTier != "STANDARD" &&
                            (serverWallet.vipExpiresAtMillis ?: 0L) > now,
                        vipExpiresAtMillis = serverWallet.vipExpiresAtMillis,
                        updatedAtMillis = now
                    )
                )
                val transactionResponse = runCatching { service.fetchWalletTransactions(limit = 50) }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()
                if (transactionResponse != null) {
                    featureDao.clearTransactions(userId)
                    transactionResponse.forEach { row ->
                        featureDao.insertTransaction(
                            TransactionEntity(
                                id = row.id,
                                userId = userId,
                                type = row.type,
                                amount = row.amount,
                                description = row.description,
                                status = row.status,
                                referenceCode = row.referenceCode,
                                createdAtMillis = row.createdAtMillis
                            )
                        )
                    }
                }
                return
            }
            // Never replace an unknown server balance with a fabricated local balance.
            featureDao.upsertWallet(WalletEntity(userId = userId, updatedAtMillis = clock()))
            featureDao.clearTransactions(userId)
            return
        }

        // Offline/debug sessions may display a zero-balance wallet, never a simulated welcome credit.
        if (featureDao.getWallet(userId) == null) {
            featureDao.upsertWallet(WalletEntity(userId = userId, updatedAtMillis = clock()))
        }
    }

    suspend fun ensureLocalTestQueueSeeded() {
        val now = clock()
        val demoPeers = listOf(
            DemoPeerSeed(
                id = "demo_peer_elif",
                email = "elif.demo@joyo.local",
                username = "elif_kahve",
                birthDateIso = "1999-03-18",
                gender = Gender.WOMAN,
                country = "Türkiye",
                city = "İstanbul",
                bio = "Moda'da kahve ve sinema sohbetleri.",
                interests = listOf("Kahve", "Sinema", "Kitap"),
                phoneVerified = true,
                isVip = true
            ),
            DemoPeerSeed(
                id = "demo_peer_kaan",
                email = "kaan.demo@joyo.local",
                username = "kaan_ankara",
                birthDateIso = "1997-08-11",
                gender = Gender.MAN,
                country = "Türkiye",
                city = "Ankara",
                bio = "Müzik, teknoloji ve yeni rotalar.",
                interests = listOf("Müzik", "Teknoloji", "Seyahat"),
                phoneVerified = true,
                isVip = false
            ),
            DemoPeerSeed(
                id = "demo_peer_zeynep",
                email = "zeynep.demo@joyo.local",
                username = "zeynep_berlin",
                birthDateIso = "1996-11-02",
                gender = Gender.WOMAN,
                country = "Almanya",
                city = "Berlin",
                bio = "Gurbetten selam, dil pratiği ve tasarım.",
                interests = listOf("Dil Pratiği", "Tasarım", "Sanat"),
                phoneVerified = false,
                isVip = false
            ),
            DemoPeerSeed(
                id = "demo_peer_emre",
                email = "emre.demo@joyo.local",
                username = "emre_izmir",
                birthDateIso = "2000-01-25",
                gender = Gender.MAN,
                country = "Türkiye",
                city = "İzmir",
                bio = "Kordon yürüyüşü, podcast ve kahve.",
                interests = listOf("Podcast", "Kahve", "Spor"),
                phoneVerified = true,
                isVip = false
            )
        )

        demoPeers.forEach { seed ->
            if (featureDao.getUserById(seed.id) == null) {
                accountDao.insertUser(
                    UserEntity(
                        id = seed.id,
                        email = seed.email,
                        username = seed.username,
                        birthDateIso = seed.birthDateIso,
                        gender = seed.gender.name,
                        country = seed.country,
                        city = seed.city,
                        bio = seed.bio,
                        emailVerified = true,
                        phoneVerified = seed.phoneVerified,
                        kvkkAcceptedAtMillis = now,
                        status = AccountStatus.ACTIVE.name,
                        createdAtMillis = now - 30L * 24 * 60 * 60 * 1000,
                        lastSeenAtMillis = now,
                        isOnline = true,
                        isVip = seed.isVip,
                        isSimulatedPeer = true
                    )
                )
                accountDao.replaceUserInterests(seed.id, seed.interests)
                ensureWalletInitialized(seed.id)
            }
        }
    }

    fun checkNextSwipeRateLimit(): NextSwipeDecision = nextRateLimiter.tryAdvance()

    fun resetSwipeRateLimit() {
        nextRateLimiter.reset()
    }

    suspend fun findAndStartMatch(
        requester: UserProfile,
        filter: MatchFilter,
        relaxLevel: FilterRelaxLevel,
        waitDurationMillis: Long
    ): Result<ActiveCallSession?> = runCatching {
        val now = clock()
        val blocked = featureDao.getMutuallyBlockedUserIds(requester.id)
        val reported = featureDao.getMutuallyReportedUserIds(requester.id)
        val excluded = (blocked + reported).toSet()
        val recent = featureDao.getRecentMatchedPeerIds(requester.id)

        val rawCandidates = featureDao.getActivePeerCandidates(requester.id)
        val dayAgo = now - 24L * 60L * 60L * 1000L
        val candidates = rawCandidates.map { item ->
            val reports24h = featureDao.countDistinctReportersSince(item.user.id, dayAgo)
            val totalReports = featureDao.countReportsForTarget(item.user.id)
            PeerCandidate(
                profile = item.toProfile(),
                filter = MatchFilter(mode = filter.mode),
                mode = filter.mode,
                reportCountLast24h = reports24h,
                totalReports = totalReports,
                isOnline = item.user.isOnline,
                hideOnlineStatus = item.user.hideOnlineStatus,
                isVip = item.user.isVip,
                isSimulatedLocalPeer = item.user.isSimulatedPeer
            )
        }

        val best = MatchingEngine.findBestMatch(
            requester = requester,
            requesterFilter = filter,
            candidates = candidates,
            excludedUserIds = excluded,
            recentPeerIds = recent,
            relaxLevel = relaxLevel,
            nowMillis = now
        ) ?: return@runCatching null

        val sessionId = UUID.randomUUID().toString()
        featureDao.insertCallSession(
            CallSessionEntity(
                id = sessionId,
                userA = requester.id,
                userB = best.profile.id,
                mode = filter.mode.name,
                waitDurationMillis = waitDurationMillis,
                startedAtMillis = now
            )
        )
        featureDao.upsertRecentMatch(
            RecentMatchEntity(
                userId = requester.id,
                matchedPeerId = best.profile.id,
                matchedAtMillis = now
            )
        )

        ActiveCallSession(
            sessionId = sessionId,
            peer = best.profile,
            peerIsVip = best.isVip,
            peerIsSimulated = best.isSimulatedLocalPeer,
            mode = CallMode.AUDIO,
            vibe = filter.vibe,
            icebreakerPrompt = VoiceIcebreakerCatalog.prompts.random(),
            isInitiator = true,
            startedAtMillis = now,
            iceServersSummary = listOf(
                "stun:stun.l.google.com:19302",
                "turn:ephemeral-coturn-pending"
            )
        )
    }

    suspend fun finishCallSession(sessionId: String, endReason: String) {
        featureDao.finishCallSession(sessionId, clock(), endReason)
    }

    suspend fun startDirectCallWithFriend(
        requesterId: String,
        friend: UserProfile,
        mode: CallMode
    ): Result<ActiveCallSession> = runCatching {
        val now = clock()
        val sessionId = UUID.randomUUID().toString()
        featureDao.insertCallSession(
            CallSessionEntity(
                id = sessionId,
                userA = requesterId,
                userB = friend.id,
                mode = mode.name,
                waitDurationMillis = 0L,
                startedAtMillis = now
            )
        )
        ActiveCallSession(
            sessionId = sessionId,
            peer = friend,
            peerIsVip = false,
            peerIsSimulated = false,
            mode = CallMode.AUDIO,
            vibe = VoiceVibe.SERBEST,
            icebreakerPrompt = VoiceIcebreakerCatalog.prompts.random(),
            isInitiator = true,
            startedAtMillis = now
        )
    }

    // --- Engelleme ve Şikayet / Moderasyon ---

    suspend fun fetchDiscoveryUsers(
        page: Int = 1,
        gender: String? = null,
        country: String? = null,
        city: String? = null,
        interest: String? = null,
        minAge: Int? = null,
        maxAge: Int? = null
    ): Result<List<com.example.data.remote.DiscoveryUserDto>> = runCatching {
        require(page in 1..50) { "Keşfet sayfası geçersiz." }
        require(minAge == null || minAge >= 18) { "Keşfet yalnızca 18 yaş ve üzeri içindir." }
        require(maxAge == null || maxAge >= 18) { "Yaş filtresi geçersiz." }
        require(minAge == null || maxAge == null || minAge <= maxAge) { "Yaş aralığı geçersiz." }
        val api = apiService ?: throw IllegalStateException("Keşfet için sunucu bağlantısı gerekli.")
        val response = api.fetchDiscoveryUsers(
            "Bearer " + actorActionToken(), page, 20, gender, country, city, interest, minAge, maxAge
        )
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Keşfet için doğrulanmış hesap gerekli."
                429 -> "Çok sık istek gönderildi. Biraz sonra tekrar dene."
                else -> "Keşfet listesi alınamadı (HTTP ${response.code()})."
            }
        )
        response.body()?.users?.also { users ->
            require(users.all { it.actorRef.startsWith("v1.") && it.actorRef.length <= 2048 }) {
                "Sunucudan geçersiz profil referansı alındı."
            }
        } ?: throw IllegalStateException("Keşfet sunucusu boş yanıt döndürdü.")
    }

    suspend fun submitDiscoverySwipe(
        actorRef: String,
        action: String
    ): Result<com.example.data.remote.DiscoverySwipeResponseDto> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Profil referansı geçersiz." }
        require(action == "LIKE" || action == "PASS") { "Keşfet işlemi geçersiz." }
        val api = apiService ?: throw IllegalStateException("Keşfet için sunucu bağlantısı gerekli.")
        val response = api.submitDiscoverySwipe(
            "Bearer " + actorActionToken(),
            com.example.data.remote.DiscoverySwipeRequestDto(actorRef, action)
        )
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Bu profil ile işlem yapılamıyor."
                404 -> "Profil artık keşfedilemiyor. Listeyi yenile."
                429 -> "Beğeni sınırına ulaştın. Biraz sonra tekrar dene."
                else -> "Keşfet işlemi kaydedilemedi (HTTP ${response.code()})."
            }
        )
        response.body() ?: throw IllegalStateException("Keşfet işlemi boş yanıt döndürdü.")
    }

    suspend fun fetchDiscoveryMatches(): Result<List<com.example.data.remote.DiscoveryMatchDto>> = runCatching {
        val api = apiService ?: throw IllegalStateException("Eşleşmeler için sunucu bağlantısı gerekli.")
        val response = api.fetchDiscoveryMatches("Bearer " + actorActionToken())
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş. Yeniden giriş yap."
                403 -> "Eşleşmelerine erişilemiyor."
                429 -> "Çok sık istek gönderildi. Biraz sonra tekrar dene."
                else -> "Eşleşmeler alınamadı (HTTP ${response.code()})."
            }
        )
        response.body()?.matches?.also { matches ->
            require(matches.all { it.actorRef.startsWith("v1.") && it.actorRef.length <= 2048 }) {
                "Sunucudan geçersiz eşleşme referansı alındı."
            }
        } ?: throw IllegalStateException("Eşleşme sunucusu boş yanıt döndürdü.")
    }

    private suspend fun actorActionToken(): String =
        sessionDataStore.sessionFlow.first().accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")

    suspend fun sendFriendRequestByActorRef(actorRef: String): Result<String> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val response = service.sendFriendRequestByActorRef("Bearer " + actorActionToken(), actorRef)
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş."
                403 -> "Bu kullanıcıyla arkadaşlık isteği gönderilemiyor."
                404 -> "Kullanıcı referansının süresi dolmuş. Akışı yenile."
                429 -> "Arkadaşlık isteği sınırına ulaştın."
                else -> "Arkadaşlık isteği gönderilemedi (HTTP ${response.code()})."
            }
        )
        if (response.body()?.accepted == true) "Zaten arkadaşsınız." else "Arkadaşlık isteği gönderildi."
    }

    suspend fun acceptFriendRequestByActorRef(actorRef: String): Result<Unit> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val response = service.acceptFriendRequestByActorRef("Bearer " + actorActionToken(), actorRef)
        if (!response.isSuccessful) throw IllegalStateException("Arkadaşlık isteği onaylanamadı (HTTP ${response.code()}).")
    }

    suspend fun declineFriendRequestByActorRef(actorRef: String): Result<Unit> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val response = service.declineFriendRequestByActorRef("Bearer " + actorActionToken(), actorRef)
        if (!response.isSuccessful) throw IllegalStateException("Arkadaşlık isteği reddedilemedi (HTTP ${response.code()}).")
    }

    suspend fun blockActorByRef(actorRef: String): Result<Unit> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val response = service.blockActorByReference("Bearer " + actorActionToken(), actorRef)
        if (!response.isSuccessful) throw IllegalStateException("Kullanıcı engellenemedi (HTTP ${response.code()}).")
    }

    suspend fun unblockActorByRef(actorRef: String): Result<Unit> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val response = service.unblockActorByReference("Bearer " + actorActionToken(), actorRef)
        if (!response.isSuccessful) throw IllegalStateException("Engel kaldırılamadı (HTTP ${response.code()}).")
    }

    suspend fun reportActorByRef(actorRef: String, reason: ReportReason, details: String): Result<Unit> = runCatching {
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val service = apiService ?: throw IllegalStateException("Sosyal servis kullanılamıyor.")
        val safeDetails = SafetyModerator.sanitizePlainText(details, 500)
        val apiReason = when (reason) {
            ReportReason.INAPPROPRIATE_AUDIO -> "INAPPROPRIATE_CONTENT"
            ReportReason.SCAM -> "OTHER"
            else -> reason.name
        }
        val response = service.reportActorByReference(
            "Bearer " + actorActionToken(), actorRef,
            com.example.data.remote.SocialActorReportRequestDto(apiReason, safeDetails)
        )
        if (!response.isSuccessful) throw IllegalStateException(
            when (response.code()) {
                401 -> "Oturum süresi dolmuş."
                403 -> "Bu işlem gerçekleştirilemiyor."
                404 -> "Kullanıcı referansının süresi dolmuş. Akışı yenile."
                429 -> "Şikayet sınırına ulaştın. Daha sonra tekrar dene."
                else -> "Şikayet gönderilemedi (HTTP ${response.code()})."
            }
        )
    }

    suspend fun blockUser(blockerId: String, blockedId: String): Result<Unit> = runCatching {
        if (apiService != null) {
            val token = sessionDataStore.sessionFlow.first().accessToken
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Oturum süresi dolmuş. Kullanıcı engellemek için yeniden giriş yap.")
            val response = apiService.blockUser("Bearer " + token, blockedId)
            if (!response.isSuccessful) throw IllegalStateException("Engelleme sunucuya kaydedilemedi (HTTP ${response.code()}).")
        }
        featureDao.insertBlock(
            BlockEntity(
                blockerId = blockerId,
                blockedId = blockedId,
                createdAtMillis = clock()
            )
        )
    }

    suspend fun unblockUser(blockerId: String, blockedId: String): Result<Unit> = runCatching {
        if (apiService != null) {
            val token = sessionDataStore.sessionFlow.first().accessToken
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Oturum süresi dolmuş. Engel kaldırmak için yeniden giriş yap.")
            val response = apiService.unblockUser("Bearer " + token, blockedId)
            if (!response.isSuccessful) throw IllegalStateException("Engel sunucuda kaldırılamadı (HTTP ${response.code()}).")
        }
        featureDao.deleteBlock(blockerId, blockedId)
    }

    /**
     * Bölüm 4.5:
     * - Şikayet edilen kişi şikayet edene bir daha gösterilmez (otomatik blok).
     * - 24 saatte farklı 3 kişiden şikayet gelirse otomatik geçici askıya alma ve manuel inceleme.
     * - Reşit olmayan şüphesi taşıyan şikayet en yüksek öncelikli kuyruğa düşer.
     */
    suspend fun submitReport(
        reporterId: String,
        targetId: String,
        reason: ReportReason,
        note: String,
        sessionId: String?
    ): Result<Boolean> = runCatching {
        reportRateLimiter.checkAndRecord("report:$reporterId")
        val now = clock()
        val cleanNote = SafetyModerator.sanitizePlainText(note, 300)
        val reportId = UUID.randomUUID().toString()

        featureDao.insertReport(
            ReportEntity(
                id = reportId,
                reporterId = reporterId,
                targetId = targetId,
                reason = reason.name,
                note = cleanNote,
                sessionId = sessionId,
                status = ReportStatus.OPEN.name,
                isCriticalPriority = reason.isHighPriority,
                createdAtMillis = now
            )
        )
        // Şikayet edilen kişi şikayet edene bir daha gösterilmez
        featureDao.insertBlock(
            BlockEntity(
                blockerId = reporterId,
                blockedId = targetId,
                createdAtMillis = now
            )
        )

        val last24hDistinct = featureDao.countDistinctReportersSince(
            targetId = targetId,
            sinceMillis = now - 24L * 60L * 60L * 1000L
        )
        var autoSuspended = false
        if (last24hDistinct >= 3) {
            featureDao.getUserById(targetId)?.let { target ->
                featureDao.updateUser(
                    target.copy(
                        status = AccountStatus.SUSPENDED.name,
                        banReason = "24 saat içinde 3 farklı kullanıcı tarafından şikayet edildi (otomatik inceleme)."
                    )
                )
            }
            featureDao.insertModerationAction(
                ModerationActionEntity(
                    id = UUID.randomUUID().toString(),
                    adminId = "SYSTEM_AUTO",
                    userId = targetId,
                    action = ModerationActionType.BAN_24H.name,
                    reason = "24 saatte 3 farklı şikayet eşiği aşıldı.",
                    expiresAtMillis = now + 24L * 60L * 60L * 1000L,
                    createdAtMillis = now
                )
            )
            autoSuspended = true
        }
        autoSuspended
    }

    suspend fun applyModerationAction(
        adminId: String,
        reportId: String?,
        targetUserId: String,
        action: ModerationActionType,
        reason: String
    ): Result<Unit> = runCatching {
        val now = clock()
        val cleanReason = SafetyModerator.sanitizePlainText(reason, 250).ifBlank { action.labelTr }
        val target = featureDao.getUserById(targetUserId)
            ?: throw IllegalStateException("Hedef kullanıcı bulunamadı.")

        val expiresAt: Long? = when (action) {
            ModerationActionType.BAN_24H -> now + 24L * 60L * 60L * 1000L
            ModerationActionType.BAN_7D -> now + 7L * 24L * 60L * 60L * 1000L
            ModerationActionType.WARNING, ModerationActionType.BAN_PERMANENT, ModerationActionType.DISMISS -> null
        }

        when (action) {
            ModerationActionType.WARNING -> {
                featureDao.insertNotification(
                    NotificationEntity(
                        id = UUID.randomUUID().toString(),
                        userId = targetUserId,
                        type = "MODERATION",
                        title = "Topluluk uyarısı",
                        body = cleanReason,
                        createdAtMillis = now
                    )
                )
            }
            ModerationActionType.BAN_24H, ModerationActionType.BAN_7D -> {
                featureDao.updateUser(
                    target.copy(
                        status = AccountStatus.SUSPENDED.name,
                        banExpiresAtMillis = expiresAt,
                        banReason = cleanReason
                    )
                )
                accountDao.deleteActiveSession(targetUserId)
            }
            ModerationActionType.BAN_PERMANENT -> {
                featureDao.updateUser(
                    target.copy(
                        status = AccountStatus.BANNED.name,
                        banExpiresAtMillis = null,
                        banReason = cleanReason
                    )
                )
                accountDao.deleteActiveSession(targetUserId)
                // Kalıcı banda cihaz ve e-posta ile tekrar kayıt engeli
                featureDao.insertBannedIdentifier(
                    BannedIdentifierEntity(
                        identifierType = "EMAIL",
                        identifierValue = target.email.lowercase(),
                        reason = cleanReason,
                        createdAtMillis = now
                    )
                )
                accountDao.getActiveSession(targetUserId)?.let { sess ->
                    featureDao.insertBannedIdentifier(
                        BannedIdentifierEntity(
                            identifierType = "DEVICE",
                            identifierValue = sess.deviceId,
                            reason = cleanReason,
                            createdAtMillis = now
                        )
                    )
                }
            }
            ModerationActionType.DISMISS -> Unit
        }

        featureDao.insertModerationAction(
            ModerationActionEntity(
                id = UUID.randomUUID().toString(),
                adminId = adminId,
                userId = targetUserId,
                action = action.name,
                reason = cleanReason,
                expiresAtMillis = expiresAt,
                createdAtMillis = now
            )
        )

        if (reportId != null) {
            val newStatus = if (action == ModerationActionType.DISMISS) {
                ReportStatus.DISMISSED.name
            } else {
                ReportStatus.REVIEWED.name
            }
            featureDao.updateReportStatus(reportId, newStatus, adminId)
        } else if (action != ModerationActionType.DISMISS) {
            featureDao.markAllOpenReportsReviewedForTarget(targetUserId, adminId)
        }
    }

    suspend fun searchUsersForModeration(query: String): List<UserProfile> =
        featureDao.searchUsers(query.trim()).map { it.toProfile(emptyList()) }

    suspend fun getModerationStats(): ModerationStats {
        val totalUsers = featureDao.countTotalUsers()
        val activeUsers = featureDao.countActiveUsers()
        val suspendedOrBanned = featureDao.countSuspendedOrBannedUsers()
        val openReports = featureDao.countOpenReports()
        val criticalReports = featureDao.countCriticalOpenReports()
        val totalCalls = featureDao.getTotalCallSessionsCount()
        val totalReports = featureDao.countTotalReports()
        val avgWaitMs = featureDao.getAverageMatchWaitMillis() ?: 0.0
        val ratio = if (totalCalls == 0) 0.0 else totalReports.toDouble() / totalCalls.toDouble()

        return ModerationStats(
            totalUsers = totalUsers,
            activeUsers = activeUsers,
            suspendedOrBannedUsers = suspendedOrBanned,
            openReports = openReports,
            criticalUnderageReports = criticalReports,
            totalCallSessions = totalCalls,
            avgMatchWaitSeconds = avgWaitMs / 1000.0,
            reportPerCallRatio = ratio
        )
    }

    // --- Arkadaşlık ve Mesajlaşma ---

    suspend fun sendFriendRequest(requesterId: String, targetId: String): Result<String> = runCatching {
        if (requesterId == targetId) throw IllegalArgumentException("Kendinize arkadaşlık isteği gönderemezsiniz.")
        val (a, b) = orderedPair(requesterId, targetId)
        val existing = featureDao.getFriendshipBetween(a, b)
        val now = clock()
        if (existing != null) {
            when (existing.status) {
                "ACCEPTED" -> return@runCatching "Zaten arkadaşsınız."
                "PENDING" -> {
                    if (existing.requesterId != requesterId) {
                        featureDao.updateFriendshipStatus(existing.id, "ACCEPTED")
                        return@runCatching "Arkadaşlık isteği onaylandı."
                    }
                    return@runCatching "Arkadaşlık isteği zaten gönderildi."
                }
                else -> {
                    featureDao.insertFriendship(
                        existing.copy(
                            requesterId = requesterId,
                            status = "PENDING",
                            createdAtMillis = now
                        )
                    )
                }
            }
        } else {
            featureDao.insertFriendship(
                FriendshipEntity(
                    id = UUID.randomUUID().toString(),
                    userA = a,
                    userB = b,
                    requesterId = requesterId,
                    status = "PENDING",
                    createdAtMillis = now
                )
            )
        }

        val requesterName = featureDao.getUserById(requesterId)?.username ?: "Bir kullanıcı"
        featureDao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                userId = targetId,
                type = "FRIEND_REQUEST",
                title = "Yeni arkadaşlık isteği",
                body = "@$requesterName seninle arkadaş olmak istiyor.",
                createdAtMillis = now
            )
        )
        "Arkadaşlık isteği gönderildi."
    }

    suspend fun respondToFriendRequest(friendshipId: String, accept: Boolean): Result<Unit> = runCatching {
        val fs = featureDao.getFriendshipById(friendshipId)
            ?: throw IllegalStateException("Arkadaşlık isteği bulunamadı.")
        featureDao.updateFriendshipStatus(friendshipId, if (accept) "ACCEPTED" else "DECLINED")
    }

    suspend fun sendDirectMessage(
        fromId: String,
        toId: String,
        rawBody: String,
        allowOpenDm: Boolean = true
    ): Result<DirectMessage> = runCatching {
        messageRateLimiter.checkAndRecord("msg:$fromId")
        val cleanBody = SafetyModerator.sanitizePlainText(rawBody, SafetyModerator.MAX_DIRECT_MESSAGE_LENGTH)
        if (cleanBody.isEmpty()) {
            throw IllegalArgumentException("Boş mesaj gönderilemez.")
        }
        val blocked = featureDao.getMutuallyBlockedUserIds(fromId)
        if (toId in blocked) {
            throw IllegalStateException("Bu kullanıcı ile mesajlaşma engellenmiş.")
        }
        if (!allowOpenDm) {
            val (a, b) = orderedPair(fromId, toId)
            val fs = featureDao.getFriendshipBetween(a, b)
            if (fs?.status != "ACCEPTED") {
                throw IllegalStateException("Mesajlaşmak için karşılıklı arkadaş olmalısınız.")
            }
        }

        val now = clock()
        val msg = DirectMessageEntity(
            id = UUID.randomUUID().toString(),
            fromId = fromId,
            toId = toId,
            conversationKey = conversationKey(fromId, toId),
            body = cleanBody,
            createdAtMillis = now
        )
        featureDao.insertDirectMessage(msg)

        val senderName = featureDao.getUserById(fromId)?.username ?: "Arkadaşın"
        featureDao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                userId = toId,
                type = "NEW_MESSAGE",
                title = "@$senderName mesaj gönderdi",
                body = cleanBody.take(80),
                createdAtMillis = now
            )
        )

        DirectMessage(
            id = msg.id,
            fromId = msg.fromId,
            toId = msg.toId,
            body = msg.body,
            readAtMillis = null,
            createdAtMillis = now
        )
    }

    suspend fun markConversationRead(viewerId: String, peerId: String) {
        featureDao.markConversationRead(conversationKey(viewerId, peerId), viewerId, clock())
    }

    suspend fun markAllNotificationsRead(userId: String) {
        featureDao.markAllNotificationsRead(userId)
    }

    // --- Adım 7: Jeton, Hediye ve VIP ---

    fun getPlayBillingAvailability(): BillingAvailability =
        playBillingCoordinator?.checkBillingAvailability()
            ?: BillingAvailability.Blocked(
                "Google Play BillingClient SDK ve sunucu fiş doğrulama servisi (KARSIMA_API_BASE_URL) yapılandırılmadı."
            )

    fun getPlayStorePriceDisplays(): Map<String, String> =
        playBillingCoordinator?.getStorePriceDisplays().orEmpty()

    fun setPlayPurchaseUpdateHandler(handler: (List<Purchase>) -> Unit) {
        playBillingCoordinator?.setPurchaseUpdateHandler(handler)
    }

    fun closePlayBillingConnection() {
        playBillingCoordinator?.close()
    }

    suspend fun requestPlayBillingPurchase(
        userId: String,
        activity: Activity,
        product: PlayBillingProductSpec
    ): Result<PlayPurchaseOutcome> = runCatching {
        when (val availability = getPlayBillingAvailability()) {
            is BillingAvailability.Blocked -> PlayPurchaseOutcome.BlockedOrUnavailable(availability.reasonTr)
            BillingAvailability.Ready -> {
                val result = playBillingCoordinator?.launchPurchase(
                    activity = activity,
                    userId = userId,
                    productId = product.productId
                ) ?: throw IllegalStateException("Google Play Billing bağlantısı kurulmadı.")
                if (result.responseCode == com.android.billingclient.api.BillingClient.BillingResponseCode.OK) {
                    PlayPurchaseOutcome.PendingVerification("Google Play ödeme ekranı açıldı. İşlem tamamlandığında fiş sunucuda doğrulanacak.")
                } else {
                    PlayPurchaseOutcome.BlockedOrUnavailable("Google Play ödeme ekranı açılamadı: ${result.debugMessage}")
                }
            }
        }
    }

    suspend fun verifyCompletedPlayPurchase(
        userId: String,
        productId: String,
        purchaseToken: String,
        orderId: String?
    ): PlayPurchaseOutcome {
        val coordinator = playBillingCoordinator
            ?: return PlayPurchaseOutcome.BlockedOrUnavailable(
                "Play Billing doğrulama koordinatörü başlatılmadı."
            )
        val outcome = coordinator.verifyAndAcknowledgePurchase(userId, productId, purchaseToken, orderId)
        if (outcome is PlayPurchaseOutcome.VerifiedAndApplied) {
            ensureWalletInitialized(userId)
            val current = featureDao.getWallet(userId)!!
            val now = clock()
            val updatedCoins = outcome.newCoinBalance ?: current.coinBalance
            val updatedVip = outcome.vipStatus?.isActive ?: current.isVip
            val updatedVipExpires = outcome.vipStatus?.expiresAtMillis ?: current.vipExpiresAtMillis
            featureDao.upsertWallet(
                current.copy(
                    coinBalance = updatedCoins,
                    isVip = updatedVip,
                    vipExpiresAtMillis = updatedVipExpires,
                    updatedAtMillis = now
                )
            )
            featureDao.insertTransaction(
                TransactionEntity(
                    id = outcome.transactionId,
                    userId = userId,
                    type = if (outcome.vipStatus != null) "PLAY_VIP_PURCHASE" else "COIN_PACK_RECHARGE",
                    amount = (updatedCoins - current.coinBalance).coerceAtLeast(0L),
                    description = "Google Play doğrulamalı satın alma ($productId)",
                    status = TransactionStatus.COMPLETED.name,
                    referenceCode = orderId ?: outcome.transactionId.take(10).uppercase(),
                    createdAtMillis = now
                )
            )
        }
        return outcome
    }

    suspend fun purchaseCoinPackage(userId: String, pack: CoinPackage): Result<Long> = runCatching {
        // Gerçek para ile jeton yüklemede asla sahte bakiye eklenmez; Play Billing + backend fiş doğrulaması zorunludur.
        when (val availability = getPlayBillingAvailability()) {
            is BillingAvailability.Blocked -> throw IllegalStateException(availability.reasonTr)
            BillingAvailability.Ready -> throw IllegalStateException(
                "${pack.title} için Google Play Billing ödeme penceresi ve sunucu doğrulaması gereklidir."
            )
        }
    }

    suspend fun sendGift(
        senderId: String,
        recipientId: String,
        gift: GiftType,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<Long> = Result.failure(
        IllegalStateException("Hediye gönderimi sunucu cüzdan defterine bağlanana kadar geçici olarak kapalı. Yerel cihazda jeton veya elmas hareketi oluşturulmaz.")
    )

    suspend fun upgradeToVip(userId: String): Result<WalletSummary> = Result.failure(
        IllegalStateException("JOYO PLUS üyeliği yalnızca doğrulanmış Google Play aboneliğiyle etkinleştirilebilir. Cihazdaki yerel jetonlarla VIP açma kapalı.")
    )

    private fun orderedPair(u1: String, u2: String): Pair<String, String> =
        if (u1 <= u2) u1 to u2 else u2 to u1

    private fun conversationKey(u1: String, u2: String): String {
        val (a, b) = orderedPair(u1, u2)
        return "${a}_${b}"
    }

    private fun UserWithInterests.toProfile(): UserProfile =
        user.toProfile(interests.map { it.name })

    private fun UserEntity.toProfile(interestNames: List<String>): UserProfile = UserProfile(
        id = id,
        email = email,
        googleId = googleId,
        username = username ?: "",
        birthDateIso = birthDateIso,
        gender = Gender.fromNameOrDefault(gender),
        country = country,
        city = city,
        bio = bio,
        avatarUri = avatarUri,
        emailVerified = emailVerified,
        phoneVerified = phoneVerified,
        phoneNumberMasked = phoneNumberMasked,
        biometricVerified = biometricVerified,
        voiceVerified = voiceVerified,
        agencyId = agencyId,
        hostStatus = HostStatus.fromNameOrDefault(hostStatus),
        kvkkAcceptedAtMillis = kvkkAcceptedAtMillis,
        status = AccountStatus.fromNameOrDefault(status),
        deletionScheduledAtMillis = deletionScheduledAtMillis,
        interests = interestNames,
        createdAtMillis = createdAtMillis,
        lastSeenAtMillis = lastSeenAtMillis
    )

    private data class DemoPeerSeed(
        val id: String,
        val email: String,
        val username: String,
        val birthDateIso: String,
        val gender: Gender,
        val country: String,
        val city: String,
        val bio: String,
        val interests: List<String>,
        val phoneVerified: Boolean,
        val isVip: Boolean
    )

    suspend fun createActorCallInvite(actorRef: String): Result<DirectCallInviteDto> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(actorRef.startsWith("v1.") && actorRef.length <= 2048) { "Geçersiz kullanıcı referansı." }
        val token = actorActionToken()
        val response = api.createActorCallInvite("Bearer $token", actorRef, DirectCallInviteCreateRequestDto())
        if (!response.isSuccessful) throw IllegalStateException("Çağrı daveti gönderilemedi (HTTP ${response.code()}).")
        response.body() ?: throw IllegalStateException("Çağrı daveti yanıtı boş.")
    }

    suspend fun fetchIncomingCallInvites(): Result<List<DirectCallInviteDto>> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        val token = actorActionToken()
        val response = api.fetchIncomingCallInvites("Bearer $token")
        if (!response.isSuccessful) throw IllegalStateException("Gelen çağrılar yüklenemedi (HTTP ${response.code()}).")
        response.body()?.invites ?: emptyList()
    }

    suspend fun respondToActorCallInvite(inviteId: String, accept: Boolean): Result<Unit> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(runCatching { UUID.fromString(inviteId) }.isSuccess) { "Geçersiz çağrı daveti." }
        val token = actorActionToken()
        val response = api.respondToCallInvite("Bearer $token", inviteId, DirectCallInviteResponseRequestDto(if (accept) "ACCEPT" else "DECLINE"))
        if (!response.isSuccessful) throw IllegalStateException("Çağrı daveti yanıtlanamadı (HTTP ${response.code()}).")
    }

    suspend fun cancelActorCallInvite(inviteId: String): Result<Unit> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(runCatching { UUID.fromString(inviteId) }.isSuccess) { "Geçersiz çağrı daveti." }
        val token = actorActionToken()
        val response = api.cancelCallInvite("Bearer $token", inviteId)
        if (!response.isSuccessful) throw IllegalStateException("Çağrı daveti iptal edilemedi (HTTP ${response.code()}).")
    }


    suspend fun fetchDirectCallMediaToken(inviteId: String): Result<DirectCallMediaTokenDto> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(runCatching { UUID.fromString(inviteId) }.isSuccess) { "Geçersiz çağrı kimliği." }
        val token = actorActionToken()
        val response = api.fetchDirectCallMediaToken("Bearer $token", inviteId)
        if (!response.isSuccessful) throw IllegalStateException(if (response.code() == 503) "Sesli arama sunucusu henüz yapılandırılmadı." else "Ses bağlantısı alınamadı (HTTP ${response.code()}).")
        response.body() ?: throw IllegalStateException("Ses bağlantısı yanıtı boş.")
    }

    suspend fun endDirectCall(inviteId: String): Result<Unit> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(runCatching { UUID.fromString(inviteId) }.isSuccess) { "Geçersiz çağrı kimliği." }
        val token = actorActionToken()
        val response = api.endDirectCall("Bearer $token", inviteId)
        if (!response.isSuccessful) throw IllegalStateException("Çağrı sonlandırılamadı (HTTP ${response.code()}).")
    }


    suspend fun fetchDirectCallInviteStatus(inviteId: String): Result<DirectCallInviteStatusDto> = runCatching {
        val api = apiService ?: throw IllegalStateException("Doğrudan arama için sunucu bağlantısı gerekli.")
        require(runCatching { UUID.fromString(inviteId) }.isSuccess) { "Geçersiz çağrı kimliği." }
        val token = actorActionToken()
        val response = api.fetchDirectCallInviteStatus("Bearer $token", inviteId)
        if (!response.isSuccessful) throw IllegalStateException("Çağrı durumu alınamadı (HTTP ${response.code()}).")
        response.body() ?: throw IllegalStateException("Çağrı durumu yanıtı boş.")
    }
}
