package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AgencyEntity
import com.example.data.local.BiometricProfileEntity
import com.example.data.local.ClaimedNonceEntity
import com.example.data.local.DiamondPayoutEntity
import com.example.data.local.FeatureDao
import com.example.data.local.GiftHistoryEntity
import com.example.data.local.HostApplicationEntity
import com.example.data.local.KarsimaDatabase
import com.example.data.local.NotificationEntity
import com.example.data.local.PkHistoryEntity
import com.example.data.local.RoomAuditLogEntity
import com.example.data.local.RoomFollowEntity
import com.example.data.local.RoomMemberStateEntity
import com.example.data.local.RoomPkEntity
import com.example.data.local.SpeakerRequestEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VoiceRoomEntity
import com.example.data.local.VoiceRoomMessageEntity
import com.example.data.local.VoiceRoomSeatEntity
import com.example.data.local.WalletEntity
import com.example.data.remote.AgencyCommissionListDto
import com.example.data.remote.CoinBankMovementsResponseDto
import com.example.data.remote.PublisherQuotaSnapshotDto
import com.example.data.remote.PublisherQuotaHistoryResponseDto
import com.example.data.remote.PublisherQuotaClaimResponseDto
import com.example.data.remote.BackendUnavailableException
import com.example.data.remote.ClaimNonceRequestDto
import com.example.data.remote.KarsimaApiService
import com.example.data.remote.RoomGiftRequestDto
import com.example.data.remote.RoomLiveKitTokenRequestDto
import com.example.data.remote.RoomLiveKitTokenResponseDto
import com.example.data.remote.VoiceRoomJoinRequestDto
import com.example.data.remote.VoiceRoomJoinResponseDto
import com.example.data.remote.VoiceRoomParticipantsResponseDto
import com.example.data.remote.RoomModerationRequestDto
import com.example.data.remote.RoomModeratorRequestDto
import com.example.data.remote.RoomUnbanRequestDto
import com.example.data.remote.RoomModerationActionDto
import com.example.data.remote.SeatAuthorityActionRequestDto
import com.example.data.remote.ResolveRoomParticipantKeyRequestDto
import com.example.data.remote.WithdrawalRequestDto
import com.example.data.remote.VoiceRoomCreateRequestDto
import com.example.domain.model.AccountStatus
import com.example.domain.model.AgencySummary
import com.example.domain.model.AgencyTierConfig
import com.example.domain.model.AgencyTierGrade
import com.example.domain.model.BiometricVerificationStatus
import com.example.domain.model.CoinCatalog
import com.example.domain.model.DiamondPayoutRequest
import com.example.domain.model.Gender
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.GiftLeaderboardRow
import com.example.domain.model.GiftType
import com.example.domain.model.HostApplicationItem
import com.example.domain.model.HostSpecialty
import com.example.domain.model.HostStatus
import com.example.domain.model.PkBattleMode
import com.example.domain.model.PkDurationOption
import com.example.domain.model.PkHistoryEntry
import com.example.domain.model.RoomAuditLogItem
import com.example.domain.model.RoomAuthorityRole
import com.example.domain.model.RoomParticipantInfo
import com.example.domain.model.RoomPkState
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.SpeakerRequestItem
import com.example.domain.model.TransactionStatus
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceRoomCategory
import com.example.domain.model.VoiceRoomMessage
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import com.example.domain.model.WeeklyBonusThresholdConfig
import com.example.domain.model.WeeklyHostBonusState
import com.example.safety.SafetyModerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.time.Instant

