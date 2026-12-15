package com.example.domain.model

// --- Sekme 1: Eşleşme Modları ---

enum class MatchEntryMode(val labelTr: String, val subtitleTr: String) {
    RASTGELE_SESLI("Rastgele Sesli", "Tek dokunuşla ücretsiz anlık sesli eşleşme"),
    SESLI_ARAMA("1v1 Sesli Arama", "Cinsiyet filtreli dakika bazlı özel arama (20 Coin/dk)"),
    YAZILI("Yazılı Sohbet", "Günlük ücretsiz yazılı tanışma eşleşmesi")
}

// --- Sekme 3: Sosyal Akış / Momentler ---

enum class MomentFilter(val labelTr: String) {
    POPULER("Popüler"),
    YENI("Yeni"),
    TAKIP("Takip Ettiklerin")
}

data class MomentPostItem(
    val id: String,
    val authorId: String,
    val authorUsername: String,
    val authorCity: String,
    val authorVipLevel: Int,
    val body: String,
    val photoUri: String?,
    val likesCount: Int,
    val commentsCount: Int,
    val isLikedByMe: Boolean,
    val activeRoomId: String?,
    val createdAtMillis: Long
)

// --- Üçlü Seviye & R1–R10 Zengin Club ---

data class RichClubTier(
    val level: Int,
    val code: String,
    val labelTr: String,
    val requiredWealthXp: Long,
    val perksTr: String,
    val unlockFeaturesTr: List<String> = listOf(perksTr)
) {
    val isSuperRich: Boolean get() = level >= 7
}

object LevelCatalog {
    const val PERMANENT_USERNAME_CHANGE_TIER = 3

    val richClubTiers: List<RichClubTier> = listOf(
        RichClubTier(1, "R1", "Zengin Club R1", 100L, "R1 profil rozeti ve özel avatar çerçevesi", listOf(
            "R1 özel profil rozeti",
            "Mor-altın avatar çerçevesi"
        )),
        RichClubTier(2, "R2", "Zengin Club R2", 300L, "Özel oda giriş animasyonu ve mini profil kartı", listOf(
            "Özel oda giriş animasyonu",
            "Mini profil kartı çerçevesi"
        )),
        RichClubTier(3, "R3", "Zengin Club R3", 700L, "Kalıcı isim değiştirme hakkı ve gümüş giriş taşıtı", listOf(
            "Kalıcı isim değiştirme hakkı: R3'e bir kez ulaştığında hesabında açık kalır",
            "Gümüş giriş taşıtı"
        )),
        RichClubTier(4, "R4", "Zengin Club R4", 1_400L, "Renkli isim efekti ve özel sohbet balonu", listOf(
            "Profilde ve odalarda renk geçişli isim",
            "Özel renkli sohbet balonu"
        )),
        RichClubTier(5, "R5", "Zengin Club R5", 2_500L, "Gelişmiş profil ziyaretçi analizi", listOf(
            "Profil ziyaretçilerinin 30 günlük geçmişini görüntüleme",
            "Profil ziyaret istatistikleri ve günlük ziyaretçi özeti"
        )),
        RichClubTier(6, "R6", "Zengin Club R6", 4_000L, "Özel ses odası görünümü", listOf(
            "Özel ses odası arka planları",
            "Oda kartı için özel tema"
        )),
        RichClubTier(7, "SR1", "Süper Zengin Kulübü • SR1", 6_500L, "Süper Zengin Kulübü üyeliği ve altın giriş animasyonu", listOf(
            "Süper Zengin Kulübü özel alanına erişim",
            "Altın oda giriş animasyonu ve altın isim rozeti",
            "Hayalet Mod: sesli odalara görünmez giriş"
        )),
        RichClubTier(8, "SR2", "Süper Zengin Kulübü • SR2", 10_000L, "Dinamik isim efektleri ve GIF profil fotoğrafı", listOf(
            "Animasyonlu/dinamik isim efektleri (profil, oda ve sohbet)",
            "GIF profil fotoğrafı yükleme ve görüntüleme",
            "Genişletilmiş profil vitrini",
            "SR üyelerine özel Hayalet Mod ayrıcalığı"
        )),
        RichClubTier(9, "SR3", "Süper Zengin Kulübü • SR3", 15_000L, "Efsanevi giriş ve görünürlük ayrıcalıkları", listOf(
            "Özel premium giriş taşıtı",
            "Etkinlik ve oda listelerinde öncelikli görünüm",
            "Gelişmiş profil vitrin alanı"
        )),
        RichClubTier(10, "SR4", "Süper Zengin Kulübü • SR4", 25_000L, "Efsanevi taç ve tüm üst seviye kozmetik efektler", listOf(
            "Efsanevi SR4 taç rozeti",
            "Tüm isim, profil ve giriş efektleri",
            "Özel SR4 elit profil vitrini"
        ))
    )

