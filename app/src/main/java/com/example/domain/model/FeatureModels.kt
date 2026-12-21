package com.example.domain.model

enum class CallMode(val labelTr: String) {
    AUDIO("Sesli");

    companion object {
        fun fromNameOrDefault(raw: String?): CallMode = AUDIO
    }
}

enum class VoiceVibe(val labelTr: String, val subtitleTr: String) {
    SERBEST("Serbest Sohbet", "Kafede yan masadaki samimi sohbet"),
    MUZIK("Müzik & Akustik", "Şarkı önerileri ve akustik muhabbet"),
    DIL("Dil & Gurbet", "Farklı şehirlerden pratik ve kültür"),
    DERIN("Gece Muhabbeti", "Sakin tempolu derin sohbetler")
}

object VoiceIcebreakerCatalog {
    val prompts: List<String> = listOf(
        "Bugün seni en çok gülümseten küçük şey neydi?",
        "Sabah ilk iş kahve mi, çay mı içersin?",
        "Hayatında bir kez mutlaka gitmek istediğin şehir hangisi?",
        "Tek bir şarkıyı ömür boyu dinleyecek olsan hangisini seçerdin?",
        "Çocukken en sevdiğin oyun veya mahalle anısı neydi?"
    )
}

enum class GenderFilter(val labelTr: String) {
    ALL("Hepsi"),
    WOMAN("Kadın"),
    MAN("Erkek");

    fun matches(gender: Gender): Boolean = when (this) {
        ALL -> true
        WOMAN -> gender == Gender.WOMAN
        MAN -> gender == Gender.MAN
    }
}

data class MatchFilter(
    val mode: CallMode = CallMode.AUDIO,
    val vibe: VoiceVibe = VoiceVibe.SERBEST,
    val genderFilter: GenderFilter = GenderFilter.ALL,
    val country: String = "Hepsi",
    val city: String = "Hepsi",
    val minAge: Int = 18,
    val maxAge: Int = 45
)

enum class FilterRelaxLevel(val noticeTr: String?) {
    NONE(null),
    CITY_RELAXED("Şu an yakınında az kişi var. Şehir filtresi genişletildi."),
    COUNTRY_RELAXED("Daha hızlı sesli eşleşme için ülke filtresi de genişletildi.")
}

enum class ReportReason(val labelTr: String, val isHighPriority: Boolean = false) {
    INAPPROPRIATE_AUDIO("Uygunsuz ses veya davranış"),
    HARASSMENT("Taciz veya hakaret"),
    SPAM("Spam veya reklam"),
    UNDERAGE_SUSPICION("Reşit olmayan şüphesi", isHighPriority = true),
    SCAM("Dolandırıcılık"),
    OTHER("Diğer")
}

enum class ReportStatus(val labelTr: String) {
    OPEN("Açık"),
    REVIEWED("İncelendi"),
    DISMISSED("Reddedildi")
}

enum class ModerationActionType(val labelTr: String) {
    WARNING("Uyarı"),
    BAN_24H("24 saat askı"),
    BAN_7D("7 gün askı"),
    BAN_PERMANENT("Kalıcı ban"),
    DISMISS("Şikayeti kapat")
}

enum class ConnectionQuality(val labelTr: String, val bitrateLabel: String) {
    EXCELLENT("Mükemmel Ses", "48 kbps HD"),
    GOOD("İyi Bağlantı", "32 kbps"),
    WEAK("Zayıf bağlantı (düşük bant ses)", "16 kbps"),
    RECONNECTING("Yeniden bağlanılıyor…", "—")
}

enum class AudioOutputRoute(val labelTr: String) {
    SPEAKER("Hoparlör"),
    EARPIECE("Kulaklık / Ahize"),
    BLUETOOTH("Bluetooth Kulaklık")
}

data class PeerCandidate(
    val profile: UserProfile,
    val filter: MatchFilter,
    val mode: CallMode = CallMode.AUDIO,
    val reportCountLast24h: Int = 0,
    val totalReports: Int = 0,
    val isOnline: Boolean = true,
    val hideOnlineStatus: Boolean = false,
    val isVip: Boolean = false,
    val isSimulatedLocalPeer: Boolean = false
)

