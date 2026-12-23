package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AccountDao
import com.example.data.local.ClaimedNonceEntity
import com.example.data.local.FeatureDao
import com.example.data.local.InventoryItemEntity
import com.example.data.local.KarsimaDatabase
import com.example.data.local.MissionTaskEntity
import com.example.data.local.MomentPostEntity
import com.example.data.local.SessionDataStore
import com.example.data.local.TransactionEntity
import com.example.data.local.UserEconomyEntity
import com.example.data.local.WalletEntity
import com.example.data.remote.KarsimaApiService
import com.example.domain.model.GiftType
import com.example.domain.model.InventoryItemSummary
import com.example.domain.model.LevelCatalog
import com.example.domain.model.MatchEntryMode
import com.example.domain.model.MiniGameSpinResult
import com.example.domain.model.MiniGameType
import com.example.domain.model.MissionPeriod
import com.example.domain.model.MissionTaskItem
import com.example.domain.model.MomentPostItem
import com.example.domain.model.SoMatchStoreCatalog
import com.example.domain.model.StoreCatalogItem
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCurrency
import com.example.domain.model.TransactionStatus
import com.example.domain.model.UserEconomyProgress
import com.example.safety.SafetyModerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import java.util.UUID

class SoMatchRepository(
    private val database: KarsimaDatabase,
    private val featureDao: FeatureDao,
    private val accountDao: AccountDao,
    private val apiService: KarsimaApiService? = null,
    private val sessionDataStore: SessionDataStore? = null,
    private val mediaUploadRepository: MediaUploadRepository? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val rng = SecureRandom()

    suspend fun ensureSoMatchSeeded(userId: String) {
        val now = clock()
        if (featureDao.getEconomyProgress(userId) == null) {
            featureDao.upsertEconomyProgress(
                UserEconomyEntity(
                    userId = userId,
                    wealthXp = 120L,
                    charmXp = 80L,
                    gamePoints = 300L,
                    dailyFreeTextMatchesLeft = 5
                )
            )
        }

        if (featureDao.getMissions(userId).isEmpty()) {
            val seedMissions = listOf(
                MissionTaskEntity(
                    id = "${userId}_daily_checkin",
                    userId = userId,
                    title = "Günlük Yoklama",
                    subtitle = "Uygulamaya giriş yap ve sesli dünyaya katıl",
                    period = MissionPeriod.GUNLUK_COIN.name,
                    targetCount = 1,
                    currentCount = 1,
                    rewardAmount = 25L,
                    rewardUnitLabel = "Jeton"
                ),
                MissionTaskEntity(
                    id = "${userId}_daily_room5",
                    userId = userId,
                    title = "Sesli Odada Vakit Geçir",
                    subtitle = "Canlı sesli odalarda aktif katılım sağla (5 dk)",
                    period = MissionPeriod.GUNLUK_COIN.name,
                    targetCount = 1,
                    currentCount = 0,
                    rewardAmount = 40L,
                    rewardUnitLabel = "Jeton"
                ),
                MissionTaskEntity(
                    id = "${userId}_daily_mic",
                    userId = userId,
                    title = "Mikrofonu Aç",
                    subtitle = "Bir sesli oda koltuğuna otur ve sesini paylaş",
                    period = MissionPeriod.GUNLUK_COIN.name,
                    targetCount = 1,
                    currentCount = 0,
                    rewardAmount = 50L,
                    rewardUnitLabel = "Jeton"
                ),
                MissionTaskEntity(
                    id = "${userId}_daily_gift",
                    userId = userId,
                    title = "İlk Hediyeni Gönder",
                    subtitle = "Bir yayıncıya veya eşleşmeye hediye at",
                    period = MissionPeriod.GUNLUK_COIN.name,
                    targetCount = 1,
                    currentCount = 0,
                    rewardAmount = 60L,
                    rewardUnitLabel = "Jeton"
                ),
                MissionTaskEntity(
                    id = "${userId}_weekly_host",
                    userId = userId,
                    title = "Haftalık Yayıncı Hedefi",
                    subtitle = "Sesli odada 3 kez sohbet veya hediye etkileşimi tamamla",
                    period = MissionPeriod.HAFTALIK_ELMAS.name,
                    targetCount = 3,
                    currentCount = 0,
                    rewardAmount = 120L,
                    rewardUnitLabel = "Elmas"
                ),
                MissionTaskEntity(
                    id = "${userId}_weekly_agency",
                    userId = userId,
                    title = "Ajans Aktivite Yıldızı",
                    subtitle = "Hafta boyunca toplam 5 sosyal/oda etkinliği tamamla",
                    period = MissionPeriod.HAFTALIK_ELMAS.name,
                    targetCount = 5,
                    currentCount = 1,
                    rewardAmount = 250L,
                    rewardUnitLabel = "Elmas"
                )
            )
            featureDao.upsertMissions(seedMissions)
        }

        // Never inject sample users/posts into a live account feed. Seed these only in offline/demo mode.
        if (apiService == null) {
            val existingMoments = listOf("moment_seed_1", "moment_seed_2", "moment_seed_3")
            if (featureDao.getMomentPost(existingMoments.first()) == null) {
                featureDao.upsertMomentPosts(
                    listOf(
                        MomentPostEntity(
                            id = "moment_seed_1",
                            authorId = "demo_peer_elif",
                            authorUsername = "elif_kahve",
                            authorCity = "İstanbul",
                            authorVipLevel = 4,
                            body = "Gece Kahvesi odasında 12 kişilik koltukları açtık ☕ Akustik muhabbete ve tanışmaya bekleriz!",
                            likesCount = 34,
                            commentsCount = 7,
                            activeRoomId = "room_kahve",
                            createdAtMillis = now - 15 * 60_000L
                        ),
                        MomentPostEntity(
                            id = "moment_seed_2",
                            authorId = "demo_peer_kaan",
                            authorUsername = "kaan_ankara",
                            authorCity = "Ankara",
                            authorVipLevel = 6,
                            body = "Akşam PK kapışmasında Kırmızı takım önde 🎙️ İstek şarkıları sohbete yazabilirsiniz.",
                            likesCount = 21,
                            commentsCount = 5,
                            activeRoomId = "room_akustik",
                            createdAtMillis = now - 45 * 60_000L
                        ),
                        MomentPostEntity(
                            id = "moment_seed_3",
                            authorId = "demo_peer_zeynep",
                            authorUsername = "zeynep_berlin",
                            authorCity = "Berlin",
                            authorVipLevel = 2,
                            body = "Berlin'den herkese selam! Gurbet odasında dil pratiği ve şehir hikayeleri konuşuyoruz 🌍",
                            likesCount = 16,
                            commentsCount = 3,
                            activeRoomId = "room_gurbet",
                            createdAtMillis = now - 90 * 60_000L
                        )
                    )
                )
            }
        }
    }

    fun observeEconomyProgress(userId: String): Flow<UserEconomyProgress> =
        featureDao.observeEconomyProgress(userId).map { entity ->
            if (entity == null) {
                UserEconomyProgress(userId = userId)
            } else {
                UserEconomyProgress(
                    userId = entity.userId,
                    wealthXp = entity.wealthXp,
                    charmXp = entity.charmXp,
                    gamePoints = entity.gamePoints,
                    dailyFreeTextMatchesLeft = entity.dailyFreeTextMatchesLeft,
                    luckyId = entity.luckyId,
                    equippedFrameTitle = entity.equippedFrameTitle,
                    equippedVehicleTitle = entity.equippedVehicleTitle,
                    equippedBubbleTitle = entity.equippedBubbleTitle,
                    ringPartnerUsername = entity.ringPartnerUsername,
                    invisibleRoomEntry = entity.invisibleRoomEntry
                )
            }
        }

    fun observeInventory(userId: String): Flow<List<InventoryItemSummary>> =
        featureDao.observeInventory(userId).map { list ->
            list.map { item ->
                InventoryItemSummary(
                    id = item.id,
                    itemId = item.itemId,
                    title = item.title,
                    category = StoreCategory.entries.firstOrNull { it.name == item.category } ?: StoreCategory.CERCEVE,
                    emoji = item.emoji,
                    isEquipped = item.isEquipped,
                    expiresAtMillis = item.expiresAtMillis,
                    luckyIdValue = item.luckyIdValue
                )
            }
        }

    fun observeMissions(userId: String): Flow<List<MissionTaskItem>> =
        featureDao.observeMissions(userId).map { list ->
            list.map { m ->
                MissionTaskItem(
                    id = m.id,
                    title = m.title,
                    subtitle = m.subtitle,
                    period = MissionPeriod.entries.firstOrNull { it.name == m.period } ?: MissionPeriod.GUNLUK_COIN,
                    targetCount = m.targetCount,
                    currentCount = m.currentCount,
                    rewardAmount = m.rewardAmount,
                    rewardUnitLabel = m.rewardUnitLabel,
                    isClaimed = m.isClaimed
                )
            }
        }

    fun observeMomentPosts(): Flow<List<MomentPostItem>> =
        featureDao.observeMomentPosts().map { list ->
            list.map { post ->
                MomentPostItem(
                    id = post.id,
                    authorId = post.authorId,
                    actorRef = post.actorRef,
                    authorUsername = post.authorUsername,
                    authorCity = post.authorCity,
                    authorVipLevel = post.authorVipLevel,
                    body = post.body,
                    photoUri = post.photoUri,
                    likesCount = post.likesCount,
                    commentsCount = post.commentsCount,
                    isLikedByMe = post.isLikedByMe,
                    activeRoomId = post.activeRoomId,
                    createdAtMillis = post.createdAtMillis
                )
            }
        }

    suspend fun refreshRemoteMoments(): Result<Unit> = runCatching {
        val api = apiService ?: return@runCatching
        val session = sessionDataStore?.sessionFlow?.first()
            ?: throw IllegalStateException("Oturum bilgisi bulunamadı.")
        val token = session.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val bearer = "Bearer " + token
        val response = api.fetchMoments(bearer)
        if (!response.isSuccessful) throw IllegalStateException("Moment akışı alınamadı (HTTP ${response.code()}).")
        val remotePosts = response.body()?.moments.orEmpty()
        val entities = remotePosts.map { post ->
            val photoUrl = post.mediaAssetId?.let { assetId ->
                val mediaResponse = api.getMediaUrl(bearer, assetId)
                if (mediaResponse.isSuccessful) mediaResponse.body()?.url else null
            }
            val createdAt = runCatching { java.time.Instant.parse(post.createdAt).toEpochMilli() }.getOrDefault(clock())
            MomentPostEntity(
                id = post.id,
                authorId = post.authorId,
                actorRef = post.actorRef,
                authorUsername = post.authorUsername ?: "joyo_uyesi",
                authorCity = post.authorCity,
                authorVipLevel = 1,
                body = post.body,
                photoUri = photoUrl,
                likesCount = post.likesCount,
                commentsCount = post.commentsCount,
                isLikedByMe = post.isLikedByMe,
                activeRoomId = post.activeRoomId,
                createdAtMillis = createdAt
            )
        }
        if (entities.isNotEmpty()) featureDao.upsertMomentPosts(entities)
    }

    suspend fun createMomentPost(
        userId: String,
        rawBody: String,
        photoUri: String?,
        activeRoomId: String?
    ): Result<Unit> = runCatching {
        val clean = SafetyModerator.sanitizePlainText(rawBody, 400)
        if (clean.length < 3 && photoUri.isNullOrBlank()) {
            throw IllegalArgumentException("Lütfen en az 3 karakterlik bir paylaşım yaz veya fotoğraf seç.")
        }
        val user = featureDao.getUserById(userId) ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val econ = featureDao.getEconomyProgress(userId)
        val vipLevel = econ?.let { LevelCatalog.richClubTier(it.wealthXp)?.level } ?: 1
        val api = apiService
        val session = sessionDataStore?.sessionFlow?.first()
        val token = session?.accessToken?.takeIf { it.isNotBlank() }
        if (api != null && token == null) {
            throw IllegalStateException("Oturum süresi dolmuş. Moment paylaşmak için yeniden giriş yap.")
        }
        if (api != null && token != null) {
            val bearer = "Bearer " + token
            val uploaded = if (!photoUri.isNullOrBlank()) {
                val uploader = mediaUploadRepository ?: throw IllegalStateException("Medya yükleme servisi yapılandırılmadı.")
                uploader.uploadAndCreateMoment(android.net.Uri.parse(photoUri), bearer, clean, activeRoomId)
            } else {
                val response = api.createMoment(
                    bearer,
                    com.example.data.remote.MomentCreateRequestDto(body = clean, activeRoomId = activeRoomId)
                )
                if (!response.isSuccessful) throw IllegalStateException("Moment paylaşılamadı (HTTP ${response.code()}).")
                val post = response.body() ?: throw IllegalStateException("Sunucu Moment yanıtı döndürmedi.")
                UploadedMoment(post, null)
            }
            val post = uploaded.post
            val createdAt = runCatching { java.time.Instant.parse(post.createdAt).toEpochMilli() }.getOrDefault(clock())
            featureDao.upsertMomentPost(
                MomentPostEntity(
                    id = post.id,
                    authorId = post.authorId,
                    actorRef = post.actorRef,
                    authorUsername = post.authorUsername ?: user.username ?: "joyo_uyesi",
                    authorCity = post.authorCity.ifBlank { user.city },
                    authorVipLevel = vipLevel,
                    body = post.body,
                    photoUri = uploaded.displayUrl,
                    likesCount = post.likesCount,
                    commentsCount = post.commentsCount,
                    isLikedByMe = post.isLikedByMe,
                    activeRoomId = post.activeRoomId ?: activeRoomId,
                    createdAtMillis = createdAt
                )
            )
            return@runCatching
        }
        featureDao.upsertMomentPost(
            MomentPostEntity(
                id = "moment_${UUID.randomUUID()}",
                authorId = userId,
                authorUsername = user.username ?: "joyo_uyesi",
                authorCity = user.city,
                authorVipLevel = vipLevel,
                body = clean.ifBlank { "Anlık paylaşım 📸" },
                photoUri = photoUri,
                likesCount = 1,
                commentsCount = 0,
                isLikedByMe = false,
                activeRoomId = activeRoomId,
                createdAtMillis = clock()
            )
        )
    }

    suspend fun toggleLikeMoment(postId: String) {
        val post = featureDao.getMomentPost(postId) ?: return
        val nowLiked = !post.isLikedByMe
        val api = apiService
        val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
        if (api != null && !post.id.startsWith("moment_")) {
            val bearer = token?.let { "Bearer " + it }
                ?: throw IllegalStateException("Oturum süresi dolmuş. Beğeni için yeniden giriş yap.")
            val response = if (nowLiked) api.likeMoment(bearer, postId)
                else api.unlikeMoment(bearer, postId)
            if (!response.isSuccessful) throw IllegalStateException("Beğeni güncellenemedi (HTTP ${response.code()}).")
            val result = response.body() ?: throw IllegalStateException("Sunucu beğeni yanıtı döndürmedi.")
            featureDao.upsertMomentPost(post.copy(isLikedByMe = result.liked, likesCount = result.likesCount))
        } else {
            featureDao.upsertMomentPost(post.copy(
                isLikedByMe = nowLiked,
                likesCount = (post.likesCount + if (nowLiked) 1 else -1).coerceAtLeast(0)
            ))
        }
    }

    suspend fun deleteMomentPost(postId: String): Result<Unit> = runCatching {
        val post = featureDao.getMomentPost(postId) ?: throw IllegalStateException("Moment bulunamadı.")
        if (post.id.startsWith("moment_")) throw IllegalStateException("Demo paylaşımları silinemez.")
        val api = apiService ?: throw IllegalStateException("Moment silmek için sunucu bağlantısı gerekli.")
        val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val response = api.deleteMoment("Bearer " + token, postId)
        if (!response.isSuccessful) throw IllegalStateException("Moment silinemedi (HTTP ${response.code()}).")
        featureDao.deleteMomentPost(postId)
    }

    suspend fun reportMomentPost(postId: String, reason: String, details: String): Result<Unit> = runCatching {
        val post = featureDao.getMomentPost(postId) ?: throw IllegalStateException("Moment bulunamadı.")
        if (post.id.startsWith("moment_")) throw IllegalStateException("Demo paylaşımları şikayet edilemez.")
        val api = apiService ?: throw IllegalStateException("Şikayet göndermek için sunucu bağlantısı gerekli.")
        val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yeniden giriş yap.")
        val safeDetails = SafetyModerator.sanitizePlainText(details, 450)
        val response = api.reportMoment(
            "Bearer " + token,
            postId,
            com.example.data.remote.MomentReportRequestDto(reason, safeDetails)
        )
        if (!response.isSuccessful) throw IllegalStateException("Moment şikayeti gönderilemedi (HTTP ${response.code()}).")
        val currentUserId = sessionDataStore?.sessionFlow?.first()?.userId
            ?: throw IllegalStateException("Oturum bilgisi bulunamadı.")
        featureDao.insertBlock(
            com.example.data.local.BlockEntity(
                blockerId = currentUserId,
                blockedId = post.authorId,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun fetchMomentComments(postId: String): Result<List<com.example.data.remote.MomentCommentDto>> = runCatching {
        val post = featureDao.getMomentPost(postId) ?: throw IllegalStateException("Moment bulunamadı.")
        if (post.id.startsWith("moment_")) return@runCatching emptyList()
        val api = apiService ?: throw IllegalStateException("Yorumlar için sunucu bağlantısı gerekli.")
        val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum süresi dolmuş. Yorumları görmek için yeniden giriş yap.")
        val response = api.fetchMomentComments("Bearer " + token, postId)
        if (!response.isSuccessful) throw IllegalStateException("Yorumlar alınamadı (HTTP ${response.code()}).")
        response.body()?.comments.orEmpty()
    }

    suspend fun addMomentComment(postId: String, rawBody: String): Result<Unit> = runCatching {
        val body = SafetyModerator.sanitizePlainText(rawBody, 300)
        require(body.isNotBlank()) { "Yorum boş olamaz." }
        val post = featureDao.getMomentPost(postId) ?: throw IllegalStateException("Moment bulunamadı.")
        val api = apiService
        val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
        if (api != null && !post.id.startsWith("moment_")) {
            val bearer = token?.let { "Bearer " + it }
                ?: throw IllegalStateException("Oturum süresi dolmuş. Yorum yapmak için yeniden giriş yap.")
            val response = api.createMomentComment(bearer, postId,
                com.example.data.remote.MomentCommentCreateRequestDto(body))
            if (!response.isSuccessful) throw IllegalStateException("Yorum gönderilemedi (HTTP ${response.code()}).")
        }
        featureDao.upsertMomentPost(post.copy(commentsCount = post.commentsCount + 1))
    }

    suspend fun lookupPeerProfile(userId: String) =
        accountDao.getUserWithInterests(userId)?.let { uwi ->
            com.example.domain.model.UserProfile(
                id = uwi.user.id,
                email = uwi.user.email,
                googleId = uwi.user.googleId,
                username = uwi.user.username ?: "",
                birthDateIso = uwi.user.birthDateIso,
                gender = com.example.domain.model.Gender.fromNameOrDefault(uwi.user.gender),
                country = uwi.user.country,
                city = uwi.user.city,
                bio = uwi.user.bio,
                avatarUri = uwi.user.avatarUri,
                emailVerified = uwi.user.emailVerified,
                phoneVerified = uwi.user.phoneVerified,
                phoneNumberMasked = uwi.user.phoneNumberMasked,
                biometricVerified = uwi.user.biometricVerified,
                voiceVerified = uwi.user.voiceVerified,
                agencyId = uwi.user.agencyId,
                hostStatus = com.example.domain.model.HostStatus.fromNameOrDefault(uwi.user.hostStatus),
                kvkkAcceptedAtMillis = uwi.user.kvkkAcceptedAtMillis,
                status = com.example.domain.model.AccountStatus.fromNameOrDefault(uwi.user.status),
                deletionScheduledAtMillis = uwi.user.deletionScheduledAtMillis,
                interests = uwi.interests.map { it.name },
                createdAtMillis = uwi.user.createdAtMillis,
                lastSeenAtMillis = uwi.user.lastSeenAtMillis
            )
        }

    suspend fun checkOrConsumeMatchEntryFee(
        userId: String,
        entryMode: MatchEntryMode
    ): Result<String?> = runCatching {
        database.withTransaction {
            val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)
            val wallet = featureDao.getWallet(userId) ?: WalletEntity(userId = userId, coinBalance = 100L)
            val now = clock()
            when (entryMode) {
                MatchEntryMode.RASTGELE_SESLI -> null
                MatchEntryMode.YAZILI -> {
                    if (econ.dailyFreeTextMatchesLeft <= 0) {
                        throw IllegalStateException("Günlük ücretsiz yazılı sohbet hakkın doldu. Sesli eşleşmeye geçebilirsin.")
                    }
                    featureDao.upsertEconomyProgress(
                        econ.copy(dailyFreeTextMatchesLeft = econ.dailyFreeTextMatchesLeft - 1)
                    )
                    "Yazılı eşleşme hakkı kullanıldı (Kalan: ${econ.dailyFreeTextMatchesLeft - 1})."
                }
                MatchEntryMode.SESLI_ARAMA -> {
                    val cost = 20L
                    if (wallet.coinBalance < cost) {
                        throw IllegalStateException("1v1 Sesli Arama için en az $cost Jeton gerekli. Lütfen cüzdandan jeton yükle.")
                    }
                    featureDao.upsertWallet(
                        wallet.copy(coinBalance = wallet.coinBalance - cost, updatedAtMillis = now)
                    )
                    featureDao.upsertEconomyProgress(
                        econ.copy(wealthXp = econ.wealthXp + cost)
                    )
                    featureDao.insertTransaction(
                        TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            type = "VOICE_CALL_1V1",
                            amount = -cost,
                            description = "1v1 Sesli Arama dakika ücreti (-$cost Jeton)",
                            createdAtMillis = now
                        )
                    )
                    "1v1 Sesli Arama başlatıldı (-$cost Jeton)."
                }
            }
        }
    }

    suspend fun purchaseStoreItem(
        userId: String,
        item: StoreCatalogItem
    ): Result<String> = runCatching {
        if (item.currency == StoreCurrency.ALTIN) {
            throw IllegalStateException("Jeton ile market alışverişi, sunucu cüzdan defterine bağlanana kadar kapalı. Yerel cihazda bakiye veya satın alma oluşturulmaz.")
        }
        val now = clock()
        database.withTransaction {
            val wallet = featureDao.getWallet(userId) ?: WalletEntity(userId = userId, coinBalance = 100L)
            val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)

            when (item.currency) {
                StoreCurrency.ALTIN -> {
                    if (wallet.coinBalance < item.price) {
                        throw IllegalStateException("Yetersiz Altın/Jeton bakiyesi (${item.price} Jeton gerekli).")
                    }
                    featureDao.upsertWallet(
                        wallet.copy(coinBalance = wallet.coinBalance - item.price, updatedAtMillis = now)
                    )
                    featureDao.insertTransaction(
                        TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            type = "STORE_PURCHASE_COIN",
                            amount = -item.price,
                            description = "Market (Altın): ${item.emoji} ${item.title}",
                            createdAtMillis = now
                        )
                    )
                }
                StoreCurrency.PUAN -> {
                    if (econ.gamePoints < item.price) {
                        throw IllegalStateException("Yetersiz Oyun Puanı (${item.price} Puan gerekli). Mini oyunlar veya görevlerden puan kazanabilirsin.")
                    }
                }
            }

            featureDao.unequipCategory(userId, item.category.name)
            val expiresAt = item.durationDays?.let { now + it.toLong() * 24L * 60L * 60L * 1000L }
            featureDao.upsertInventoryItem(
                InventoryItemEntity(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    itemId = item.id,
                    title = item.title,
                    category = item.category.name,
                    emoji = item.emoji,
                    isEquipped = true,
                    expiresAtMillis = expiresAt,
                    luckyIdValue = item.luckyIdValue,
                    acquiredAtMillis = now
                )
            )

            val updatedEcon = econ.copy(
                wealthXp = econ.wealthXp + if (item.currency == StoreCurrency.ALTIN) item.price else 20L,
                gamePoints = if (item.currency == StoreCurrency.PUAN) econ.gamePoints - item.price else econ.gamePoints,
                luckyId = if (item.category == StoreCategory.SANSLI_ID) item.luckyIdValue ?: econ.luckyId else econ.luckyId,
                equippedFrameTitle = if (item.category == StoreCategory.CERCEVE) "${item.emoji} ${item.title}" else econ.equippedFrameTitle,
                equippedVehicleTitle = if (item.category == StoreCategory.TASIT) "${item.emoji} ${item.title}" else econ.equippedVehicleTitle,
                equippedBubbleTitle = if (item.category == StoreCategory.SOHBET_BALONU) "${item.emoji} ${item.title}" else econ.equippedBubbleTitle,
                ringPartnerUsername = if (item.category == StoreCategory.YUZUK) "Kalpten İtiraf" else econ.ringPartnerUsername
            )
            featureDao.upsertEconomyProgress(updatedEcon)
        }
        "${item.emoji} ${item.title} satın alındı ve çantana takıldı!"
    }

    suspend fun equipInventoryItem(userId: String, inventoryId: String): Result<String> = runCatching {
        val items = featureDao.getInventory(userId)
        val target = items.firstOrNull { it.id == inventoryId }
            ?: throw IllegalStateException("Eşya çantanda bulunamadı.")
        val category = StoreCategory.entries.firstOrNull { it.name == target.category } ?: StoreCategory.CERCEVE
        featureDao.unequipCategory(userId, target.category)
        featureDao.upsertInventoryItem(target.copy(isEquipped = true))

        val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)
        val updated = when (category) {
            StoreCategory.CERCEVE -> econ.copy(equippedFrameTitle = "${target.emoji} ${target.title}")
            StoreCategory.TASIT -> econ.copy(equippedVehicleTitle = "${target.emoji} ${target.title}")
            StoreCategory.SOHBET_BALONU -> econ.copy(equippedBubbleTitle = "${target.emoji} ${target.title}")
            StoreCategory.SANSLI_ID -> econ.copy(luckyId = target.luckyIdValue ?: econ.luckyId)
            StoreCategory.YUZUK -> econ.copy(ringPartnerUsername = "Aktif Yüzük: ${target.title}")
            StoreCategory.ODA_ARKAPLAN, StoreCategory.MINI_KART -> econ
        }
        featureDao.upsertEconomyProgress(updated)
        "${target.emoji} ${target.title} kuşanıldı."
    }

    suspend fun toggleInvisibleEntry(userId: String): Result<Boolean> = runCatching {
        val api = apiService
        if (api != null) {
            val token = sessionDataStore?.sessionFlow?.first()?.accessToken?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gizli Kimlik ayarı için oturum açman gerekiyor.")
            val bearer = "Bearer " + token
            val currentResponse = api.fetchMyProgression(bearer)
            if (!currentResponse.isSuccessful) {
                throw IllegalStateException("Sunucu ilerleme bilgisi alınamadı (${currentResponse.code()}).")
            }
            val current = currentResponse.body()
                ?: throw IllegalStateException("Sunucu ilerleme yanıtı boş.")
            val next = !current.hiddenIdentityEnabled
            val updateResponse = api.updateHiddenIdentity(
                bearer,
                com.example.data.remote.HiddenIdentityUpdateRequestDto(enabled = next)
            )
            if (!updateResponse.isSuccessful) {
                val message = when (updateResponse.code()) {
                    403 -> "Gizli Kimlik Modu için İhtişam 1 (40.000 Zenginlik XP) gerekiyor."
                    409 -> "Gizli Kimlik ayarını değiştirmek için önce mikrofon koltuğundan in. Odada kalabilirsin."
                    else -> "Gizli Kimlik ayarı kaydedilemedi (${updateResponse.code()})."
                }
                throw IllegalStateException(message)
            }
            val updated = updateResponse.body()
                ?: throw IllegalStateException("Sunucu ayar yanıtı boş.")
            val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)
            featureDao.upsertEconomyProgress(
                econ.copy(
                    wealthXp = updated.wealthXp.toLongOrNull() ?: econ.wealthXp,
                    charmXp = updated.charmXp.toLongOrNull() ?: econ.charmXp,
                    invisibleRoomEntry = updated.hiddenIdentityEnabled
                )
            )
            updated.hiddenIdentityEnabled
        } else {
            val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)
            if (!LevelCatalog.hasHiddenIdentityMode(econ.wealthXp)) {
                throw IllegalStateException("Gizli Kimlik Modu, İhtişam 1 (40.000 Zenginlik XP) ve üzeri içindir.")
            }
            val next = !econ.invisibleRoomEntry
            featureDao.upsertEconomyProgress(econ.copy(invisibleRoomEntry = next))
            next
        }
    }

    suspend fun recordGiftProgressAndLevels(
        senderId: String,
        recipientId: String,
        gift: GiftType
    ): Long {
        var jackpotBonus = 0L
        database.withTransaction {
            val senderEcon = featureDao.getEconomyProgress(senderId) ?: UserEconomyEntity(userId = senderId)
            // Şanslı hediye sanal jeton iade çarpanı (%15 şans ile 2x veya 5x sanal puan bonusu)
            val roll = rng.nextInt(100)
            val bonusGamePoints = when {
                roll < 5 -> gift.coinCost * 3
                roll < 18 -> gift.coinCost
                else -> 15L
            }
            if (roll < 18) {
                jackpotBonus = bonusGamePoints
            }
            featureDao.upsertEconomyProgress(
                senderEcon.copy(
                    wealthXp = senderEcon.wealthXp + gift.coinCost,
                    gamePoints = senderEcon.gamePoints + bonusGamePoints
                )
            )

            val recipientEcon = featureDao.getEconomyProgress(recipientId) ?: UserEconomyEntity(userId = recipientId)
            featureDao.upsertEconomyProgress(
                recipientEcon.copy(charmXp = recipientEcon.charmXp + gift.diamondReward)
            )

            advanceMissionProgressInternal(senderId, "${senderId}_daily_gift", 1)
            advanceMissionProgressInternal(senderId, "${senderId}_weekly_host", 1)
            advanceMissionProgressInternal(senderId, "${senderId}_weekly_agency", 1)
        }
        return jackpotBonus
    }

    suspend fun advanceRoomOrMicMission(userId: String, missionSuffix: String) {
        advanceMissionProgressInternal(userId, "${userId}_$missionSuffix", 1)
    }

    private suspend fun advanceMissionProgressInternal(userId: String, missionId: String, delta: Int) {
        val list = featureDao.getMissions(userId)
        val target = list.firstOrNull { it.id == missionId } ?: return
        if (target.currentCount < target.targetCount) {
            featureDao.upsertMission(
                target.copy(currentCount = (target.currentCount + delta).coerceAtMost(target.targetCount))
            )
        }
    }

    suspend fun claimMissionReward(userId: String, missionId: String): Result<String> = Result.failure(
        IllegalStateException("Jeton/elmas görev ödülleri, sunucu tarafı görev ilerlemesi ve idempotent ledger endpointi tamamlanana kadar kapalı. Yerel cihazda para benzeri bakiye üretilmez.")
    )

    /**
     * Play Creator Track uyumlu mini oyun motoru:
     * Yalnızca sanal, nakde dönüştürülemeyen `Oyun Puanı` ile oynanır ve ödüller Puan Mağazası'nda kullanılır.
     */
    suspend fun playVirtualMiniGame(
        userId: String,
        game: MiniGameType,
        choiceLabel: String,
        requestNonce: String = UUID.randomUUID().toString()
    ): Result<MiniGameSpinResult> = runCatching {
        database.withTransaction {
            val nonceKey = "minigame:$userId:$requestNonce"
            if (featureDao.getClaimedNonce(nonceKey) != null) {
                throw IllegalStateException("Bu oyun turu zaten işlendi (yinelenen istek engellendi).")
            }
            val econ = featureDao.getEconomyProgress(userId) ?: UserEconomyEntity(userId = userId)
            val cost = game.entryPoints
            if (econ.gamePoints < cost) {
                throw IllegalStateException("Yetersiz Oyun Puanı ($cost Puan gerekli). Görevlerden veya hediyelerden puan kazanabilirsin.")
            }

            featureDao.insertClaimedNonce(
                ClaimedNonceEntity(
                    nonceKey = nonceKey,
                    userId = userId,
                    purpose = "MINI_GAME:${game.name}",
                    createdAtMillis = clock()
                )
            )

            val roll = rng.nextInt(100)
            val multiplier = when {
                roll < 8 -> 3
                roll < 42 -> 2
                roll < 60 -> 1
                else -> 0
            }
            val earned = cost * multiplier
            val updatedPoints = (econ.gamePoints - cost) + earned
            featureDao.upsertEconomyProgress(econ.copy(gamePoints = updatedPoints))

            val summary = when (multiplier) {
                3 -> "Harika! Seçimin ($choiceLabel) 3x çarpan yakaladı: +$earned Oyun Puanı!"
                2 -> "Tebrikler! ($choiceLabel) ile 2x kazandın: +$earned Oyun Puanı."
                1 -> "Başabaş! ($choiceLabel) ile $earned Oyun Puanı geri alındı."
                else -> "Bu turda şans yaver gitmedi ($choiceLabel). $cost sanal puan harcandı."
            }
            MiniGameSpinResult(
                game = game,
                won = multiplier >= 2,
                spentPoints = cost,
                earnedPoints = earned,
                outcomeSummaryTr = summary,
                newTotalPoints = updatedPoints
            )
        }
    }
}