    fun wealthLevel(wealthXp: Long): Int = ((wealthXp / 150L) + 1L).toInt().coerceIn(1, 99)

    fun charmLevel(charmXp: Long): Int = ((charmXp / 120L) + 1L).toInt().coerceIn(1, 99)

    fun richClubTier(wealthXp: Long): RichClubTier? =
        richClubTiers.lastOrNull { wealthXp >= it.requiredWealthXp }

    fun hasPermanentUsernameChange(wealthXp: Long): Boolean =
        wealthXp >= richClubTiers.first { it.level == PERMANENT_USERNAME_CHANGE_TIER }.requiredWealthXp

    fun hasSuperRichGhostMode(wealthXp: Long): Boolean =
        wealthXp >= richClubTiers.first { it.level == 7 }.requiredWealthXp

    fun hasDynamicNameEffect(wealthXp: Long): Boolean =
        wealthXp >= richClubTiers.first { it.level == 8 }.requiredWealthXp

    fun hasGifProfilePhoto(wealthXp: Long): Boolean = hasDynamicNameEffect(wealthXp)

    fun unlockedRichClubFeatures(wealthXp: Long): List<String> =
        richClubTiers.filter { wealthXp >= it.requiredWealthXp }.flatMap { it.unlockFeaturesTr }
}

// --- Çift Mağaza, Çantam (Envanter) & Şanslı ID ---

enum class StoreCurrency(val labelTr: String) {
    ALTIN("Altın Alanı"),
    PUAN("Puan Alanı")
}

enum class StoreCategory(val labelTr: String) {
    CERCEVE("Avatar Çerçevesi"),
    TASIT("Giriş Taşıtı"),
    YUZUK("Çift / İtiraf Yüzüğü"),
    ODA_ARKAPLAN("Oda Arka Planı"),
    SOHBET_BALONU("Sohbet Balonu"),
    MINI_KART("Mini Kart"),
    SANSLI_ID("Şanslı ID")
}

data class StoreCatalogItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: StoreCategory,
    val currency: StoreCurrency,
    val price: Long,
    val durationDays: Int?, // null = Kalıcı (Daimi)
    val emoji: String,
    val luckyIdValue: String? = null
)

