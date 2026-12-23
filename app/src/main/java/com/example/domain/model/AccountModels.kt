package com.example.domain.model

enum class Gender(val labelTr: String) {
    WOMAN("Kadın"),
    MAN("Erkek"),
    PREFER_NOT_TO_SAY("Belirtmek istemiyorum");

    companion object {
        fun fromNameOrDefault(raw: String?): Gender =
            entries.firstOrNull { it.name == raw } ?: PREFER_NOT_TO_SAY
    }
}

enum class AccountStatus(val labelTr: String) {
    ACTIVE("Aktif"),
    FROZEN("Dondurulmuş"),
    SUSPENDED("Geçici askıda"),
    BANNED("Kalıcı yasaklı"),
    PENDING_DELETION("Silinmek üzere planlandı");

    companion object {
        fun fromNameOrDefault(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class HostStatus(val labelTr: String) {
    NONE("Başvurmadı"),
    PENDING("Ajans incelemesinde"),
    APPROVED("Onaylı Yayıncı"),
    REJECTED("Reddedildi");

    companion object {
        fun fromNameOrDefault(raw: String?): HostStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class UserProfile(
    val id: String,
    val email: String,
    val googleId: String? = null,
    val username: String = "",
    val birthDateIso: String = "",
    val gender: Gender = Gender.PREFER_NOT_TO_SAY,
    val country: String = "Türkiye",
    val city: String = "İstanbul",
    val bio: String = "",
    val avatarUri: String? = null,
    val emailVerified: Boolean = false,
    val phoneVerified: Boolean = false,
    val phoneNumberMasked: String? = null,
    val biometricVerified: Boolean = false,
    val voiceVerified: Boolean = false,
    val agencyId: String? = null,
    val hostStatus: HostStatus = HostStatus.NONE,
    val kvkkAcceptedAtMillis: Long = 0L,
    val status: AccountStatus = AccountStatus.ACTIVE,
    val deletionScheduledAtMillis: Long? = null,
    val interests: List<String> = emptyList(),
    val createdAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    val actorRef: String? = null
) {
    val isProfileComplete: Boolean
        get() = username.isNotBlank() && birthDateIso.isNotBlank() && country.isNotBlank() && city.isNotBlank()
}

data class SessionTokens(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAtMillis: Long,
    val deviceId: String
)

data class RegistrationResult(
    val profile: UserProfile,
    val tokens: SessionTokens,
    val pendingVerificationCode: String
)

object InterestCatalog {
    val allTags: List<String> = listOf(
        "Kahve",
        "Müzik",
        "Sinema",
        "Kitap",
        "Seyahat",
        "Teknoloji",
        "Yemek",
        "Spor",
        "Fotoğrafçılık",
        "Oyun",
        "Dil Pratiği",
        "Sanat",
        "Tasarım",
        "Doğa",
        "Podcast",
        "Tarih"
    )
    const val MAX_INTERESTS = 5
}

object LocationCatalog {
    val countryCities: Map<String, List<String>> = linkedMapOf(
        "Türkiye" to listOf(
            "İstanbul",
            "Ankara",
            "İzmir",
            "Bursa",
            "Antalya",
            "Eskişehir",
            "Adana",
            "Trabzon",
            "Gaziantep",
            "Konya"
        ),
        "Almanya" to listOf("Berlin", "Münih", "Köln", "Frankfurt"),
        "İngiltere" to listOf("Londra", "Manchester"),
        "Hollanda" to listOf("Amsterdam", "Rotterdam"),
        "ABD" to listOf("New York", "San Francisco")
    )
}
