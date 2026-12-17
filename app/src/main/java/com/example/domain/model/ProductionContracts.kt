package com.example.domain.model

enum class AppThemeMode(val labelTr: String) {
    SYSTEM("Sistem"),
    LIGHT("Açık"),
    DARK("Koyu");

    companion object {
        fun fromNameOrDefault(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val nativeLabel: String) {
    TR("tr", "Türkçe"),
    EN("en", "English"),
    DE("de", "Deutsch"),
    IT("it", "Italiano"),
    RU("ru", "Русский"),
    HI("hi", "हिन्दी"),
    AZ("az", "Azərbaycanca");

    companion object {
        fun fromCodeOrDefault(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TR
    }
}

enum class TransactionStatus(val labelTr: String) {
    PENDING("Beklemede"),
    COMPLETED("Tamamlandı"),
    REJECTED("Reddedildi"),
    REVERSED("İade / İptal");

    companion object {
        fun fromNameOrDefault(raw: String?): TransactionStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class TransactionCategory(val labelTr: String) {
    ALL("Tümü"),
    RECHARGE("Yükleme"),
    GIFT_INCOME("Hediye Geliri"),
    GIFT_EXPENSE("Hediye Harcaması"),
    WEEKLY_BONUS("Haftalık Bonus"),
    VIP("JOYO PLUS & Üyelik"),
    WITHDRAWAL("Çekim"),
    OTHER("Diğer");

    companion object {
        fun fromTxType(type: String): TransactionCategory = when {
            type.contains("PACK", ignoreCase = true) || type.contains("RECHARGE", ignoreCase = true) -> RECHARGE
            type.contains("RECEIVED", ignoreCase = true) || type.contains("DIAMONDS", ignoreCase = true) -> GIFT_INCOME
            type.contains("GIFT_SENT", ignoreCase = true) -> GIFT_EXPENSE
            type.contains("WEEKLY_BONUS", ignoreCase = true) -> WEEKLY_BONUS
            type.contains("VIP", ignoreCase = true) -> VIP
            type.contains("PAYOUT", ignoreCase = true) || type.contains("WITHDRAW", ignoreCase = true) -> WITHDRAWAL
            else -> OTHER
        }
    }
}

enum class GiftCategory(val labelTr: String) {
    ALL("Tümü"),
    CLASSIC("Klasik"),
    LUXURY("Lüks"),
    LUCKY("Şanslı"),
    VIP("JOYO PLUS Özel")
}

data class ExtendedGiftSpec(
    val giftType: GiftType,
    val category: GiftCategory,
    val descriptionTr: String,
    val animationStyleTr: String,
    val minVipLevel: Int = 0
)

object ExtendedGiftCatalog {
    val specs: List<ExtendedGiftSpec> = listOf(
        ExtendedGiftSpec(
            giftType = GiftType.COFFEE,
            category = GiftCategory.CLASSIC,
            descriptionTr = "Sıcak bir sohbet başlangıcı için sade kahve ikramı.",
            animationStyleTr = "Buhar & Fincan Efekti"
        ),
        ExtendedGiftSpec(
            giftType = GiftType.MICROPHONE,
            category = GiftCategory.LUCKY,
            descriptionTr = "Yayıncıyı destekleyen altın mikrofon hediyesi.",
            animationStyleTr = "Altın Dalga Parıltısı"
        ),
        ExtendedGiftSpec(
            giftType = GiftType.SPARK,
            category = GiftCategory.CLASSIC,
            descriptionTr = "Oda sohbetine enerji katan kıvılcım yağmuru.",
            animationStyleTr = "Kıvılcım Yağmuru"
        ),
        ExtendedGiftSpec(
            giftType = GiftType.CROWN,
            category = GiftCategory.LUXURY,
            descriptionTr = "Oda lideri veya favori konuşmacı için görkemli taç.",
            animationStyleTr = "Kraliyet Taç Efekti"
        ),
        ExtendedGiftSpec(
            giftType = GiftType.GALAXY_JET,
            category = GiftCategory.VIP,
            descriptionTr = "JOYO PLUS üyeleri ve büyük oda etkinlikleri için özel jet geçişi.",
            animationStyleTr = "Tam Ekran Jet Geçişi",
            minVipLevel = 1
        ),
        ExtendedGiftSpec(
            giftType = GiftType.DIAMOND_HEART,
            category = GiftCategory.LUXURY,
            descriptionTr = "Yüksek elmas katkısı sağlayan özel kalp hediyesi.",
            animationStyleTr = "Elmas Kalp Patlaması"
        )
    )

    fun specFor(gift: GiftType): ExtendedGiftSpec =
        specs.firstOrNull { it.giftType == gift } ?: specs.first()
}

enum class AgencyTierGrade(val code: String, val labelTr: String) {
    S("S", "S Seviye"),
    A("A", "A Seviye"),
    B("B", "B Seviye"),
    C("C", "C Seviye"),
    N("N", "N (Başlangıç)")
}

data class AgencyTierConfig(
    val grade: AgencyTierGrade,
    val commissionPercent: Int?, // Sunucudan gelir; 40-60 arası sunucu politikasına tabidir
    val minWeeklyDiamonds: Long?,
    val isServerConfigured: Boolean
)

data class WeeklyBonusThresholdConfig(
    val stepIndex: Int, // 1..18
    val requiredDiamonds: Long?,
    val rewardDiamondsOrPercent: String?,
    val isReached: Boolean = false
)

data class WeeklyHostBonusState(
    val periodId: String? = null,
    val periodLabel: String = "Haftalık Dönem",
    val isServerConfigured: Boolean = false,
    val serverNoticeTr: String = "Haftalık yayıncı bonus eşikleri (18 elmas eşiği / %80 bonus kuralı) sunucu yapılandırması gerektirir.",
    val currentWeekDiamonds: Long = 0L,
    val maxBonusPercent: Int = 80,
    val expectedThresholdsCount: Int = 18,
    val thresholds: List<WeeklyBonusThresholdConfig> = emptyList(),
    val claimableBonusDiamonds: Long = 0L,
    val history: List<WeeklyBonusHistoryItem> = emptyList()
)

data class WeeklyBonusHistoryItem(
    val id: String,
    val periodLabel: String,
    val earnedDiamonds: Long,
    val bonusDiamonds: Long,
    val status: TransactionStatus,
    val createdAtMillis: Long
)

data class AgencyCommissionEntry(
    val id: String,
    val agencyId: String,
    val hostUserId: String,
    val hostUsername: String,
    val grossDiamonds: Long,
    val agencyCommissionDiamonds: Long,
    val commissionPercent: Int,
    val status: TransactionStatus,
    val createdAtMillis: Long
)

enum class RoomAuthorityRole(val labelTr: String) {
    HOST("Oda Sahibi"),
    MODERATOR("Moderatör"),
    SPEAKER("Konuşmacı"),
    LISTENER("Dinleyici")
}

data class SpeakerRequestItem(
    val id: String,
    val roomId: String,
    val userId: String,
    val username: String,
    val desiredSeatIndex: Int?,
    val status: String, // PENDING, APPROVED, REJECTED
    val createdAtMillis: Long
)

data class RoomParticipantInfo(
    val userId: String,
    val username: String,
    val role: RoomAuthorityRole,
    val seatIndex: Int?,
    val isMuted: Boolean,
    val isBannedFromChat: Boolean,
    val isKicked: Boolean,
    val isIdentityHidden: Boolean = false,
    val isAgencyLeader: Boolean = false,
    val isApprovedPublisher: Boolean = false
)

data class GiftHistoryEntry(
    val id: String,
    val roomId: String?,
    val senderId: String,
    val senderUsername: String,
    val recipientId: String,
    val recipientUsername: String,
    val giftType: GiftType,
    val coinCost: Long,
    val diamondReward: Long,
    val createdAtMillis: Long,
    val isSenderIdentityHidden: Boolean = false,
    val isRecipientIdentityHidden: Boolean = false
)

data class GiftLeaderboardRow(
    val userId: String,
    val username: String,
    val totalCoinsOrDiamonds: Long,
    val giftCount: Int,
    val isIdentityHidden: Boolean = false
)

data class PkHistoryEntry(
    val id: String,
    val roomId: String,
    val mode: PkBattleMode,
    val durationLabel: String,
    val redScore: Long,
    val blueScore: Long,
    val winnerSummaryTr: String,
    val endedAtMillis: Long
)

data class PlayBillingProductSpec(
    val productId: String,
    val title: String,
    val descriptionTr: String,
    val coinAmount: Long?,
    val isVipSubscription: Boolean,
    val isVipPlus: Boolean,
    val fallbackPriceDisplayTr: String
)

object PlayBillingCatalog {
    val products: List<PlayBillingProductSpec> = listOf(
        PlayBillingProductSpec("joyo_coins_100", "100 Jeton Paketi", "Standart jeton paketi", 100L, false, false, "39,99 TL"),
        PlayBillingProductSpec("joyo_coins_300", "300 Jeton Paketi", "Popüler jeton paketi", 300L, false, false, "99,99 TL"),
        PlayBillingProductSpec("joyo_coins_750", "750 Jeton Paketi", "Avantajlı büyük jeton paketi", 750L, false, false, "229,99 TL"),
        PlayBillingProductSpec("joyo_vip_monthly", "JOYO PLUS Aylık", "Öncelikli eşleşme ve ses filtreleri", null, true, false, "149,99 TL / ay"),
        PlayBillingProductSpec("joyo_vip_plus_monthly", "JOYO PLUS+ Aylık", "Tüm JOYO PLUS ayrıcalıkları + özel çerçeve ve jet geçişi", null, true, true, "299,99 TL / ay")
    )
}

data class VipMembershipStatus(
    val tierCode: String, // STANDARD, VIP, VIP_PLUS
    val labelTr: String,
    val isActive: Boolean,
    val expiresAtMillis: Long?,
    val autoRenewing: Boolean,
    val billingSource: String // LOCAL_COINS, PLAY_BILLING
)