object SoMatchStoreCatalog {
    val items: List<StoreCatalogItem> = listOf(
        StoreCatalogItem("frame_aurora", "Kuzey Işıkları Çerçevesi", "Profil ve ses koltuğunda neon halka", StoreCategory.CERCEVE, StoreCurrency.ALTIN, 120L, 7, "✨"),
        StoreCatalogItem("frame_royal", "Kraliyet Altın Çerçevesi", "Kalıcı prestijli altın çerçeve", StoreCategory.CERCEVE, StoreCurrency.ALTIN, 480L, null, "👑"),
        StoreCatalogItem("frame_pixel", "Puan Neon Çerçeve", "Mini oyun puanlarıyla alınır", StoreCategory.CERCEVE, StoreCurrency.PUAN, 200L, 7, "💫"),
        StoreCatalogItem("car_viper", "Gece Spor Araç", "Sesli odaya girerken özel taşıt bildirimi", StoreCategory.TASIT, StoreCurrency.ALTIN, 350L, 7, "🏎️"),
        StoreCatalogItem("car_jet", "Joyo Süper Jet", "Kalıcı lüks giriş taşıtı", StoreCategory.TASIT, StoreCurrency.PUAN, 900L, null, "🛩️"),
        StoreCatalogItem("ring_promise", "Safir İtiraf Yüzüğü", "Çift ilanı ve özel eşleşme rozeti", StoreCategory.YUZUK, StoreCurrency.ALTIN, 500L, null, "💍"),
        StoreCatalogItem("bg_lounge", "Gece Kafe Arka Planı", "Sesli odana sıcak atmosfer katar", StoreCategory.ODA_ARKAPLAN, StoreCurrency.PUAN, 300L, null, "🌃"),
        StoreCatalogItem("bubble_coral", "Mercan Sohbet Balonu", "Oda sohbetinde öne çıkan balon", StoreCategory.SOHBET_BALONU, StoreCurrency.PUAN, 180L, 7, "💬"),
        StoreCatalogItem("card_vip", "Süper Zengin Mini Kart", "Tıklandığında özel profil kartı", StoreCategory.MINI_KART, StoreCurrency.ALTIN, 220L, null, "🪪"),
        StoreCatalogItem("lucky_000077", "Şanslı ID: 000077", "Kalıcı özel 6 haneli numara", StoreCategory.SANSLI_ID, StoreCurrency.ALTIN, 600L, null, "🍀", "000077"),
        StoreCatalogItem("lucky_666555", "Şanslı ID: 666555", "Üçlü ikiz şanslı numara", StoreCategory.SANSLI_ID, StoreCurrency.ALTIN, 750L, null, "🔢", "666555"),
        StoreCatalogItem("lucky_001923", "Şanslı ID: 001923", "Koleksiyonluk özel ID", StoreCategory.SANSLI_ID, StoreCurrency.PUAN, 650L, null, "⭐", "001923")
    )
}

data class InventoryItemSummary(
    val id: String,
    val itemId: String,
    val title: String,
    val category: StoreCategory,
    val emoji: String,
    val isEquipped: Boolean,
    val expiresAtMillis: Long?, // null = Kalıcı
    val luckyIdValue: String?
)

data class UserEconomyProgress(
    val userId: String,
    val wealthXp: Long = 0L,
    val charmXp: Long = 0L,
    val gamePoints: Long = 250L,
    val dailyFreeTextMatchesLeft: Int = 5,
    val luckyId: String? = null,
    val equippedFrameTitle: String? = null,
    val equippedVehicleTitle: String? = null,
    val equippedBubbleTitle: String? = null,
    val ringPartnerUsername: String? = null,
    val invisibleRoomEntry: Boolean = false
) {
    val wealthLevel: Int get() = LevelCatalog.wealthLevel(wealthXp)
    val charmLevel: Int get() = LevelCatalog.charmLevel(charmXp)
    val richClubTier: RichClubTier? get() = LevelCatalog.richClubTier(wealthXp)
}

// --- Oda Dinamik Koltuk Modları, PK Motoru & Oda Eklentileri ---

enum class RoomSeatMode(
    val seatCount: Int,
    val requiredRoomLevel: Int,
    val labelTr: String
) {
    SEAT_8(8, 1, "8 Koltuk"),
    SEAT_10(10, 1, "10 Koltuk"),
    SEAT_12(12, 1, "12 Koltuk"),
    SEAT_14(14, 2, "14 Koltuk (Lv.2)"),
    SEAT_16(16, 2, "16 Koltuk (Lv.2)"),
    SEAT_17(17, 3, "17 Koltuk (Lv.3)"),
    SEAT_20(20, 3, "20 Koltuk (Lv.3)"),
    SEAT_24(24, 4, "24 Koltuk (Lv.4)"),
    SEAT_30(30, 5, "30 Koltuk (Lv.5)"),
    SEAT_48(48, 6, "48 Parti Modu (Lv.6)");

    companion object {
        fun fromSeatCount(count: Int): RoomSeatMode =
            entries.firstOrNull { it.seatCount == count } ?: SEAT_8
    }
}

enum class PkBattleMode(val labelTr: String) {
    NORMAL_1V1("Normal PK (1v1)"),
    TEAM_PK("Grup PK (Kırmızı vs Mavi)")
}

