package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AgencyEntity
import com.example.data.local.BiometricProfileEntity
import com.example.data.local.DiamondPayoutEntity
import com.example.data.local.FeatureDao
import com.example.data.local.HostApplicationEntity
import com.example.data.local.KarsimaDatabase
import com.example.data.local.NotificationEntity
import com.example.data.local.RoomAuditLogEntity
import com.example.data.local.RoomFollowEntity
import com.example.data.local.RoomPkEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VoiceRoomEntity
import com.example.data.local.VoiceRoomMessageEntity
import com.example.data.local.VoiceRoomSeatEntity
import com.example.data.local.WalletEntity
import com.example.domain.model.AgencySummary
import com.example.domain.model.BiometricVerificationStatus
import com.example.domain.model.CoinCatalog
import com.example.domain.model.DiamondPayoutRequest
import com.example.domain.model.GiftType
import com.example.domain.model.HostApplicationItem
import com.example.domain.model.HostSpecialty
import com.example.domain.model.HostStatus
import com.example.domain.model.PkBattleMode
import com.example.domain.model.PkDurationOption
import com.example.domain.model.RoomAuditLogItem
import com.example.domain.model.RoomPkState
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.VoiceRoomCategory
import com.example.domain.model.VoiceRoomMessage
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import com.example.safety.SafetyModerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class VoiceAgencyRepository(
    private val featureDao: FeatureDao,
    private val database: KarsimaDatabase? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun ensureVoiceAndAgencySeeded() {
        val now = clock()
        val seedAgencies = listOf(
            AgencyEntity(
                id = "agency_yildiz",
                name = "Joyo Yıldız Ajans",
                inviteCode = "YILDIZ10",
                ownerId = "demo_peer_elif",
                city = "İstanbul",
                description = "Somatch ve Xena tarzı sesli sohbet odaları ve akşam yayınları için resmi yayıncı ajansı.",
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
        featureDao.upsertBiometricProfile(updated)
        featureDao.getUserById(userId)?.let { user ->
            featureDao.updateUser(user.copy(voiceVerified = true))
        }
        saveBiometricAndSyncUser(updated)
    }

    suspend fun recordLivenessSelfie(userId: String, selfieUriOrToken: String) {
        val current = featureDao.getBiometricProfile(userId) ?: BiometricProfileEntity(userId = userId)
        val updated = current.copy(livenessSelfieUri = selfieUriOrToken)
        saveBiometricAndSyncUser(updated)
    }

    private suspend fun saveBiometricAndSyncUser(profile: BiometricProfileEntity) {
        val fullyVerified = profile.deviceBiometricPassed &&
            !profile.voiceprintHash.isNullOrBlank() &&
            !profile.livenessSelfieUri.isNullOrBlank()
        val finalProfile = if (fullyVerified && profile.verifiedAtMillis == null) {
            profile.copy(verifiedAtMillis = clock())
        } else {
            profile
        }
        featureDao.upsertBiometricProfile(finalProfile)
        featureDao.getUserById(profile.userId)?.let { user ->
            featureDao.updateUser(
                user.copy(
                    biometricVerified = fullyVerified,
                    voiceVerified = !finalProfile.voiceprintHash.isNullOrBlank()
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
        biometricConfirmed: Boolean
    ): Result<DiamondPayoutRequest> = runCatching {
        if (!biometricConfirmed) {
            throw SecurityException("Ödeme talebi için biyometrik onay gereklidir.")
        }
        val user = featureDao.getUserById(userId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        if (!user.biometricVerified) {
            throw IllegalStateException("Ödeme talebi için Biyometrik Doğrulama zorunludur.")
        }
        val wallet = featureDao.getWallet(userId)
            ?: throw IllegalStateException("Cüzdan bulunamadı.")
        if (diamondsAmount < CoinCatalog.MIN_DIAMOND_PAYOUT) {
            throw IllegalArgumentException("Minimum çekim tutarı ${CoinCatalog.MIN_DIAMOND_PAYOUT} Elmastır.")
        }
        if (wallet.diamondBalance < diamondsAmount) {
            throw IllegalStateException("Yetersiz Elmas bakiyesi.")
        }
        val cleanIban = ibanOrAccount.trim().replace(" ", "")
        if (cleanIban.length < 8) {
            throw IllegalArgumentException("Geçerli bir IBAN veya ödeme hesabı girin.")
        }
        val masked = cleanIban.take(4) + "****" + cleanIban.takeLast(4)

        val agency = user.agencyId?.let { featureDao.getAgencyById(it) }
        val commissionPercent = agency?.commissionPercent ?: 0
        val agencyShare = (diamondsAmount * commissionPercent) / 100L
        val netDiamonds = diamondsAmount - agencyShare
        val now = clock()

        featureDao.upsertWallet(
            wallet.copy(
                diamondBalance = wallet.diamondBalance - diamondsAmount,
                updatedAtMillis = now
            )
        )
        featureDao.insertTransaction(
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                type = "DIAMOND_PAYOUT",
                amount = -diamondsAmount,
                description = "Elmas ödeme talebi (Net $netDiamonds Elmas, Ajans payı $agencyShare)",
                createdAtMillis = now
            )
        )
        val payout = DiamondPayoutEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            agencyId = agency?.id,
            grossDiamonds = diamondsAmount,
            agencyCommissionDiamonds = agencyShare,
            netDiamonds = netDiamonds,
            ibanMasked = masked,
            status = "PENDING_REVIEW",
            createdAtMillis = now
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

    // --- Xena / Somatch Tarzı Sesli Odalar, Dinamik Koltuklar & PK ---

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
                    isActive = room.isActive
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

    suspend fun verifyRoomEntry(roomId: String, enteredPin: String?): Result<Unit> = runCatching {
        val room = featureDao.getVoiceRoomById(roomId)
            ?: throw IllegalStateException("Sesli oda bulunamadı.")
        val requiredPin = room.passwordPin
        if (!requiredPin.isNullOrBlank() && requiredPin != enteredPin?.trim()) {
            throw IllegalArgumentException("Oda şifresi hatalı.")
        }
    }

    fun observeRoomSeats(roomId: String): Flow<List<VoiceRoomSeat>> =
        featureDao.observeRoomSeats(roomId).map { list ->
            list.map {
                VoiceRoomSeat(
                    seatIndex = it.seatIndex,
                    occupantId = it.occupantId,
                    occupantUsername = it.occupantUsername,
                    occupantAvatarUri = it.occupantAvatarUri,
                    isHostSeat = it.isHostSeat,
                    isMuted = it.isMuted,
                    isLocked = it.isLocked,
                    isVerifiedBiometric = it.isVerifiedBiometric
                )
            }
        }

    fun observeRoomMessages(roomId: String): Flow<List<VoiceRoomMessage>> =
        featureDao.observeRoomMessages(roomId).map { list ->
            list.map {
                VoiceRoomMessage(
                    id = it.id,
                    roomId = it.roomId,
                    senderUsername = it.senderUsername,
                    text = it.text,
                    isGiftSystem = it.isGiftSystem,
                    createdAtMillis = it.createdAtMillis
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
        val user = featureDao.getUserById(userId)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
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

    suspend fun toggleSeatMute(roomId: String, seatIndex: Int, actorId: String) {
        val room = featureDao.getVoiceRoomById(roomId) ?: return
        val seat = featureDao.getRoomSeats(roomId).firstOrNull { it.seatIndex == seatIndex } ?: return
        if (seat.occupantId == actorId || room.hostId == actorId) {
            featureDao.upsertRoomSeat(seat.copy(isMuted = !seat.isMuted))
        }
    }

    suspend fun toggleSeatLock(roomId: String, seatIndex: Int, actorId: String) {
        val room = featureDao.getVoiceRoomById(roomId) ?: return
        if (room.hostId != actorId || seatIndex == 0) return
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

    suspend fun sendRoomMessage(roomId: String, senderUsername: String, rawText: String): Result<Unit> = runCatching {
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
        gift: GiftType
    ): Result<Long> = runCatching {
        runInTx {
            val senderWallet = featureDao.getWallet(senderId)
                ?: WalletEntity(userId = senderId, coinBalance = 100L, updatedAtMillis = clock()).also {
                    featureDao.upsertWallet(it)
                }
            if (senderWallet.coinBalance < gift.coinCost) {
                throw IllegalStateException("Yetersiz jeton bakiyesi. ${gift.coinCost} jeton gerekli.")
            }
            val recipientWallet = featureDao.getWallet(recipientId)
                ?: WalletEntity(userId = recipientId, coinBalance = 100L, updatedAtMillis = clock()).also {
                    featureDao.upsertWallet(it)
                }
            val now = clock()
            val updatedSenderCoins = senderWallet.coinBalance - gift.coinCost
            val updatedRecipientDiamonds = recipientWallet.diamondBalance + gift.diamondReward

            featureDao.upsertWallet(senderWallet.copy(coinBalance = updatedSenderCoins, updatedAtMillis = now))
            featureDao.upsertWallet(
                recipientWallet.copy(
                    diamondBalance = updatedRecipientDiamonds,
                    updatedAtMillis = now
                )
            )
            featureDao.getUserById(recipientId)?.agencyId?.let { agencyId ->
                featureDao.getAgencyById(agencyId)?.let { agency ->
                    featureDao.upsertAgency(
                        agency.copy(totalDiamondsEarned = agency.totalDiamondsEarned + gift.diamondReward)
                    )
                }
            }

            // Aktif PK varsa hedef koltuğa göre takım puanını artır
            featureDao.getRoomPk(roomId)?.let { pk ->
                if (pk.isActive) {
                    val seats = featureDao.getRoomSeats(roomId)
                    val targetSeat = seats.firstOrNull { it.occupantId == recipientId }
                    val addToRed = targetSeat == null || (targetSeat.seatIndex % 2 == 0)
                    featureDao.upsertRoomPk(
                        pk.copy(
                            redScore = if (addToRed) pk.redScore + gift.coinCost else pk.redScore,
                            blueScore = if (!addToRed) pk.blueScore + gift.coinCost else pk.blueScore
                        )
                    )
                }
            }

            featureDao.insertTransaction(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    userId = senderId,
                    peerId = recipientId,
                    type = "ROOM_GIFT_SENT",
                    amount = -gift.coinCost,
                    description = "Odada @$recipientUsername yayıncısına ${gift.emoji} ${gift.labelTr}",
                    createdAtMillis = now
                )
            )
            featureDao.insertTransaction(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    userId = recipientId,
                    peerId = senderId,
                    type = "ROOM_GIFT_DIAMONDS",
                    amount = gift.diamondReward,
                    description = "Odada @$senderUsername hediyesinden +${gift.diamondReward} Elmas",
                    createdAtMillis = now
                )
            )
            featureDao.insertRoomMessage(
                VoiceRoomMessageEntity(
                    id = UUID.randomUUID().toString(),
                    roomId = roomId,
                    senderUsername = senderUsername,
                    text = "@$senderUsername, @$recipientUsername için ${gift.emoji} ${gift.labelTr} gönderdi! (+${gift.diamondReward} Elmas)",
                    isGiftSystem = true,
                    createdAtMillis = now
                )
            )
            updatedSenderCoins
        }
    }
}