data class ActiveCallSession(
    val sessionId: String,
    val peer: UserProfile,
    val peerIsVip: Boolean,
    val peerIsSimulated: Boolean,
    val mode: CallMode = CallMode.AUDIO,
    val vibe: VoiceVibe = VoiceVibe.SERBEST,
    val icebreakerPrompt: String = VoiceIcebreakerCatalog.prompts.first(),
    val isInitiator: Boolean,
    val startedAtMillis: Long,
    val iceServersSummary: List<String> = emptyList()
)

data class InCallMessage(
    val id: String,
    val senderId: String,
    val senderLabel: String,
    val text: String,
    val sentAtMillis: Long
)

// --- JOYO Sesli Odalar ---

enum class VoiceRoomCategory(val labelTr: String) {
    SOHBET("Sohbet"),
    MUZIK("Müzik"),
    TANISMA("Sesli Tanışma"),
    OYUN("Oyun & Muhabbet"),
    GURBET("Gurbet & Dil");

    companion object {
        fun fromNameOrDefault(raw: String?): VoiceRoomCategory =
            entries.firstOrNull { it.name == raw } ?: SOHBET
    }
}

data class VoiceRoomSeat(
    val seatIndex: Int,
    val occupantId: String?,
    val occupantUsername: String?,
    val occupantAvatarUri: String?,
    val isHostSeat: Boolean,
    val isMuted: Boolean,
    val isLocked: Boolean,
    val isVerifiedBiometric: Boolean = false,
    val isIdentityHidden: Boolean = false
)

data class VoiceRoomSummary(
    val id: String,
    val title: String,
    val topic: String,
    val category: VoiceRoomCategory,
    val hostId: String,
    val hostUsername: String,
    val agencyName: String?,
    val roomLevel: Int = 1,
    val seatCapacity: Int = 8,
    val isPasswordLocked: Boolean = false,
    val listenerCount: Int,
    val occupiedSeatsCount: Int,
    val isSimulatedRoom: Boolean,
    val isActive: Boolean,
    val rulesText: String = "Saygılı iletişim, taciz/hakaret yasağı ve +18 topluluk kuralları geçerlidir.",
    val isRoomLocked: Boolean = false
)

data class VoiceRoomMessage(
    val id: String,
    val roomId: String,
    val senderUsername: String,
    val text: String,
    val isGiftSystem: Boolean,
    val createdAtMillis: Long,
    val isIdentityHidden: Boolean = false
)

// --- Biyometrik Doğrulama & Ajans Ekonomisi ---

data class BiometricVerificationStatus(
    val hardwareAvailable: Boolean,
    val hardwareStatusLabelTr: String,
    val deviceBiometricPassed: Boolean,
    val voiceprintCaptured: Boolean,
    val livenessSelfieCaptured: Boolean,
    val voiceprintDigestShort: String?,
    val verifiedAtMillis: Long?
) {
    // Local captures are not identity/liveness verification; server approval is required.
    val isFullyVerified: Boolean
        get() = false
}

data class AgencySummary(
    val id: String,
    val name: String,
    val inviteCode: String,
    val ownerId: String,
    val ownerUsername: String,
    val city: String,
    val description: String,
    val commissionPercent: Int,
    val activeHostsCount: Int,
    val totalDiamondsEarned: Long,
    val isVerifiedAgency: Boolean
)

enum class HostSpecialty(val labelTr: String) {
    SOHBET_HOSTU("Sesli Sohbet Yayıncısı"),
    MUZIK_AKUSTIK("Müzik & Akustik Oda Hostu"),
    DIL_KULTUR("Dil Pratiği & Kültür Moderatörü"),
    OYUN_YARISMA("Oyun & Bilgi Yarışması Hostu");

    companion object {
        fun fromNameOrDefault(raw: String?): HostSpecialty =
            entries.firstOrNull { it.name == raw } ?: SOHBET_HOSTU
    }
}

data class HostApplicationItem(
    val id: String,
    val userId: String,
    val username: String,
    val agencyId: String,
    val agencyName: String,
    val specialty: HostSpecialty,
    val pitch: String,
    val biometricVerifiedAtApply: Boolean,
    val status: HostStatus,
    val reviewerNote: String?,
    val createdAtMillis: Long
)

data class DiamondPayoutRequest(
    val id: String,
    val userId: String,
    val agencyId: String?,
    val grossDiamonds: Long,
    val agencyCommissionDiamonds: Long,
    val netDiamonds: Long,
    val ibanMasked: String,
    val status: String,
    val createdAtMillis: Long
)