enum class PkDurationOption(val minutes: Int?, val labelTr: String) {
    MIN_5(5, "5 dk"),
    MIN_10(10, "10 dk"),
    MIN_15(15, "15 dk"),
    MIN_30(30, "30 dk"),
    MIN_60(60, "60 dk"),
    UNLIMITED(null, "Süresiz")
}

data class RoomPkState(
    val roomId: String,
    val isActive: Boolean = false,
    val mode: PkBattleMode = PkBattleMode.TEAM_PK,
    val durationLabel: String = "5 dk",
    val redScore: Long = 0L,
    val blueScore: Long = 0L,
    val endsAtMillis: Long? = null
)

data class RoomMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationLabel: String
)

object RoomMusicCatalog {
    val tracks: List<RoomMusicTrack> = listOf(
        RoomMusicTrack("trk_1", "İstanbul Gece Akustik", "Joyo Lo-Fi", "03:24"),
        RoomMusicTrack("trk_2", "Boğaz Rüzgarı (Enstrümantal)", "Anadolu Ses", "04:08"),
        RoomMusicTrack("trk_3", "Kafede Yağmur & Piyano", "Somatch Mix", "02:55"),
        RoomMusicTrack("trk_4", "Gece Yarısı Gitar", "Akustik Oda", "03:42")
    )
}

data class RoomEffectsSettings(
    val muteEntranceEffects: Boolean = false,
    val muteBellAndGiftRain: Boolean = false,
    val isRoomGloballyMuted: Boolean = false,
    val playingTrackId: String? = null,
    val isMusicPlaying: Boolean = false
)

data class RoomAuditLogItem(
    val id: String,
    val roomId: String,
    val actorUsername: String,
    val actionSummary: String,
    val createdAtMillis: Long
)

// --- Görev Merkezi (Günlük Coin & Haftalık Elmas) ---

enum class MissionPeriod(val labelTr: String) {
    GUNLUK_COIN("Günlük Coin Görevleri"),
    HAFTALIK_ELMAS("Haftalık Elmas Görevleri")
}

data class MissionTaskItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val period: MissionPeriod,
    val targetCount: Int,
    val currentCount: Int,
    val rewardAmount: Long,
    val rewardUnitLabel: String, // "Jeton" veya "Elmas"
    val isClaimed: Boolean
) {
    val isReadyToClaim: Boolean get() = !isClaimed && currentCount >= targetCount
}

// --- Oda İçi Mini Oyunlar (Sanal Oyun Puanı — Play Uyumlu, Nakit Ödülü Yok) ---

enum class MiniGameType(
    val labelTr: String,
    val emoji: String,
    val entryPoints: Long,
    val subtitleTr: String
) {
    GREEDY_CAT("Greedy Cat", "🐱", 20L, "Şanslı yiyeceği seç, Puan Mağazası puanı kazan"),
    ROCKET_CRASH("Roket Çarpanı", "🚀", 25L, "Yükselen çarpanı patlamadan durdur"),
    GREEDY_DICE("Açgözlü Zar", "🎲", 15L, "Çift veya yüksek zar tahminiyle sanal puan topla"),
    WHEEL_ROULETTE("Şans Ruleti", "🎡", 20L, "Renk ve çarpan dilimi seç"),
    LUCKY_LOTTERY("Şans Çekilişi", "🎟️", 30L, "6 şanslı numaradan eşleşenleri yakala"),
    FISHING("Balıkçılık", "🎣", 15L, "Nadir sanal balıkları yakala"),
    SLOT_FUN("Meyve Çarkı", "🍒", 20L, "3'lü sembol eşleştir"),
    PACHINKO("Pachinko Topu", "🔮", 20L, "Zıplayan topu yüksek çarpana düşür"),
    LUDO("Hızlı Ludo", "♟️", 25L, "Zar at, piyonunu hedefe ulaştır"),
    UEFA_QUIZ("Stadyum Tahmini", "⚽", 20L, "Skor ve gol tahminiyle puan kazan")
}

data class MiniGameSpinResult(
    val game: MiniGameType,
    val won: Boolean,
    val spentPoints: Long,
    val earnedPoints: Long,
    val outcomeSummaryTr: String,
    val newTotalPoints: Long
)