class VoiceAgencyRepository(
    private val featureDao: FeatureDao,
    private val database: KarsimaDatabase? = null,
    private val apiService: KarsimaApiService? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun refreshRemoteVoiceRooms(): Result<Int> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Canlı oda listesi için sunucu bağlantısı gerekli."
        )
        val response = service.fetchVoiceRooms()
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Canlı odalar alınamadı (HTTP ${response.code()}).")
        }
        val rooms = response.body()!!.rooms.map { room ->
            VoiceRoomEntity(
                id = room.id,
                title = room.title,
                topic = room.topic,
                category = room.category,
                hostId = room.hostId,
                roomLevel = 3,
                seatCapacity = room.capacity,
                listenerCount = room.memberCount,
                isSimulatedRoom = false,
                isActive = true,
                isRoomLocked = room.isLocked,
                createdAtMillis = runCatching { Instant.parse(room.createdAt).toEpochMilli() }
                    .getOrDefault(clock())
            )
        }
        runInTx {
            featureDao.deactivateAllVoiceRooms()
            rooms.forEach { room ->
                featureDao.upsertVoiceRoom(room)
                val existingSeats = featureDao.getRoomSeats(room.id)
                val existingIndices = existingSeats.mapTo(mutableSetOf()) { it.seatIndex }
                val missingSeats = (0 until room.seatCapacity)
                    .filterNot { it in existingIndices }
                    .map { index ->
                        VoiceRoomSeatEntity(
                            roomId = room.id,
                            seatIndex = index,
                            isHostSeat = index == 0
                        )
                    }
                if (missingSeats.isNotEmpty()) featureDao.upsertRoomSeats(missingSeats)
            }
        }
        rooms.size
    }

    suspend fun ensureVoiceAndAgencySeeded() {
        // Sample agencies and simulated rooms are strictly for offline/demo mode.
        // A connected API must never be populated with synthetic production entities.
        if (apiService != null) return
        val now = clock()
        val seedAgencies = listOf(
            AgencyEntity(
                id = "agency_yildiz",
                name = "Joyo Yıldız Ajans",
                inviteCode = "YILDIZ10",
                ownerId = "demo_peer_elif",
                city = "İstanbul",
                description = "JOYO sesli sohbet odaları ve akşam yayınları için resmi yayıncı ajansı.",
                commissionPercent = 15,
                totalDiamondsEarned = 4_850L,
                isVerifiedAgency = true,
                createdAtMillis = now - 60L * 24 * 60 * 60 * 1000
            ),
            AgencyEntity(
                id = "agency_anadolu",
                name = "Anadolu Ses Kulübü",
                inviteCode = "ANADOLU",
                ownerId = "demo_peer_kaan",
                city = "Ankara",
                description = "Müzik, akustik performans ve sıcak gece muhabbeti yayıncıları topluluğu.",
                commissionPercent = 12,
                totalDiamondsEarned = 3_120L,
                isVerifiedAgency = true,
                createdAtMillis = now - 45L * 24 * 60 * 60 * 1000
            ),
            AgencyEntity(
                id = "agency_gurbet",
                name = "Avrupa Gurbet Ajans",
                inviteCode = "GURBET24",
                ownerId = "demo_peer_zeynep",
                city = "Berlin",
                description = "Yurt dışındaki Türkçe konuşanlar için dil pratiği ve kültür odaları ajansı.",
                commissionPercent = 18,
                totalDiamondsEarned = 2_410L,
                isVerifiedAgency = true,
                createdAtMillis = now - 30L * 24 * 60 * 60 * 1000
            )
        )
        seedAgencies.forEach { agency ->
            if (featureDao.getAgencyById(agency.id) == null) {
                featureDao.upsertAgency(agency)
            }
        }

        val seedRooms = listOf(
            VoiceRoomEntity(
                id = "room_kahve",
                title = "Gece Kahvesi & Tanışma",
                topic = "Kafede yan masada sohbet — mikrofona gel!",
                category = VoiceRoomCategory.TANISMA.name,
                hostId = "demo_peer_elif",
                agencyName = "Joyo Yıldız Ajans",
                roomLevel = 4,
                seatCapacity = 12,
                listenerCount = 18,
                isSimulatedRoom = true,
                isActive = true,
                createdAtMillis = now - 300_000L
            ),
            VoiceRoomEntity(
                id = "room_akustik",
                title = "Akustik Müzik & İstekler",
                topic = "Günün şarkısını paylaş, canlı sohbet et",
                category = VoiceRoomCategory.MUZIK.name,
                hostId = "demo_peer_kaan",
                agencyName = "Anadolu Ses Kulübü",
                roomLevel = 6,
                seatCapacity = 16,
                listenerCount = 24,
                isSimulatedRoom = true,
                isActive = true,
                createdAtMillis = now - 600_000L
            ),
            VoiceRoomEntity(
                id = "room_gurbet",
                title = "Berlin - İstanbul Kültür Köprüsü",
                topic = "Yurt dışı deneyimleri ve dil pratiği",
                category = VoiceRoomCategory.GURBET.name,
                hostId = "demo_peer_zeynep",
                agencyName = "Avrupa Gurbet Ajans",
                roomLevel = 2,
                seatCapacity = 8,
                listenerCount = 11,
                isSimulatedRoom = true,
                isActive = true,
                createdAtMillis = now - 900_000L
            )
        )
        seedRooms.forEach { room ->
            if (featureDao.getVoiceRoomById(room.id) == null) {
                featureDao.upsertVoiceRoom(room)
                val hostUser = featureDao.getUserById(room.hostId)
                val seats = (0 until room.seatCapacity).map { idx ->
                    if (idx == 0) {
                        VoiceRoomSeatEntity(
                            roomId = room.id,
                            seatIndex = 0,
                            occupantId = room.hostId,
                            occupantUsername = hostUser?.username ?: "yayıncı",
                            occupantAvatarUri = hostUser?.avatarUri,
                            isHostSeat = true,
                            isMuted = false,
                            isLocked = false,
                            isVerifiedBiometric = true
                        )
                    } else {
                        VoiceRoomSeatEntity(
                            roomId = room.id,
                            seatIndex = idx,
                            isHostSeat = false
                        )
                    }
                }
                featureDao.upsertRoomSeats(seats)
                featureDao.insertRoomMessage(
                    VoiceRoomMessageEntity(
                        id = UUID.randomUUID().toString(),
                        roomId = room.id,
                        senderUsername = hostUser?.username ?: "host",
                        text = "Sesli odaya hoş geldin! Boş koltuklardan birine dokunup sohbete katılabilirsin.",
                        isGiftSystem = false,
                        createdAtMillis = now
                    )
                )
            }
        }
    }

    // --- Biyometrik Doğrulama ---

    fun observeBiometricProfile(
        userId: String,
        hardwareAvailable: Boolean,
        hardwareLabelTr: String
    ): Flow<BiometricVerificationStatus> =
        featureDao.observeBiometricProfile(userId).map { entity ->
            BiometricVerificationStatus(
                hardwareAvailable = hardwareAvailable,
                hardwareStatusLabelTr = hardwareLabelTr,
                deviceBiometricPassed = entity?.deviceBiometricPassed ?: false,
                voiceprintCaptured = !entity?.voiceprintHash.isNullOrBlank(),
                livenessSelfieCaptured = !entity?.livenessSelfieUri.isNullOrBlank(),
                voiceprintDigestShort = entity?.voiceprintHash?.take(12),
                verifiedAtMillis = entity?.verifiedAtMillis
            )
        }

    suspend fun recordDeviceBiometricPassed(userId: String) {
        val current = featureDao.getBiometricProfile(userId) ?: BiometricProfileEntity(userId = userId)
        val updated = current.copy(deviceBiometricPassed = true)
        saveBiometricAndSyncUser(updated)
    }

    suspend fun recordVoiceprint(userId: String, digestHex: String) {
        val current = featureDao.getBiometricProfile(userId) ?: BiometricProfileEntity(userId = userId)
        val updated = current.copy(voiceprintHash = digestHex)
        // A local audio hash only proves that a sample was captured; it is not speaker identity verification.
        saveBiometricAndSyncUser(updated)
    }

    suspend fun recordLivenessSelfie(userId: String, selfieUriOrToken: String) {
        val current = featureDao.getBiometricProfile(userId) ?: BiometricProfileEntity(userId = userId)
        val updated = current.copy(livenessSelfieUri = selfieUriOrToken)
        saveBiometricAndSyncUser(updated)
    }

    private suspend fun saveBiometricAndSyncUser(profile: BiometricProfileEntity) {
        // Device unlock, an audio digest, and a picked selfie are local evidence captures only.
        // Do not mark identity, age, voice, or liveness as verified without a trusted server review.
        val pendingProfile = profile.copy(verifiedAtMillis = null)
        featureDao.upsertBiometricProfile(pendingProfile)
        featureDao.getUserById(profile.userId)?.let { user ->
            featureDao.updateUser(
                user.copy(
                    biometricVerified = false,
                    voiceVerified = false
                )
            )
        }
    }

    // --- Ajanslar ve Yayıncı (Host) Kayıt Sistemi ---

    fun observeAgencies(): Flow<List<AgencySummary>> =
        featureDao.observeAllAgencies().map { entities ->
            entities.map { agency ->
                val ownerName = featureDao.getUserById(agency.ownerId)?.username ?: "ajans_lideri"
                val activeHosts = featureDao.countApprovedHostsInAgency(agency.id)
                AgencySummary(
                    id = agency.id,
                    name = agency.name,
                    inviteCode = agency.inviteCode,
                    ownerId = agency.ownerId,
                    ownerUsername = ownerName,
                    city = agency.city,
                    description = agency.description,
                    commissionPercent = agency.commissionPercent,
                    activeHostsCount = activeHosts,
                    totalDiamondsEarned = agency.totalDiamondsEarned,
                    isVerifiedAgency = agency.isVerifiedAgency
                )
            }
        }

    fun observeHostApplications(): Flow<List<HostApplicationItem>> =
        featureDao.observeAllHostApplications().map { list ->
            list.map { app ->
                val applicantName = featureDao.getUserById(app.userId)?.username ?: "kullanıcı"
                val agencyName = featureDao.getAgencyById(app.agencyId)?.name ?: "Ajans"
                HostApplicationItem(
                    id = app.id,
                    userId = app.userId,
                    username = applicantName,
                    agencyId = app.agencyId,
                    agencyName = agencyName,
                    specialty = HostSpecialty.fromNameOrDefault(app.specialty),
                    pitch = app.pitch,
                    biometricVerifiedAtApply = app.biometricVerifiedAtApply,
                    status = HostStatus.fromNameOrDefault(app.status),
                    reviewerNote = app.reviewerNote,
                    createdAtMillis = app.createdAtMillis
                )
            }
        }

    fun observeDiamondPayouts(userId: String): Flow<List<DiamondPayoutRequest>> =
        featureDao.observeDiamondPayouts(userId).map { list ->
            list.map {
                DiamondPayoutRequest(
                    id = it.id,
                    userId = it.userId,
                    agencyId = it.agencyId,
                    grossDiamonds = it.grossDiamonds,
                    agencyCommissionDiamonds = it.agencyCommissionDiamonds,
                    netDiamonds = it.netDiamonds,
                    ibanMasked = it.ibanMasked,
                    status = it.status,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    suspend fun applyToAgency(
        userId: String,
        inviteCodeOrAgencyId: String,
        specialty: HostSpecialty,
        rawPitch: String
    ): Result<AgencySummary> = runCatching {
        if (apiService != null) {
            throw BackendUnavailableException(
                "Yayıncı başvurusu sunucu tarafında henüz desteklenmiyor. Yerel kayıt üretimi engellendi."
            )
        }
        val user = featureDao.getUserById(userId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        if (!user.biometricVerified) {
            throw IllegalStateException("Ajansa kayıt olmak için önce Biyometrik Doğrulamayı (Cihaz + Ses İmzası + Canlılık) tamamlamalısın.")
        }
        val cleanPitch = SafetyModerator.sanitizePlainText(rawPitch, 250)
        if (cleanPitch.length < 10) {
            throw IllegalArgumentException("Lütfen en az 10 karakterlik kısa bir yayıncı tanıtımı yaz.")
        }
        val agency = featureDao.getAgencyById(inviteCodeOrAgencyId.trim())
            ?: featureDao.getAgencyByInviteCode(inviteCodeOrAgencyId.trim())
            ?: throw IllegalStateException("Girilen davet koduna ait ajans bulunamadı.")

        val now = clock()
        featureDao.upsertHostApplication(
            HostApplicationEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                agencyId = agency.id,
                specialty = specialty.name,
                pitch = cleanPitch,
                biometricVerifiedAtApply = true,
                status = HostStatus.PENDING.name,
                createdAtMillis = now
            )
        )
        featureDao.updateUser(
            user.copy(
                agencyId = agency.id,
                hostStatus = HostStatus.PENDING.name
            )
        )
        featureDao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                type = "AGENCY_APPLY",
                title = "Ajans başvurusu alındı",
                body = "${agency.name} başvurunu incelemeye aldı.",
                createdAtMillis = now
            )
        )

        val ownerName = featureDao.getUserById(agency.ownerId)?.username ?: "ajans_lideri"
        AgencySummary(
            id = agency.id,
            name = agency.name,
            inviteCode = agency.inviteCode,
            ownerId = agency.ownerId,
            ownerUsername = ownerName,
            city = agency.city,
            description = agency.description,
            commissionPercent = agency.commissionPercent,
            activeHostsCount = featureDao.countApprovedHostsInAgency(agency.id),
            totalDiamondsEarned = agency.totalDiamondsEarned,
            isVerifiedAgency = agency.isVerifiedAgency
        )
    }

    suspend fun createAgency(
        ownerId: String,
        rawName: String,
        rawInviteCode: String,
        rawCity: String,
        rawDescription: String,
        commissionPercent: Int
    ): Result<AgencySummary> = runCatching {
        if (apiService != null) {
            throw BackendUnavailableException(
                "Ajans oluşturma akışının Android sunucu entegrasyonu tamamlanmadı. Yerel üretim kaydı engellendi."
            )
        }
        val owner = featureDao.getUserById(ownerId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        if (!owner.biometricVerified) {
            throw IllegalStateException("Yeni ajans kurmak için önce Biyometrik Doğrulamayı tamamlamalısın.")
        }
        val cleanName = SafetyModerator.sanitizePlainText(rawName, 40)
        val cleanCode = rawInviteCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val cleanCity = SafetyModerator.sanitizePlainText(rawCity, 30).ifBlank { "İstanbul" }
        val cleanDesc = SafetyModerator.sanitizePlainText(rawDescription, 180)
        if (cleanName.length < 3) throw IllegalArgumentException("Ajans adı en az 3 karakter olmalıdır.")
        if (cleanCode.length !in 4..12) throw IllegalArgumentException("Davet kodu 4-12 harf/rakam olmalıdır.")
        if (commissionPercent !in 5..25) throw IllegalArgumentException("Ajans komisyonu %5 ile %25 arasında olmalıdır.")
        if (featureDao.getAgencyByInviteCode(cleanCode) != null) {
            throw IllegalStateException("Bu davet kodu zaten kullanılıyor.")
        }

        val now = clock()
        val agency = AgencyEntity(
            id = "agency_${UUID.randomUUID()}",
            name = cleanName,
            inviteCode = cleanCode,
            ownerId = ownerId,
            city = cleanCity,
            description = cleanDesc.ifBlank { "Sesli sohbet ve oda yayıncıları ajansı." },
            commissionPercent = commissionPercent,
            totalDiamondsEarned = 0L,
            isVerifiedAgency = true,
            createdAtMillis = now
        )
        featureDao.upsertAgency(agency)
        featureDao.updateUser(
            owner.copy(
                agencyId = agency.id,
                hostStatus = HostStatus.APPROVED.name
            )
        )

        AgencySummary(
            id = agency.id,
            name = agency.name,
            inviteCode = agency.inviteCode,
            ownerId = ownerId,
            ownerUsername = owner.username ?: "lider",
            city = agency.city,
            description = agency.description,
            commissionPercent = agency.commissionPercent,
            activeHostsCount = 1,
            totalDiamondsEarned = 0L,
            isVerifiedAgency = true
        )
    }

    suspend fun reviewHostApplication(
        reviewerId: String,
        applicationId: String,
        approve: Boolean,
        note: String = ""
    ): Result<Unit> = runCatching {
        if (apiService != null) {
            throw BackendUnavailableException(
                "Yayıncı başvurusu inceleme endpoint'i bulunmadığından yerel onay/reddetme engellendi."
            )
        }
        val app = featureDao.getHostApplicationById(applicationId)
            ?: throw IllegalStateException("Başvuru bulunamadı.")
        val applicant = featureDao.getUserById(app.userId)
            ?: throw IllegalStateException("Başvuran kullanıcı bulunamadı.")
        val newStatus = if (approve) HostStatus.APPROVED else HostStatus.REJECTED
        val cleanNote = SafetyModerator.sanitizePlainText(note, 150)

        featureDao.upsertHostApplication(
            app.copy(
                status = newStatus.name,
                reviewerNote = cleanNote.ifBlank { null },
                reviewedBy = reviewerId
            )
        )
        featureDao.updateUser(
            applicant.copy(
                agencyId = if (approve) app.agencyId else null,
                hostStatus = newStatus.name
            )
        )
        featureDao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                userId = app.userId,
                type = "AGENCY_REVIEW",
                title = if (approve) "Ajans başvurun onaylandı!" else "Ajans başvurusu reddedildi",
                body = if (approve) {
                    "Artık onaylı Joyo sesli yayıncısısın. Oda kurup hediyelerden Elmas kazanabilirsin."
                } else {
                    cleanNote.ifBlank { "Başvuru kriterleri şu an karşılanmadı." }
                },
                createdAtMillis = clock()
            )
        )
    }

    suspend fun requestDiamondPayout(
        userId: String,
        ibanOrAccount: String,
        diamondsAmount: Long,
        biometricConfirmed: Boolean,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<DiamondPayoutRequest> = runCatching {
        if (!biometricConfirmed) {
            throw SecurityException("Ödeme talebi için biyometrik onay gereklidir.")
        }
        val service = apiService ?: throw BackendUnavailableException(
            "Elmas çekimi yalnızca sunucu cüzdanı üzerinden yapılabilir; API bağlantısı bulunamadı."
        )
        val user = featureDao.getUserById(userId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        if (!user.biometricVerified) {
            throw IllegalStateException("Ödeme talebi için cihaz biyometrisi zorunludur.")
        }
        if (diamondsAmount < CoinCatalog.MIN_DIAMOND_PAYOUT) {
            throw IllegalArgumentException("Minimum çekim tutarı ${CoinCatalog.MIN_DIAMOND_PAYOUT} Elmastır.")
        }
        val cleanIban = ibanOrAccount.trim().replace(" ", "").uppercase()
        val response = service.requestWithdrawal(
            idempotencyKey = idempotencyKey,
            body = WithdrawalRequestDto(
                ibanOrAccount = cleanIban,
                diamondsAmount = diamondsAmount
            )
        )
        if (!response.isSuccessful) {
            throw BackendUnavailableException(
                "Sunucu çekim talebini kabul etmedi (HTTP ${response.code()}). KYC ve ödeme ayarlarını kontrol edin."
            )
        }
        val transaction = response.body()
            ?: throw BackendUnavailableException("Sunucudan çekim onayı alınamadı.")
        val walletResponse = runCatching { service.fetchWallet() }.getOrNull()
        val serverWallet = walletResponse?.takeIf { it.isSuccessful }?.body()
        if (serverWallet != null && serverWallet.userId == userId) {
            featureDao.upsertWallet(
                WalletEntity(
                    userId = userId,
                    coinBalance = serverWallet.coinBalance.coerceAtLeast(0L),
                    diamondBalance = serverWallet.diamondBalance.coerceAtLeast(0L),
                    isVip = serverWallet.vipTier != "STANDARD" &&
                        (serverWallet.vipExpiresAtMillis ?: 0L) > clock(),
                    vipExpiresAtMillis = serverWallet.vipExpiresAtMillis,
                    updatedAtMillis = clock()
                )
            )
        }
        val cleanMasked = cleanIban.take(4) + "****" + cleanIban.takeLast(4)
        val payout = DiamondPayoutEntity(
            id = transaction.id,
            userId = userId,
            agencyId = null,
            grossDiamonds = diamondsAmount,
            agencyCommissionDiamonds = 0L,
            netDiamonds = diamondsAmount,
            ibanMasked = cleanMasked,
            status = "PENDING_REVIEW",
            createdAtMillis = transaction.createdAtMillis
        )
        featureDao.insertDiamondPayout(payout)
        DiamondPayoutRequest(
            id = payout.id,
            userId = payout.userId,
            agencyId = payout.agencyId,
            grossDiamonds = payout.grossDiamonds,
            agencyCommissionDiamonds = payout.agencyCommissionDiamonds,
            netDiamonds = payout.netDiamonds,
            ibanMasked = payout.ibanMasked,
            status = payout.status,
            createdAtMillis = payout.createdAtMillis
        )
    }

    // --- JOYO Sesli Odalar, Dinamik Koltuklar & PK ---

    private suspend fun <T> runInTx(block: suspend () -> T): T {
        val db = database
        return if (db != null) db.withTransaction { block() } else block()
    }

    fun observeVoiceRooms(): Flow<List<VoiceRoomSummary>> =
        featureDao.observeActiveVoiceRooms().map { rooms ->
            rooms.map { room ->
                val hostName = featureDao.getUserById(room.hostId)?.username ?: "host"
                val occupied = featureDao.countOccupiedSeats(room.id)
                VoiceRoomSummary(
                    id = room.id,
                    title = room.title,
                    topic = room.topic,
                    category = VoiceRoomCategory.fromNameOrDefault(room.category),
                    hostId = room.hostId,
                    hostUsername = hostName,
                    agencyName = room.agencyName,
                    roomLevel = room.roomLevel,
                    seatCapacity = room.seatCapacity,
                    isPasswordLocked = !room.passwordPin.isNullOrBlank(),
                    listenerCount = room.listenerCount,
                    occupiedSeatsCount = occupied,
                    isSimulatedRoom = room.isSimulatedRoom,
                    isActive = room.isActive,
                    rulesText = room.rulesText,
                    isRoomLocked = room.isRoomLocked
                )
            }
        }

    fun observeFollowedRoomIds(userId: String): Flow<List<String>> =
        featureDao.observeFollowedRoomIds(userId)

    suspend fun toggleFollowRoom(userId: String, roomId: String, currentlyFollowed: Boolean) {
        if (currentlyFollowed) {
            featureDao.unfollowRoom(userId, roomId)
        } else {
            featureDao.followRoom(RoomFollowEntity(userId, roomId, clock()))
        }
    }

    fun isRemoteBackendConfigured(): Boolean = apiService != null

    private suspend fun resolveRemoteParticipantKey(roomId: String, targetUserId: String): String {
        val service = apiService ?: throw BackendUnavailableException("Canlı moderasyon için sunucu bağlantısı gerekli.")
        val response = service.resolveRoomParticipantKey(
            roomId,
            ResolveRoomParticipantKeyRequestDto(targetUserId)
        )
        val body = response.body()
        if (!response.isSuccessful || body?.participantKey.isNullOrBlank()) {
            throw IllegalStateException("Katılımcı güvenli moderasyon anahtarı alınamadı (HTTP ${response.code()}).")
        }
        return body!!.participantKey
    }


    suspend fun applyRemoteRoomModeration(
        roomId: String,
        participantKey: String,
        action: String,
        muted: Boolean? = null,
        durationHours: Int? = null,
        reason: String = ""
    ): Result<String> = runCatching {
        require(participantKey.matches(Regex("^[a-fA-F0-9]{40}$"))) { "Katılımcı anahtarı geçersiz." }
        val service = apiService ?: throw BackendUnavailableException("Oda moderasyonu için sunucu bağlantısı gerekli.")
        val cleanReason = reason.trim().take(240)
        val body = RoomModerationRequestDto(
            participantKey = participantKey,
            reason = cleanReason,
            muted = muted,
            durationHours = durationHours
        )
        val response = when (action) {
            "MUTE", "UNMUTE" -> service.setRoomParticipantMute(roomId, body.copy(muted = action == "MUTE"))
            "KICK" -> service.kickRoomParticipant(roomId, body)
            "BAN" -> {
                val ban = service.banRoomParticipant(roomId, body)
                if (!ban.isSuccessful || ban.body()?.accepted != true) {
                    throw IllegalStateException("Oda yasağı uygulanamadı (HTTP ${ban.code()}).")
                }
                return@runCatching if (ban.body()?.expiresAt == null) "Katılımcı odadan kalıcı olarak yasaklandı." else "Katılımcı süreli olarak yasaklandı."
            }
            else -> throw IllegalArgumentException("Desteklenmeyen moderasyon işlemi.")
        }
        if (!response.isSuccessful || response.body()?.accepted != true) {
            val message = when (response.code()) {
                403 -> "Bu işlem için oda yetkiniz bulunmuyor."
                404 -> "Katılımcı artık odada değil."
                409 -> "Katılımcının durumu değişti; listeyi yenileyin."
                429 -> "Çok sık işlem yapıldı. Biraz bekleyin."
                else -> "Oda moderasyon işlemi başarısız (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        when (action) {
            "MUTE" -> "Katılımcının mikrofonu susturuldu."
            "UNMUTE" -> "Katılımcının mikrofonu açıldı."
            else -> "Katılımcı odadan çıkarıldı."
        }
    }

    suspend fun setRemoteRoomModerator(
        roomId: String,
        participantKey: String,
        moderator: Boolean,
        reason: String = ""
    ): Result<String> = runCatching {
        require(participantKey.matches(Regex("^[a-fA-F0-9]{40}$"))) { "Katılımcı anahtarı geçersiz." }
        val service = apiService ?: throw BackendUnavailableException("Moderatör yönetimi için sunucu bağlantısı gerekli.")
        val response = service.setRoomModerator(roomId, RoomModeratorRequestDto(participantKey, moderator, reason.trim().take(240)))
        if (!response.isSuccessful || response.body()?.accepted != true) {
            throw IllegalStateException("Moderatör rolü güncellenemedi (HTTP ${response.code()}).")
        }
        if (moderator) "Moderatör yetkisi verildi." else "Moderatör yetkisi kaldırıldı."
    }

    suspend fun revokeRemoteRoomBan(roomId: String, actionId: String): Result<String> = runCatching {
        require(actionId.isNotBlank()) { "Yasak işlem kimliği bulunamadı." }
        val service = apiService ?: throw BackendUnavailableException("Yasak yönetimi için sunucu bağlantısı gerekli.")
        val response = service.unbanRoomParticipant(roomId, RoomUnbanRequestDto(actionId))
        if (!response.isSuccessful || response.body()?.accepted != true) {
            throw IllegalStateException("Oda yasağı kaldırılamadı (HTTP ${response.code()}).")
        }
        "Oda yasağı kaldırıldı."
    }

    suspend fun fetchRemoteRoomModerationActions(roomId: String): Result<List<RoomModerationActionDto>> = runCatching {
        val service = apiService ?: throw BackendUnavailableException("Moderasyon geçmişi için sunucu bağlantısı gerekli.")
        val response = service.fetchRoomModerationActions(roomId, 50)
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Moderasyon geçmişi alınamadı (HTTP ${response.code()}).")
        }
        response.body()!!.actions
    }

    suspend fun fetchRemoteRoomParticipants(roomId: String): Result<VoiceRoomParticipantsResponseDto> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Katılımcı listesini yenilemek için sunucu bağlantısı gerekli."
        )
        val response = service.fetchVoiceRoomParticipants(roomId)
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            val message = when (response.code()) {
                403 -> "Katılımcı listesini görmek için odaya katılmış olmalısınız."
                404 -> "Oda artık aktif değil."
                else -> "Katılımcı listesi alınamadı (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        body
    }

    suspend fun syncRemoteRoomSeat(
        roomId: String,
        userId: String,
        seatIndex: Int?,
        grantedRole: String
    ) {
        val user = featureDao.getUserById(userId) ?: return
        val seats = featureDao.getRoomSeats(roomId)
        seats.filter { it.occupantId == userId && it.seatIndex != seatIndex }.forEach { seat ->
            featureDao.upsertRoomSeat(
                seat.copy(
                    occupantId = null,
                    occupantUsername = null,
                    occupantAvatarUri = null,
                    isMuted = true,
                    isVerifiedBiometric = false
                )
            )
        }
        if (seatIndex == null) return
        val target = seats.firstOrNull { it.seatIndex == seatIndex }
            ?: VoiceRoomSeatEntity(
                roomId = roomId,
                seatIndex = seatIndex,
                isHostSeat = grantedRole == "HOST" || seatIndex == 0
            )
        featureDao.upsertRoomSeat(
            target.copy(
                occupantId = userId,
                occupantUsername = user.username ?: "Joyo üyesi",
                occupantAvatarUri = user.avatarUri,
                isHostSeat = grantedRole == "HOST" || seatIndex == 0,
                isMuted = true,
                isVerifiedBiometric = user.biometricVerified
            )
        )
    }

    suspend fun joinRemoteVoiceRoom(roomId: String, enteredPin: String?): Result<VoiceRoomJoinResponseDto> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Canlı sesli odaya katılmak için sunucu bağlantısı gerekli."
        )
        val response = service.joinVoiceRoom(
            roomId = roomId,
            body = VoiceRoomJoinRequestDto(pin = enteredPin?.trim()?.takeIf { it.isNotBlank() })
        )
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            val reason = when (response.code()) {
                403 -> "Oda şifresi hatalı veya bu odaya katılma yetkiniz yok."
                404 -> "Oda artık aktif değil."
                409 -> "Oda dolu veya katılım çakışması oluştu."
                503 -> "Ses sunucusu henüz yapılandırılmamış."
                else -> "Odaya katılım başarısız (HTTP ${response.code()})."
            }
            throw IllegalStateException(reason)
        }
        body
    }

    suspend fun leaveRemoteVoiceRoom(roomId: String): Result<Unit> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Sunucu bağlantısı olmadan oda üyeliği kapatılamaz."
        )
        val response = service.leaveVoiceRoom(roomId)
        if (!response.isSuccessful) {
            throw IllegalStateException("Oda üyeliği sunucuda kapatılamadı (HTTP ${response.code()}).")
        }
    }

    suspend fun verifyRoomEntry(roomId: String, enteredPin: String?): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId)
            ?: throw IllegalStateException("Sesli oda bulunamadı.")
        val requiredPin = room.passwordPin
        if (!requiredPin.isNullOrBlank() && requiredPin != enteredPin?.trim()) {
            throw IllegalArgumentException("Oda şifresi hatalı.")
        }
    }

    fun observeRoomSeats(roomId: String): Flow<List<VoiceRoomSeat>> =
        featureDao.observeRoomSeatsWithPrivacy(roomId).map { list ->
            list.map {
                VoiceRoomSeat(
                    seatIndex = it.seatIndex,
                    occupantId = it.occupantId,
                    occupantUsername = it.occupantUsername,
                    occupantAvatarUri = it.occupantAvatarUri,
                    isHostSeat = it.isHostSeat,
                    isMuted = it.isMuted,
                    isLocked = it.isLocked,
                    isVerifiedBiometric = it.isVerifiedBiometric,
                    isIdentityHidden = it.isIdentityHidden
                )
            }
        }

    fun observeRoomMessages(roomId: String): Flow<List<VoiceRoomMessage>> =
        featureDao.observeRoomMessagesWithPrivacy(roomId).map { list ->
            list.map {
                VoiceRoomMessage(
                    id = it.id,
                    roomId = it.roomId,
                    senderUsername = it.senderUsername,
                    text = it.text,
                    isGiftSystem = it.isGiftSystem,
                    createdAtMillis = it.createdAtMillis,
                    isIdentityHidden = it.isIdentityHidden
                )
            }
        }

    fun observeRoomPk(roomId: String): Flow<RoomPkState> =
        featureDao.observeRoomPk(roomId).map { entity ->
            if (entity == null) {
                RoomPkState(roomId = roomId)
            } else {
                RoomPkState(
                    roomId = entity.roomId,
                    isActive = entity.isActive,
                    mode = PkBattleMode.entries.firstOrNull { it.name == entity.mode } ?: PkBattleMode.TEAM_PK,
                    durationLabel = entity.durationLabel,
                    redScore = entity.redScore,
                    blueScore = entity.blueScore,
                    endsAtMillis = entity.endsAtMillis
                )
            }
        }

    fun observeRoomAuditLogs(roomId: String): Flow<List<RoomAuditLogItem>> =
        featureDao.observeRoomAuditLogs(roomId).map { logs ->
            logs.map {
                RoomAuditLogItem(
                    id = it.id,
                    roomId = it.roomId,
                    actorUsername = it.actorUsername,
                    actionSummary = it.actionSummary,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    suspend fun createVoiceRoom(
        hostId: String,
        rawTitle: String,
        rawTopic: String,
        category: VoiceRoomCategory,
        seatMode: RoomSeatMode = RoomSeatMode.SEAT_8,
        rawPasswordPin: String = ""
    ): Result<String> = runCatching {
        val host = featureDao.getUserById(hostId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val cleanTitle = SafetyModerator.sanitizePlainText(rawTitle, 45)
        val cleanTopic = SafetyModerator.sanitizePlainText(rawTopic, 100)
        if (cleanTitle.length < 3) throw IllegalArgumentException("Oda başlığı en az 3 karakter olmalıdır.")

        val cleanPin = rawPasswordPin.trim().take(6).ifBlank { null }
        val agencyName = host.agencyId?.let { featureDao.getAgencyById(it)?.name }
        val roomId = "room_${UUID.randomUUID()}"
        val now = clock()

        // Kullanıcının yeni odası 8/10/12 veya biyometrik onaylıysa Lv.3+ koltuk modlarını açar
        val initialRoomLevel = if (host.biometricVerified) 6 else 3
        val effectiveCapacity = if (initialRoomLevel >= seatMode.requiredRoomLevel) {
            seatMode.seatCount
        } else {
            RoomSeatMode.SEAT_12.seatCount
        }

        if (apiService != null) {
            require(effectiveCapacity in setOf(8, 10, 12, 14, 16, 17, 20, 24, 30, 48)) {
                "Seçilen koltuk kapasitesi sunucu tarafından desteklenmiyor."
            }
            val response = apiService.createVoiceRoom(
                VoiceRoomCreateRequestDto(
                    title = cleanTitle,
                    topic = cleanTopic.ifBlank { "Herkese açık sesli sohbet odası" },
                    category = category.name,
                    capacity = effectiveCapacity,
                    pin = cleanPin
                )
            )
            val remote = response.body()
            if (!response.isSuccessful || remote == null) {
                val message = if (response.code() == 503) {
                    "Canlı ses sunucusu yapılandırılmamış. Oda açmadan önce LiveKit bağlantısı kurulmalı."
                } else {
                    "Sesli oda sunucuda oluşturulamadı (HTTP ${response.code()})."
                }
                throw IllegalStateException(message)
            }
            val createdAt = runCatching { Instant.parse(remote.createdAt).toEpochMilli() }.getOrDefault(now)
            runInTx {
                featureDao.upsertVoiceRoom(
                    VoiceRoomEntity(
                        id = remote.id,
                        title = remote.title,
                        topic = remote.topic,
                        category = remote.category,
                        hostId = remote.hostId,
                        agencyName = agencyName,
                        roomLevel = initialRoomLevel,
                        seatCapacity = remote.capacity,
                        listenerCount = remote.memberCount,
                        isSimulatedRoom = false,
                        isActive = true,
                        isRoomLocked = remote.isLocked,
                        createdAtMillis = createdAt
                    )
                )
                featureDao.upsertRoomSeats((0 until remote.capacity).map { index ->
                    if (index == 0) VoiceRoomSeatEntity(
                        roomId = remote.id,
                        seatIndex = 0,
                        occupantId = hostId,
                        occupantUsername = host.username ?: "yayıncı",
                        occupantAvatarUri = host.avatarUri,
                        isHostSeat = true,
                        isMuted = false,
                        isLocked = false,
                        isVerifiedBiometric = host.biometricVerified
                    ) else VoiceRoomSeatEntity(roomId = remote.id, seatIndex = index)
                })
            }
            return@runCatching remote.id
        }

        runInTx {
            featureDao.upsertVoiceRoom(
                VoiceRoomEntity(
                    id = roomId,
                    title = cleanTitle,
                    topic = cleanTopic.ifBlank { "Herkese açık sesli sohbet odası" },
                    category = category.name,
                    hostId = hostId,
                    agencyName = agencyName,
                    roomLevel = initialRoomLevel,
                    seatCapacity = effectiveCapacity,
                    passwordPin = cleanPin,
                    listenerCount = 1,
                    isSimulatedRoom = false,
                    isActive = true,
                    createdAtMillis = now
                )
            )
            val seats = (0 until effectiveCapacity).map { idx ->
                if (idx == 0) {
                    VoiceRoomSeatEntity(
                        roomId = roomId,
                        seatIndex = 0,
                        occupantId = hostId,
                        occupantUsername = host.username ?: "yayıncı",
                        occupantAvatarUri = host.avatarUri,
                        isHostSeat = true,
                        isMuted = false,
                        isLocked = false,
                        isVerifiedBiometric = host.biometricVerified
                    )
                } else {
                    VoiceRoomSeatEntity(roomId = roomId, seatIndex = idx)
                }
            }
            featureDao.upsertRoomSeats(seats)
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    senderUsername = host.username ?: "host",
                    text = "Sesli oda açıldı ($effectiveCapacity koltuk)! Mikrofona geçmek için boş koltuk seçebilirsin.",
                    isGiftSystem = false,
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = host.username ?: "host",
                    actionSummary = "Oda açıldı ($effectiveCapacity koltuk${if (cleanPin != null) ", şifreli" else ""})",
                    createdAtMillis = now
                )
            )
        }
        roomId
    }

    suspend fun changeRoomSeatMode(
        roomId: String,
        actorId: String,
        targetMode: RoomSeatMode
    ): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId)
            ?: throw IllegalStateException("Oda bulunamadı.")
        if (room.hostId != actorId) {
            throw SecurityException("Koltuk düzenini yalnızca oda sahibi değiştirebilir.")
        }
        if (room.roomLevel < targetMode.requiredRoomLevel) {
            throw IllegalStateException("Bu mod için Oda Seviyesi Lv.${targetMode.requiredRoomLevel} gereklidir (Mevcut: Lv.${room.roomLevel}).")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val existingSeats = featureDao.getRoomSeats(roomId).associateBy { it.seatIndex }
        runInTx {
            featureDao.upsertVoiceRoom(room.copy(seatCapacity = targetMode.seatCount))
            featureDao.trimRoomSeatsAbove(roomId, targetMode.seatCount)
            val missing = (0 until targetMode.seatCount).mapNotNull { idx ->
                if (existingSeats.containsKey(idx)) null
                else VoiceRoomSeatEntity(roomId = roomId, seatIndex = idx)
            }
            if (missing.isNotEmpty()) {
                featureDao.upsertRoomSeats(missing)
            }
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "Koltuk modu ${targetMode.seatCount} kişilik olarak güncellendi",
                    createdAtMillis = clock()
                )
            )
        }
    }

    suspend fun startRoomPk(
        roomId: String,
        actorId: String,
        mode: PkBattleMode,
        duration: PkDurationOption
    ): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId)
            ?: throw IllegalStateException("Oda bulunamadı.")
        if (room.hostId != actorId && !room.isSimulatedRoom) {
            throw SecurityException("PK başlatma yetkisi oda sahibindedir.")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val now = clock()
        val endsAt = duration.minutes?.let { now + it * 60_000L }
        runInTx {
            featureDao.upsertRoomPk(
                RoomPkEntity(
                    roomId = roomId,
                    isActive = true,
                    mode = mode.name,
                    durationLabel = duration.labelTr,
                    redScore = 0L,
                    blueScore = 0L,
                    endsAtMillis = endsAt
                )
            )
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    senderUsername = actorName,
                    text = "⚔️ ${mode.labelTr} başladı (${duration.labelTr})! Hediyelerle takımını öne geçir.",
                    isGiftSystem = true,
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "${mode.labelTr} başlatıldı (${duration.labelTr})",
                    createdAtMillis = now
                )
            )
        }
    }

    suspend fun stopRoomPk(roomId: String, actorId: String): Result<String> = runCatching {
        val pk = featureDao.getRoomPk(roomId) ?: throw IllegalStateException("Aktif PK bulunamadı.")
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val winnerText = when {
            pk.redScore > pk.blueScore -> "🏆 Kırmızı Takım kazandı (${pk.redScore} - ${pk.blueScore})"
            pk.blueScore > pk.redScore -> "🏆 Mavi Takım kazandı (${pk.blueScore} - ${pk.redScore})"
            else -> "🤝 PK berabere tamamlandı (${pk.redScore} - ${pk.blueScore})"
        }
        val now = clock()
        runInTx {
            featureDao.upsertRoomPk(pk.copy(isActive = false))
            featureDao.insertPkHistory(
                PkHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    mode = pk.mode,
                    durationLabel = pk.durationLabel,
                    redScore = pk.redScore,
                    blueScore = pk.blueScore,
                    winnerSummaryTr = winnerText,
                    endedAtMillis = now
                )
            )
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    senderUsername = actorName,
                    text = winnerText,
                    isGiftSystem = true,
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "PK sonlandırıldı: $winnerText",
                    createdAtMillis = now
                )
            )
        }
        winnerText
    }

    suspend fun clearRoomChat(roomId: String, actorId: String): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        if (room.hostId != actorId && !room.isSimulatedRoom) {
            throw SecurityException("Sohbet temizleme yetkisi oda sahibindedir.")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "moderatör"
        val now = clock()
        runInTx {
            featureDao.clearRoomMessages(roomId)
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    senderUsername = actorName,
                    text = "🧹 Oda sohbet geçmişi temizlendi.",
                    isGiftSystem = true,
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "Oda sohbetini temizledi",
                    createdAtMillis = now
                )
            )
        }
    }

    suspend fun inviteRoomMembersDaily(roomId: String, actorId: String): Result<Unit> = runCatching {
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val now = clock()
        featureDao.insertRoomMessage(
            VoiceRoomMessageEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                senderUsername = actorName,
                text = "📣 @$actorName oda takipçilerini ve arkadaşlarını sesli odaya davet etti!",
                isGiftSystem = true,
                createdAtMillis = now
            )
        )
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorName,
                actionSummary = "Günlük oda çağırma bildirimi gönderdi",
                createdAtMillis = now
            )
        )
    }

    suspend fun recordRoomAudit(roomId: String, actorUsername: String, summary: String) {
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorUsername,
                actionSummary = summary,
                createdAtMillis = clock()
            )
        )
    }

    suspend fun takeOrLeaveSeat(
        roomId: String,
        seatIndex: Int,
        userId: String
    ): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId)
            ?: throw IllegalStateException("Oda bulunamadı.")
        val user = featureDao.getUserById(userId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val memberState = featureDao.getRoomMemberState(roomId, userId)
        if (memberState?.isKicked == true) {
            throw IllegalStateException("Bu odadan çıkarıldığınız için koltuğa oturamazsınız.")
        }
        val seats = featureDao.getRoomSeats(roomId)
        val targetSeat = seats.firstOrNull { it.seatIndex == seatIndex }
            ?: throw IllegalStateException("Koltuk bulunamadı.")

        // Kullanıcı kendi koltuğuna bastıysa koltuktan in
        if (targetSeat.occupantId == userId) {
            featureDao.upsertRoomSeat(
                targetSeat.copy(
                    occupantId = null,
                    occupantUsername = null,
                    occupantAvatarUri = null,
                    isMuted = false,
                    isVerifiedBiometric = false
                )
            )
            return@runCatching
        }

        if (room.isRoomLocked && room.hostId != userId && memberState?.role != RoomAuthorityRole.MODERATOR.name) {
            throw IllegalStateException("Oda şu an kilitli; koltuğa oturmak için mikrofon isteği göndermelisiniz.")
        }
        if (targetSeat.isLocked) {
            throw IllegalStateException("Bu mikrofon koltuğu oda sahibi tarafından kilitli.")
        }
        if (targetSeat.occupantId != null) {
            throw IllegalStateException("Bu koltuk dolu.")
        }

        // Başka koltukta oturuyorsa önce eski koltuğu boşalt
        seats.filter { it.occupantId == userId }.forEach { oldSeat ->
            featureDao.upsertRoomSeat(
                oldSeat.copy(
                    occupantId = null,
                    occupantUsername = null,
                    occupantAvatarUri = null,
                    isMuted = false,
                    isVerifiedBiometric = false
                )
            )
        }

        featureDao.upsertRoomSeat(
            targetSeat.copy(
                occupantId = userId,
                occupantUsername = user.username ?: "konuşmacı",
                occupantAvatarUri = user.avatarUri,
                isMuted = false,
                isVerifiedBiometric = user.biometricVerified
            )
        )
    }

    suspend fun setRoomSeatMuted(roomId: String, userId: String, isMuted: Boolean) {
        val seat = featureDao.getRoomSeats(roomId).firstOrNull { it.occupantId == userId } ?: return
        if (seat.isMuted != isMuted) {
            featureDao.upsertRoomSeat(seat.copy(isMuted = isMuted))
        }
    }

    suspend fun toggleSeatMute(roomId: String, seatIndex: Int, actorId: String) {
        val room = featureDao.getVoiceRoomById(roomId) ?: return
        val seat = featureDao.getRoomSeats(roomId).firstOrNull { it.seatIndex == seatIndex } ?: return
        val isMod = featureDao.getRoomMemberState(roomId, actorId)?.role == RoomAuthorityRole.MODERATOR.name
        if (seat.occupantId == actorId || room.hostId == actorId || isMod) {
            featureDao.upsertRoomSeat(seat.copy(isMuted = !seat.isMuted))
        }
    }

    suspend fun toggleSeatLock(roomId: String, seatIndex: Int, actorId: String) {
        val room = featureDao.getVoiceRoomById(roomId) ?: return
        val isMod = featureDao.getRoomMemberState(roomId, actorId)?.role == RoomAuthorityRole.MODERATOR.name
        if ((room.hostId != actorId && !isMod) || seatIndex == 0) return
        val seat = featureDao.getRoomSeats(roomId).firstOrNull { it.seatIndex == seatIndex } ?: return
        val nextLocked = !seat.isLocked
        featureDao.upsertRoomSeat(seat.copy(isLocked = nextLocked))
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorName,
                actionSummary = "Koltuk #${seatIndex + 1} ${if (nextLocked) "kilitlendi" else "kilidi açıldı"}",
                createdAtMillis = clock()
            )
        )
    }

    suspend fun sendRoomMessage(
        roomId: String,
        senderUsername: String,
        rawText: String,
        senderId: String? = null
    ): Result<Unit> = runCatching {
        if (!senderId.isNullOrBlank()) {
            val state = featureDao.getRoomMemberState(roomId, senderId)
            if (state?.isKicked == true) {
                throw IllegalStateException("Odadan çıkarıldığınız için mesaj gönderemezsiniz.")
            }
            if (state?.isBannedFromChat == true) {
                throw IllegalStateException("Bu odada sohbet yetkiniz kısıtlanmıştır.")
            }
        }
        val clean = SafetyModerator.sanitizePlainText(rawText, 300)
        if (clean.isEmpty()) return@runCatching
        featureDao.insertRoomMessage(
            VoiceRoomMessageEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                senderUsername = senderUsername,
                text = clean,
                isGiftSystem = false,
                createdAtMillis = clock()
            )
        )
    }

    suspend fun sendGiftInVoiceRoom(
        roomId: String,
        senderId: String,
        senderUsername: String,
        recipientId: String,
        recipientUsername: String,
        gift: GiftType,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<Long> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Oda hediyesi için sunucu bağlantısı gerekli. Yerel bakiye üzerinden hediye gönderimi kapalı."
        )
        val response = service.sendRoomGift(
            roomId = roomId,
            idempotencyKey = idempotencyKey,
            body = RoomGiftRequestDto(recipientId = recipientId, giftType = gift.name)
        )
        if (!response.isSuccessful || response.body() == null) {
            val detail = response.errorBody()?.string().orEmpty()
            throw IllegalStateException(
                when (response.code()) {
                    409 -> "Hediye işlemi reddedildi: $detail"
                    404 -> "Oda artık aktif değil."
                    else -> "Hediye sunucuda tamamlanamadı (HTTP ${response.code()})."
                }
            )
        }
        val settled = response.body()!!
        val remainingCoins = settled.senderCoinBalance.toLongOrNull()
            ?: throw IllegalStateException("Sunucu bakiye yanıtı geçersiz.")
        val recipientDiamonds = settled.recipientDiamondBalance.toLongOrNull()
            ?: throw IllegalStateException("Sunucu elmas yanıtı geçersiz.")
        val coinCost = settled.coinCost.toLongOrNull()
            ?: throw IllegalStateException("Sunucu hediye fiyatı geçersiz.")
        val diamondReward = settled.diamondReward.toLongOrNull()
            ?: throw IllegalStateException("Sunucu hediye ödülü geçersiz.")
        val now = clock()
        runInTx {
            featureDao.getWallet(senderId)?.let { sender ->
                featureDao.upsertWallet(sender.copy(coinBalance = remainingCoins, updatedAtMillis = now))
            }
            featureDao.getWallet(recipientId)?.let { recipient ->
                featureDao.upsertWallet(recipient.copy(diamondBalance = recipientDiamonds, updatedAtMillis = now))
            }
            featureDao.insertTransaction(
                TransactionEntity(
                    id = "server-gift-sent-${settled.giftId}",
                    userId = senderId,
                    peerId = recipientId,
                    type = "GIFT_SENT",
                    amount = -coinCost,
                    description = "Odada @$recipientUsername yayıncısına ${gift.emoji} ${gift.labelTr}",
                    status = TransactionStatus.COMPLETED.name,
                    referenceCode = settled.giftId,
                    createdAtMillis = now
                )
            )
            featureDao.insertTransaction(
                TransactionEntity(
                    id = "server-gift-received-${settled.giftId}",
                    userId = recipientId,
                    peerId = senderId,
                    type = "GIFT_RECEIVED",
                    amount = diamondReward,
                    description = "Odada @$senderUsername hediyesinden +${diamondReward} Elmas",
                    status = TransactionStatus.COMPLETED.name,
                    referenceCode = settled.giftId,
                    createdAtMillis = now
                )
            )
            featureDao.insertGiftHistory(
                GiftHistoryEntity(
                    id = settled.giftId,
                    roomId = roomId,
                    senderId = senderId,
                    senderUsername = senderUsername,
                    recipientId = recipientId,
                    recipientUsername = recipientUsername,
                    giftName = gift.name,
                    coinCost = coinCost,
                    diamondReward = diamondReward,
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = "server-gift-message-${settled.giftId}",
                    roomId = roomId,
                    senderUsername = senderUsername,
                    text = "@$senderUsername, @$recipientUsername için ${gift.emoji} ${gift.labelTr} gönderdi! (+${diamondReward} Elmas)",
                    isGiftSystem = true,
                    createdAtMillis = now
                )
            )
        }
        remainingCoins
    }

    // --- LiveKit Oda Yetkilendirme Sözleşmesi, Konuşmacı İstekleri, Moderatör & PK/Hediye Geçmişi ---

    suspend fun requestRoomAuthorityToken(
        roomId: String,
        requestedRole: RoomAuthorityRole
    ): Result<RoomLiveKitTokenResponseDto> = runCatching {
        val service = apiService ?: throw BackendUnavailableException(
            "Sunucu adresi (KARSIMA_API_BASE_URL) tanımlanmadığı için LiveKit ses yayın token'ı üretilemiyor. Yayın yetkisi yalnızca sunucu tarafından verilir."
        )
        val resp = service.requestRoomToken(
            roomId = roomId,
            body = RoomLiveKitTokenRequestDto(roomId = roomId, requestedRole = requestedRole.name)
        )
        if (!resp.isSuccessful || resp.body() == null) {
            throw IllegalStateException("Oda ses token'ı alınamadı (HTTP ${resp.code()}).")
        }
        resp.body()!!
    }

    fun observeSpeakerRequests(roomId: String): Flow<List<SpeakerRequestItem>> =
        featureDao.observePendingSpeakerRequests(roomId).map { list ->
            list.map {
                SpeakerRequestItem(
                    id = it.id,
                    roomId = it.roomId,
                    userId = it.userId,
                    username = it.username,
                    desiredSeatIndex = it.desiredSeatIndex,
                    status = it.status,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    fun observeRoomMembers(roomId: String): Flow<List<RoomParticipantInfo>> =
        featureDao.observeRoomMemberStatesWithPrivacy(roomId).map { states ->
            val seats = featureDao.getRoomSeatsWithPrivacy(roomId)
            val seatByUser = seats.mapNotNull { seat -> seat.occupantId?.let { it to seat } }.toMap()
            val merged = mutableMapOf<String, RoomParticipantInfo>()
            val roleBadgeCache = mutableMapOf<String, Pair<Boolean, Boolean>>()
            suspend fun roleBadges(userId: String): Pair<Boolean, Boolean> {
                roleBadgeCache[userId]?.let { return it }
                val user = featureDao.getUserById(userId)
                val agency = user?.agencyId?.let { featureDao.getAgencyById(it) }
                val result = (agency?.ownerId == userId) to
                    (user?.hostStatus == HostStatus.APPROVED.name)
                roleBadgeCache[userId] = result
                return result
            }
            seats.forEach { seat ->
                val uid = seat.occupantId ?: return@forEach
                val role = if (seat.isHostSeat) RoomAuthorityRole.HOST else RoomAuthorityRole.SPEAKER
                val (isAgencyLeader, isApprovedPublisher) = roleBadges(uid)
                merged[uid] = RoomParticipantInfo(
                    userId = uid,
                    username = seat.occupantUsername ?: "konuşmacı",
                    role = role,
                    seatIndex = seat.seatIndex,
                    isMuted = seat.isMuted,
                    isBannedFromChat = false,
                    isKicked = false,
                    isIdentityHidden = seat.isIdentityHidden,
                    isAgencyLeader = isAgencyLeader,
                    isApprovedPublisher = isApprovedPublisher
                )
            }
            states.forEach { state ->
                val seat = seatByUser[state.userId]
                val role = RoomAuthorityRole.entries.firstOrNull { it.name == state.role }
                    ?: if (seat?.isHostSeat == true) RoomAuthorityRole.HOST
                    else if (seat != null) RoomAuthorityRole.SPEAKER
                    else RoomAuthorityRole.LISTENER
                val (isAgencyLeader, isApprovedPublisher) = roleBadges(state.userId)
                merged[state.userId] = RoomParticipantInfo(
                    userId = state.userId,
                    username = state.username,
                    role = role,
                    seatIndex = seat?.seatIndex,
                    isMuted = seat?.isMuted ?: false,
                    isBannedFromChat = state.isBannedFromChat,
                    isKicked = state.isKicked,
                    isIdentityHidden = state.isIdentityHidden,
                    isAgencyLeader = isAgencyLeader,
                    isApprovedPublisher = isApprovedPublisher
                )
            }
            merged.values.sortedBy { it.role.ordinal }
        }

    fun observePkHistory(roomId: String): Flow<List<PkHistoryEntry>> =
        featureDao.observePkHistory(roomId).map { list ->
            list.map {
                PkHistoryEntry(
                    id = it.id,
                    roomId = it.roomId,
                    mode = PkBattleMode.entries.firstOrNull { m -> m.name == it.mode } ?: PkBattleMode.TEAM_PK,
                    durationLabel = it.durationLabel,
                    redScore = it.redScore,
                    blueScore = it.blueScore,
                    winnerSummaryTr = it.winnerSummaryTr,
                    endedAtMillis = it.endedAtMillis
                )
            }
        }

    fun observeRoomGiftHistory(roomId: String): Flow<List<GiftHistoryEntry>> =
        featureDao.observeRoomGiftHistoryWithPrivacy(roomId).map { list ->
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
                    createdAtMillis = row.createdAtMillis,
                    isSenderIdentityHidden = row.isSenderIdentityHidden,
                    isRecipientIdentityHidden = row.isRecipientIdentityHidden
                )
            }
        }

    fun observeRoomGiftLeaderboard(roomId: String): Flow<List<GiftLeaderboardRow>> =
        featureDao.observeRoomGiftLeaderboardWithPrivacy(roomId).map { list ->
            list.map { row ->
                GiftLeaderboardRow(
                    userId = row.userId,
                    username = row.username,
                    totalCoinsOrDiamonds = row.totalCoinsOrDiamonds,
                    giftCount = row.giftCount,
                    isIdentityHidden = row.isIdentityHidden
                )
            }
        }

    suspend fun requestToSpeak(
        roomId: String,
        userId: String,
        desiredSeatIndex: Int? = null
    ): Result<String> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        val user = featureDao.getUserById(userId) ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val memberState = featureDao.getRoomMemberState(roomId, userId)
        if (memberState?.isKicked == true) {
            throw IllegalStateException("Bu odadan çıkarıldığın için mikrofon isteği gönderemezsin.")
        }
        if (room.isRoomLocked && room.hostId != userId) {
            throw IllegalStateException("Oda şu an kilitli; yeni konuşmacı kabul edilmiyor.")
        }
        if (featureDao.getPendingSpeakerRequestForUser(roomId, userId) != null) {
            throw IllegalStateException("Zaten bekleyen bir konuşmacı isteğin var.")
        }
        val req = SpeakerRequestEntity(
            id = UUID.randomUUID().toString(),
            roomId = roomId,
            userId = userId,
            username = user.username ?: "üye",
            desiredSeatIndex = desiredSeatIndex,
            status = "PENDING",
            createdAtMillis = clock()
        )
        featureDao.insertSpeakerRequest(req)
        featureDao.insertRoomMessage(
            VoiceRoomMessageEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                senderUsername = user.username ?: "üye",
                text = "✋ @${user.username ?: "üye"} mikrofon / konuşmacı olma isteği gönderdi.",
                isGiftSystem = true,
                createdAtMillis = clock()
            )
        )
        "Mikrofon isteğin oda sahibine ve moderatörlere iletildi."
    }

    private suspend fun ensureActorIsHostOrMod(room: VoiceRoomEntity, actorId: String) {
        if (room.hostId == actorId || room.isSimulatedRoom) return
        val actorState = featureDao.getRoomMemberState(room.id, actorId)
        if (actorState?.role != RoomAuthorityRole.MODERATOR.name) {
            throw SecurityException("Bu işlem için oda sahibi veya moderatör yetkisi gereklidir.")
        }
    }

    suspend fun reviewSpeakerRequest(
        roomId: String,
        actorId: String,
        requestId: String,
        approve: Boolean
    ): Result<String> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        ensureActorIsHostOrMod(room, actorId)
        featureDao.recoverStaleSpeakerRequestClaims(clock() - 10 * 60 * 1000L)
        val req = featureDao.getSpeakerRequestById(requestId)
            ?: throw IllegalStateException("Konuşmacı isteği bulunamadı.")
        if (req.roomId != roomId || req.status != "PENDING") {
            throw IllegalStateException("Konuşmacı isteği bu odaya ait değil veya artık beklemede değil.")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"

        if (!approve) {
            val claimed = featureDao.claimPendingSpeakerRequest(requestId, roomId, "REJECTED", clock())
            if (claimed != 1) throw IllegalStateException("Konuşmacı isteği başka bir moderatör tarafından işlendi.")
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "@${req.username} mikrofon isteğini reddetti",
                    createdAtMillis = clock()
                )
            )
            return@runCatching "@${req.username} isteği reddedildi."
        }

        // Claim the pending request atomically so two moderators cannot approve/reject it together.
        val claimed = featureDao.claimPendingSpeakerRequest(requestId, roomId, "PROCESSING", clock())
        if (claimed != 1) throw IllegalStateException("Konuşmacı isteği başka bir moderatör tarafından işlendi.")

        try {
            val seats = featureDao.getRoomSeats(roomId)
            val targetSeat = req.desiredSeatIndex?.let { idx ->
                seats.firstOrNull { it.seatIndex == idx && it.occupantId == null && !it.isLocked }
            } ?: seats.firstOrNull { !it.isHostSeat && it.occupantId == null && !it.isLocked }
                ?: throw IllegalStateException("Uygun boş mikrofon koltuğu kalmadı.")

            // The account ID stays local; only a room-scoped opaque key is sent to moderation APIs.
            if (!room.isSimulatedRoom && apiService != null) {
                val participantKey = resolveRemoteParticipantKey(roomId, req.userId)
                val resp = apiService.promoteSpeaker(
                    roomId = roomId,
                    body = SeatAuthorityActionRequestDto(participantKey = participantKey, seatIndex = targetSeat.seatIndex)
                )
                val result = resp.body()
                if (!resp.isSuccessful || result?.accepted != true || result.seatIndex != targetSeat.seatIndex) {
                    throw IllegalStateException("Sunucu konuşmacı yükseltmesini onaylamadı veya koltuk eşleşmedi (HTTP ${resp.code()}).")
                }
            }

            val applicant = featureDao.getUserById(req.userId)
            val now = clock()
            runInTx {
                val finalized = featureDao.finishSpeakerRequestProcessing(requestId, "APPROVED")
                if (finalized != 1) throw IllegalStateException("Konuşmacı isteği onay durumu değişti.")
                featureDao.upsertRoomSeat(
                    targetSeat.copy(
                        occupantId = req.userId,
                        occupantUsername = req.username,
                        occupantAvatarUri = applicant?.avatarUri,
                        isMuted = false,
                        isVerifiedBiometric = applicant?.biometricVerified ?: false
                    )
                )
                featureDao.upsertRoomMemberState(
                    RoomMemberStateEntity(
                        roomId = roomId,
                        userId = req.userId,
                        username = req.username,
                        role = RoomAuthorityRole.SPEAKER.name,
                        updatedAtMillis = now
                    )
                )
                featureDao.insertRoomAuditLog(
                    RoomAuditLogEntity(
                        id = UUID.randomUUID().toString(),
                        roomId = roomId,
                        actorUsername = actorName,
                        actionSummary = "@${req.username} konuşmacı olarak koltuk #${targetSeat.seatIndex + 1}'e alındı",
                        createdAtMillis = now
                    )
                )
            }
            val syncNote = if (apiService == null && !room.isSimulatedRoom) {
                " (Not: Canlı LiveKit yayın izni için sunucu token senkronizasyonu gerekir)"
            } else ""
            "@${req.username} koltuk #${targetSeat.seatIndex + 1}'e konuşmacı olarak alındı.$syncNote"
        } catch (error: Throwable) {
            // Release the claim after a failed remote or local operation so it can be retried.
            featureDao.finishSpeakerRequestProcessing(requestId, "PENDING")
            throw error
        }
    }

    suspend fun demoteSeatToListener(roomId: String, actorId: String, seatIndex: Int): Result<String> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        ensureActorIsHostOrMod(room, actorId)
        if (seatIndex == 0) throw IllegalStateException("Oda sahibi koltuğu boşaltılamaz.")
        val seat = featureDao.getRoomSeats(roomId).firstOrNull { it.seatIndex == seatIndex }
            ?: throw IllegalStateException("Koltuk bulunamadı.")
        val targetId = seat.occupantId ?: return@runCatching "Koltuk zaten boş."
        val targetName = seat.occupantUsername ?: "üye"

        if (!room.isSimulatedRoom && apiService != null) {
            val participantKey = resolveRemoteParticipantKey(roomId, targetId)
            val resp = apiService.demoteSpeaker(
                roomId = roomId,
                body = SeatAuthorityActionRequestDto(participantKey = participantKey, seatIndex = seatIndex)
            )
            if (!resp.isSuccessful || resp.body()?.accepted != true) {
                throw IllegalStateException("Sunucu dinleyiciye düşürmeyi onaylamadı (HTTP ${resp.code()}).")
            }
        }

        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val now = clock()
        runInTx {
            featureDao.upsertRoomSeat(
                seat.copy(
                    occupantId = null,
                    occupantUsername = null,
                    occupantAvatarUri = null,
                    isMuted = false,
                    isVerifiedBiometric = false
                )
            )
            val existingState = featureDao.getRoomMemberState(roomId, targetId)
            featureDao.upsertRoomMemberState(
                (existingState ?: RoomMemberStateEntity(roomId, targetId, targetName, updatedAtMillis = now)).copy(
                    role = RoomAuthorityRole.LISTENER.name,
                    updatedAtMillis = now
                )
            )
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "@$targetName dinleyici konumuna alındı (koltuk #${seatIndex + 1})",
                    createdAtMillis = now
                )
            )
        }
        "@$targetName dinleyici konumuna alındı."
    }

    suspend fun setRoomMemberRole(
        roomId: String,
        actorId: String,
        targetUserId: String,
        targetUsername: String,
        role: RoomAuthorityRole
    ): Result<String> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        if (room.hostId != actorId && !room.isSimulatedRoom) {
            throw SecurityException("Moderatör atama yetkisi yalnızca oda sahibindedir.")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        val now = clock()
        val existing = featureDao.getRoomMemberState(roomId, targetUserId)
        featureDao.upsertRoomMemberState(
            (existing ?: RoomMemberStateEntity(roomId, targetUserId, targetUsername, updatedAtMillis = now)).copy(
                role = role.name,
                updatedAtMillis = now
            )
        )
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorName,
                actionSummary = "@$targetUsername rolü ${role.labelTr} olarak güncellendi",
                createdAtMillis = now
            )
        )
        "@$targetUsername artık ${role.labelTr}."
    }

    suspend fun kickOrBanMember(
        roomId: String,
        actorId: String,
        targetUserId: String,
        targetUsername: String,
        kickFromRoom: Boolean,
        banFromChat: Boolean
    ): Result<String> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        ensureActorIsHostOrMod(room, actorId)
        if (targetUserId == room.hostId) {
            throw IllegalStateException("Oda sahibi odadan atılamaz.")
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "moderatör"
        val now = clock()
        runInTx {
            if (kickFromRoom) {
                featureDao.getRoomSeats(roomId).filter { it.occupantId == targetUserId }.forEach { seat ->
                    featureDao.upsertRoomSeat(
                        seat.copy(
                            occupantId = null,
                            occupantUsername = null,
                            occupantAvatarUri = null,
                            isMuted = false,
                            isVerifiedBiometric = false
                        )
                    )
                }
            }
            val existing = featureDao.getRoomMemberState(roomId, targetUserId)
            featureDao.upsertRoomMemberState(
                (existing ?: RoomMemberStateEntity(roomId, targetUserId, targetUsername, updatedAtMillis = now)).copy(
                    isBannedFromChat = banFromChat || (existing?.isBannedFromChat == true),
                    isKicked = kickFromRoom || (existing?.isKicked == true),
                    role = if (kickFromRoom) RoomAuthorityRole.LISTENER.name else (existing?.role ?: RoomAuthorityRole.LISTENER.name),
                    updatedAtMillis = now
                )
            )
            val actionLabel = when {
                kickFromRoom && banFromChat -> "odadan atıldı ve sohbeti engellendi"
                kickFromRoom -> "odadan çıkarıldı"
                else -> "sohbetten susturuldu"
            }
            featureDao.insertRoomAuditLog(
                RoomAuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    actorUsername = actorName,
                    actionSummary = "@$targetUsername $actionLabel",
                    createdAtMillis = now
                )
            )
        }
        "@$targetUsername işlemi uygulandı."
    }

    suspend fun toggleRoomLock(roomId: String, actorId: String): Result<Boolean> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        ensureActorIsHostOrMod(room, actorId)
        val nextLocked = !room.isRoomLocked
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        featureDao.upsertVoiceRoom(room.copy(isRoomLocked = nextLocked))
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorName,
                actionSummary = if (nextLocked) "Oda kilitlendi" else "Oda kilidi açıldı",
                createdAtMillis = clock()
            )
        )
        nextLocked
    }

    suspend fun updateRoomRules(roomId: String, actorId: String, rawRules: String): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        ensureActorIsHostOrMod(room, actorId)
        val clean = SafetyModerator.sanitizePlainText(rawRules, 300)
        if (clean.length < 5) throw IllegalArgumentException("Oda kuralları en az 5 karakter olmalıdır.")
        featureDao.upsertVoiceRoom(room.copy(rulesText = clean))
    }

    suspend fun closeVoiceRoom(roomId: String, actorId: String): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId) ?: throw IllegalStateException("Oda bulunamadı.")
        if (room.hostId != actorId && !room.isSimulatedRoom) {
            throw SecurityException("Odayı yalnızca oda sahibi kapatabilir.")
        }
        if (apiService != null) {
            val response = apiService.closeVoiceRoom(roomId)
            if (!response.isSuccessful) {
                throw IllegalStateException("Oda sunucuda kapatılamadı (HTTP ${response.code()}).")
            }
        }
        val actorName = featureDao.getUserById(actorId)?.username ?: "host"
        featureDao.upsertVoiceRoom(room.copy(isActive = false))
        featureDao.insertRoomAuditLog(
            RoomAuditLogEntity(
                id = UUID.randomUUID().toString(),
                roomId = roomId,
                actorUsername = actorName,
                actionSummary = "Oda kapatıldı",
                createdAtMillis = clock()
            )
        )
    }

    fun observeAgencyMembers(agencyId: String): Flow<List<UserProfile>> =
        featureDao.observeUsersInAgency(agencyId).map { list ->
            list.map { u ->
                UserProfile(
                    id = u.id,
                    email = u.email,
                    googleId = u.googleId,
                    username = u.username ?: "",
                    birthDateIso = u.birthDateIso,
                    gender = Gender.fromNameOrDefault(u.gender),
                    country = u.country,
                    city = u.city,
                    bio = u.bio,
                    avatarUri = u.avatarUri,
                    emailVerified = u.emailVerified,
                    phoneVerified = u.phoneVerified,
                    phoneNumberMasked = u.phoneNumberMasked,
                    biometricVerified = u.biometricVerified,
                    voiceVerified = u.voiceVerified,
                    agencyId = u.agencyId,
                    hostStatus = HostStatus.fromNameOrDefault(u.hostStatus),
                    kvkkAcceptedAtMillis = u.kvkkAcceptedAtMillis,
                    status = AccountStatus.fromNameOrDefault(u.status),
                    deletionScheduledAtMillis = u.deletionScheduledAtMillis,
                    interests = emptyList(),
                    createdAtMillis = u.createdAtMillis,
                    lastSeenAtMillis = u.lastSeenAtMillis
                )
            }
        }

    suspend fun fetchAgencyTierPolicy(): List<AgencyTierConfig> {
        val remote = apiService?.let { service ->
            runCatching { service.fetchAgencyTierPolicy() }.getOrNull()?.takeIf { it.isSuccessful }?.body()
        }
        if (!remote.isNullOrEmpty()) {
            return remote.map { dto ->
                AgencyTierConfig(
                    grade = AgencyTierGrade.entries.firstOrNull { it.code == dto.grade } ?: AgencyTierGrade.N,
                    commissionPercent = dto.commissionPercent,
                    minWeeklyDiamonds = dto.minWeeklyDiamonds,
                    isServerConfigured = true
                )
            }
        }
        return AgencyTierGrade.entries.map { grade ->
            AgencyTierConfig(
                grade = grade,
                commissionPercent = null,
                minWeeklyDiamonds = null,
                isServerConfigured = false
            )
        }
    }

    suspend fun fetchWeeklyHostBonusState(userId: String): WeeklyHostBonusState {
        val remote = apiService?.let { service ->
            runCatching { service.fetchWeeklyBonusState() }.getOrNull()?.takeIf { it.isSuccessful }?.body()
        }
        if (remote != null) {
            return WeeklyHostBonusState(
                periodId = remote.periodId,
                periodLabel = remote.periodLabel,
                isServerConfigured = true,
                serverNoticeTr = "Haftalık yayıncı bonus programı sunucudan aktif.",
                currentWeekDiamonds = remote.currentWeekDiamonds,
                maxBonusPercent = remote.maxBonusPercent,
                expectedThresholdsCount = remote.thresholds.size,
                thresholds = remote.thresholds.map { t ->
                    WeeklyBonusThresholdConfig(
                        stepIndex = t.stepIndex,
                        requiredDiamonds = t.requiredDiamonds,
                        rewardDiamondsOrPercent = t.rewardLabel,
                        isReached = t.isReached
                    )
                },
                claimableBonusDiamonds = remote.claimableBonusDiamonds
            )
        }
        val walletDiamonds = featureDao.getWallet(userId)?.diamondBalance ?: 0L
        return WeeklyHostBonusState(
            periodId = null,
            periodLabel = "Aktif Haftalık Dönem",
            isServerConfigured = false,
            serverNoticeTr = "18 Elmas eşiği ve %80'e varan haftalık yayıncı bonus ödeme tablosu sunucu politikasına (KARSIMA_API_BASE_URL) bağlıdır; istemcide tahmin/uydurma eşik tanımlanmaz.",
            currentWeekDiamonds = walletDiamonds,
            maxBonusPercent = 80,
            expectedThresholdsCount = 18,
            thresholds = emptyList(),
            claimableBonusDiamonds = 0L
        )
    }

    suspend fun claimWeeklyHostBonus(
        userId: String,
        periodId: String?,
        claimNonce: String = UUID.randomUUID().toString()
    ): Result<String> = runCatching {
        val nonceKey = "weekly_bonus:${periodId ?: "current"}:$claimNonce"
        if (featureDao.getClaimedNonce(nonceKey) != null) {
            throw IllegalStateException("Bu haftalık bonus talebi zaten işlendi.")
        }
        val service = apiService ?: throw BackendUnavailableException(
            "Haftalık bonus ödemesi (18 eşik / %80 kuralı) yalnızca sunucu (KARSIMA_API_BASE_URL) doğrulamasıyla talep edilebilir."
        )
        val resp = service.claimWeeklyBonus(
            idempotencyKey = claimNonce,
            body = ClaimNonceRequestDto(claimNonce = claimNonce)
        )
        val body = resp.body()
        if (!resp.isSuccessful || body == null) {
            throw IllegalStateException("Haftalık bonus talebi sunucuda onaylanamadı (HTTP ${resp.code()}).")
        }
        featureDao.insertClaimedNonce(
            ClaimedNonceEntity(nonceKey = nonceKey, userId = userId, purpose = "WEEKLY_BONUS", createdAtMillis = clock())
        )
        featureDao.insertTransaction(
            TransactionEntity(
                id = body.id,
                userId = userId,
                type = body.type,
                amount = body.amount,
                description = body.description,
                status = body.status,
                referenceCode = body.referenceCode,
                createdAtMillis = body.createdAtMillis
            )
        )
        "Haftalık yayıncı bonusu hesabına tanımlandı: +${body.amount} Elmas."
    }

    // --- Sunucu kaynaklı ajans komisyonu ve Coin Bank raporları ---
    suspend fun fetchAgencyCommissions(agencyId: String, periodKey: String? = null): Result<AgencyCommissionListDto> = runCatching {
        require(agencyId.isNotBlank()) { "Ajans kimliği bulunamadı." }
        val service = apiService ?: throw BackendUnavailableException("Ajans komisyonları için sunucu bağlantısı gerekli.")
        val response = service.fetchAgencyCommissions(agencyId, periodKey)
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Komisyon raporu alınamadı (HTTP ${response.code()}).")
        }
        response.body()!!
    }

    suspend fun fetchAgencyCoinBankMovements(agencyId: String, limit: Int = 30): Result<CoinBankMovementsResponseDto> = runCatching {
        require(agencyId.isNotBlank()) { "Ajans kimliği bulunamadı." }
        val service = apiService ?: throw BackendUnavailableException("Coin Bank hareketleri için sunucu bağlantısı gerekli.")
        val response = service.fetchAgencyCoinBankMovements(agencyId, limit.coerceIn(1, 100))
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Coin Bank hareketleri alınamadı (HTTP ${response.code()}).")
        }
        response.body()!!
    }


    suspend fun fetchAgencyMonthlyIncentives(agencyId: String): Result<com.example.data.remote.AgencyIncentiveSnapshotDto> = runCatching {
        require(agencyId.isNotBlank()) { "Ajans seçilmedi." }
        val service = apiService ?: throw BackendUnavailableException("Ajans teşvik bilgisi için sunucu bağlantısı gerekli.")
        val response = service.fetchAgencyMonthlyIncentives(agencyId)
        if (!response.isSuccessful || response.body() == null) {
            val message = when (response.code()) {
                403 -> "Ajans teşvik bilgisine erişim yetkin yok."
                404 -> "Ajans bulunamadı."
                else -> "Ajans teşvik bilgisi alınamadı (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body()!!
    }

    suspend fun fetchPublisherQuota(): Result<PublisherQuotaSnapshotDto> = runCatching {
        val service = apiService ?: throw BackendUnavailableException("Yayıncı kota bilgisi için sunucu bağlantısı gerekli.")
        val response = service.fetchPublisherQuota()
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Yayıncı kota bilgisi alınamadı (HTTP ${response.code()}).")
        }
        response.body()!!
    }

    suspend fun claimPublisherQuota(planId: String): Result<PublisherQuotaClaimResponseDto> = runCatching {
        require(planId.isNotBlank()) { "Kota planı seçilmedi." }
        val service = apiService ?: throw BackendUnavailableException("Kota ödülü yalnızca sunucu üzerinden talep edilebilir.")
        val response = service.claimPublisherQuota(planId)
        if (!response.isSuccessful || response.body() == null) {
            val message = when (response.code()) {
                403 -> "Aktif yayıncı ajans üyeliği gerekli."
                404 -> "Kota planı bulunamadı veya artık aktif değil."
                409 -> "Kota şartları henüz tamamlanmadı veya ödül daha önce alındı."
                else -> "Kota ödülü talep edilemedi (HTTP ${response.code()})."
            }
            throw IllegalStateException(message)
        }
        response.body()!!
    }

    suspend fun fetchPublisherQuotaHistory(page: Int = 1): Result<PublisherQuotaHistoryResponseDto> = runCatching {
        val service = apiService ?: throw BackendUnavailableException("Ödül geçmişi için sunucu bağlantısı gerekli.")
        val response = service.fetchPublisherQuotaHistory(page.coerceAtLeast(1), 20)
        if (!response.isSuccessful || response.body() == null) {
            throw IllegalStateException("Yayıncı ödül geçmişi alınamadı (HTTP ${response.code()}).")
        }
        response.body()!!
    }

}