// --- Moderasyon & Sosyal & Cüzdan ---

data class ReportItem(
    val id: String,
    val reporterId: String,
    val reporterUsername: String,
    val targetId: String,
    val targetUsername: String,
    val reason: ReportReason,
    val note: String,
    val sessionId: String?,
    val status: ReportStatus,
    val isCriticalPriority: Boolean,
    val reviewedBy: String?,
    val createdAtMillis: Long
)

data class ModerationAuditEntry(
    val id: String,
    val adminId: String,
    val userId: String,
    val targetUsername: String,
    val action: ModerationActionType,
    val reason: String,
    val expiresAtMillis: Long?,
    val createdAtMillis: Long
)

data class ModerationStats(
    val totalUsers: Int,
    val activeUsers: Int,
    val suspendedOrBannedUsers: Int,
    val openReports: Int,
    val criticalUnderageReports: Int,
    val totalCallSessions: Int,
    val avgMatchWaitSeconds: Double,
    val reportPerCallRatio: Double
)

enum class FriendshipStatus {
    PENDING_INCOMING,
    PENDING_OUTGOING,
    ACCEPTED
}

data class FriendItem(
    val friendshipId: String,
    val peer: UserProfile,
    val status: FriendshipStatus,
    val isOnlineVisible: Boolean,
    val lastMessagePreview: String? = null,
    val unreadCount: Int = 0
)

data class DirectMessage(
    val id: String,
    val fromId: String,
    val toId: String,
    val body: String,
    val readAtMillis: Long?,
    val createdAtMillis: Long
)

data class NotificationItem(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAtMillis: Long
)

enum class GiftType(
    val labelTr: String,
    val coinCost: Long,
    val diamondReward: Long,
    val emoji: String
) {
    COFFEE("Kahve ikramı", 15L, 12L, "☕"),
    MICROPHONE("Altın Mikrofon", 40L, 32L, "🎙️"),
    SPARK("Sohbet kıvılcımı", 60L, 48L, "✨"),
    CROWN("Oda Tacı", 150L, 120L, "👑"),
    GALAXY_JET("Galaksi Jeti", 350L, 280L, "🚀"),
    DIAMOND_HEART("Elmas Kalp", 500L, 400L, "💎")
}

data class CoinPackage(
    val id: String,
    val title: String,
    val coins: Long,
    val priceDisplayTr: String
)

object CoinCatalog {
    val packages: List<CoinPackage> = listOf(
        CoinPackage("pack_100", "100 Jeton", 100L, "39,99 TL"),
        CoinPackage("pack_300", "300 Jeton", 300L, "99,99 TL"),
        CoinPackage("pack_750", "750 Jeton", 750L, "229,99 TL")
    )
    const val VIP_MONTHLY_COST_COINS = 250L
    const val MIN_DIAMOND_PAYOUT = 100L
}

data class WalletSummary(
    val userId: String,
    val coinBalance: Long,
    val diamondBalance: Long,
    val isVip: Boolean,
    val vipExpiresAtMillis: Long?
)

data class WalletTransaction(
    val id: String,
    val type: String,
    val amount: Long,
    val description: String,
    val createdAtMillis: Long,
    val status: String = "COMPLETED",
    val referenceCode: String? = null
)

data class UserSettingsPreferences(
    val defaultFilter: MatchFilter = MatchFilter(),
    val hideOnlineStatus: Boolean = false,
    val notificationsFriendRequests: Boolean = true,
    val notificationsMessages: Boolean = true,
    val notificationsFriendOnline: Boolean = false,
    val blockScreenshotsInCall: Boolean = true,
    val autoSafetyModerationEnabled: Boolean = true,
    val biometricAppLockEnabled: Boolean = false,
    val voiceNoiseSuppressionEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val languageCode: String = "tr",
    val soundEffectsEnabled: Boolean = true,
    val anonymousEverywhere: Boolean = false,
    val anonymousLeaderboard: Boolean = false,
    val invisibleRoomEntry: Boolean = false,
    val hideWinnerNotifications: Boolean = false,
    val protectProfile: Boolean = false,
    val hideAge: Boolean = false,
    val messageCloudSyncEnabled: Boolean = true,
    val hideCharmLevel: Boolean = false,
    val hidePublisherBadge: Boolean = false,
    val hideProfileViewHistory: Boolean = false,
    val disableGreeting: Boolean = false
)
