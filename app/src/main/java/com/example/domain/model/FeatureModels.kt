package com.example.domain.model

enum class CallMode(val labelTr: String) {
    VIDEO("Görüntülü"),
    AUDIO("Sesli");

    companion object {
        fun fromNameOrDefault(raw: String?): CallMode =
            entries.firstOrNull { it.name == raw } ?: VIDEO
    }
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
    val mode: CallMode = CallMode.VIDEO,
    val genderFilter: GenderFilter = GenderFilter.ALL,
    val country: String = "Hepsi",
    val city: String = "Hepsi",
    val minAge: Int = 18,
    val maxAge: Int = 45
)

enum class FilterRelaxLevel(val noticeTr: String?) {
    NONE(null),
    CITY_RELAXED("Şu an yakınında az kişi var. Şehir filtresi genişletildi."),
    COUNTRY_RELAXED("Daha hızlı eşleşme için ülke filtresi de genişletildi.")
}

enum class ReportReason(val labelTr: String, val isHighPriority: Boolean = false) {
    INAPPROPRIATE_VIDEO("Uygunsuz görüntü"),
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

enum class ConnectionQuality(val labelTr: String, val resolutionLabel: String) {
    EXCELLENT("Mükemmel", "720p"),
    GOOD("İyi", "480p"),
    WEAK("Zayıf bağlantı (çözünürlük düşürüldü)", "240p"),
    RECONNECTING("Yeniden bağlanılıyor…", "—")
}

enum class AudioOutputRoute(val labelTr: String) {
    SPEAKER("Hoparlör"),
    EARPIECE("Kulaklık / Ahize")
}

data class PeerCandidate(
    val profile: UserProfile,
    val filter: MatchFilter,
    val mode: CallMode,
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
    val mode: CallMode,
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
    val emoji: String
) {
    COFFEE("Kahve ikramı", 15L, "☕"),
    CROISSANT("Kruvasan", 30L, "🥐"),
    SPARK("Sohbet kıvılcımı", 50L, "✨"),
    VINYL("Plak", 120L, "🎵")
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
}

data class WalletSummary(
    val userId: String,
    val coinBalance: Long,
    val isVip: Boolean,
    val vipExpiresAtMillis: Long?
)

data class WalletTransaction(
    val id: String,
    val type: String,
    val amount: Long,
    val description: String,
    val createdAtMillis: Long
)

data class UserSettingsPreferences(
    val defaultFilter: MatchFilter = MatchFilter(),
    val hideOnlineStatus: Boolean = false,
    val notificationsFriendRequests: Boolean = true,
    val notificationsMessages: Boolean = true,
    val notificationsFriendOnline: Boolean = false,
    val blockScreenshotsInCall: Boolean = true,
    val autoSafetyModerationEnabled: Boolean = true
)
