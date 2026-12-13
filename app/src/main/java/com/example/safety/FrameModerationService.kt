package com.example.safety

import com.example.domain.model.ReportReason

enum class AudioSafetyVerdict {
    SAFE,
    WARNING,
    VIOLATION_INAPPROPRIATE,
    VIOLATION_UNDERAGE_RISK
}

data class AudioInspectionResult(
    val verdict: AudioSafetyVerdict,
    val confidence: Float,
    val reasonTr: String? = null,
    val shouldForceEndCall: Boolean = false
)

/**
 * Sesli Güvenlik Denetimi ve Metin Temizleyici (Somatch / Xena Sesli Güvenlik Modeli)
 * Ses akışındaki taciz/müstehcenlik veya reşit olmayan riski skorlarını değerlendirir;
 * eşik aşılırsa sesli görüşmeyi otomatik sonlandırır.
 */
object SafetyModerator {
    const val MAX_IN_CALL_CHAT_LENGTH = 500
    const val MAX_DIRECT_MESSAGE_LENGTH = 1000
    private const val VIOLATION_THRESHOLD = 0.80f

    fun evaluateAudioSample(
        abuseAudioScore: Float,
        underageRiskScore: Float
    ): AudioInspectionResult {
        if (underageRiskScore >= 0.65f) {
            return AudioInspectionResult(
                verdict = AudioSafetyVerdict.VIOLATION_UNDERAGE_RISK,
                confidence = underageRiskScore,
                reasonTr = "Ses güvenlik denetimi: Reşit olmayan kişi riski algılandı. Sesli görüşme sonlandırıldı.",
                shouldForceEndCall = true
            )
        }
        if (abuseAudioScore >= VIOLATION_THRESHOLD) {
            return AudioInspectionResult(
                verdict = AudioSafetyVerdict.VIOLATION_INAPPROPRIATE,
                confidence = abuseAudioScore,
                reasonTr = "Ses güvenlik denetimi: Uygunsuz ses veya hakaret eşiği aşıldı. Görüşme sonlandırıldı.",
                shouldForceEndCall = true
            )
        }
        if (abuseAudioScore >= 0.55f) {
            return AudioInspectionResult(
                verdict = AudioSafetyVerdict.WARNING,
                confidence = abuseAudioScore,
                reasonTr = "Uyarı: Sesli topluluk kurallarına dikkat edin.",
                shouldForceEndCall = false
            )
        }
        return AudioInspectionResult(
            verdict = AudioSafetyVerdict.SAFE,
            confidence = 1f - maxOf(abuseAudioScore, underageRiskScore),
            shouldForceEndCall = false
        )
    }

    /**
     * XSS ve HTML enjeksiyonuna karşı tüm sohbet metinlerini düz metne indirger.
     */
    fun sanitizePlainText(raw: String, maxLength: Int = MAX_IN_CALL_CHAT_LENGTH): String {
        val stripped = raw
            .replace(Regex("<[^>]*>"), "")
            .replace("\u0000", "")
            .trim()
        return if (stripped.length > maxLength) stripped.substring(0, maxLength) else stripped
    }

    fun mappedReportReasonForSafetyViolation(verdict: AudioSafetyVerdict): ReportReason? = when (verdict) {
        AudioSafetyVerdict.VIOLATION_UNDERAGE_RISK -> ReportReason.UNDERAGE_SUSPICION
        AudioSafetyVerdict.VIOLATION_INAPPROPRIATE -> ReportReason.INAPPROPRIATE_AUDIO
        else -> null
    }
}
