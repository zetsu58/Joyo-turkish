package com.example.safety

import com.example.domain.model.ReportReason

enum class FrameSafetyVerdict {
    SAFE,
    WARNING,
    VIOLATION_INAPPROPRIATE,
    VIOLATION_UNDERAGE_RISK
}

data class FrameInspectionResult(
    val verdict: FrameSafetyVerdict,
    val confidence: Float,
    val reasonTr: String? = null,
    val shouldForceEndCall: Boolean = false
)

/**
 * Adım 6: Otomatik Görüntü Denetimi ve Güvenli Metin Temizleyici
 * Görüşme sırasındaki kare örneklerini değerlendirir; eşik aşılırsa görüşmeyi keser.
 * Üretim ortamında üçüncü taraf / sunucu tarafı sınıflandırıcıya (ör. Hive / Cloud Vision) bağlanır.
 */
object SafetyModerator {
    const val MAX_IN_CALL_CHAT_LENGTH = 500
    const val MAX_DIRECT_MESSAGE_LENGTH = 1000
    private const val VIOLATION_THRESHOLD = 0.80f

    fun evaluateFrameSample(
        nsfwScore: Float,
        underageRiskScore: Float
    ): FrameInspectionResult {
        if (underageRiskScore >= 0.65f) {
            return FrameInspectionResult(
                verdict = FrameSafetyVerdict.VIOLATION_UNDERAGE_RISK,
                confidence = underageRiskScore,
                reasonTr = "Güvenlik denetimi: Reşit olmayan kişi riski algılandı. Görüşme sonlandırıldı.",
                shouldForceEndCall = true
            )
        }
        if (nsfwScore >= VIOLATION_THRESHOLD) {
            return FrameInspectionResult(
                verdict = FrameSafetyVerdict.VIOLATION_INAPPROPRIATE,
                confidence = nsfwScore,
                reasonTr = "Güvenlik denetimi: Uygunsuz görüntü eşiği aşıldı. Görüşme sonlandırıldı.",
                shouldForceEndCall = true
            )
        }
        if (nsfwScore >= 0.55f) {
            return FrameInspectionResult(
                verdict = FrameSafetyVerdict.WARNING,
                confidence = nsfwScore,
                reasonTr = "Uyarı: Görüntü kurallarına dikkat edin.",
                shouldForceEndCall = false
            )
        }
        return FrameInspectionResult(
            verdict = FrameSafetyVerdict.SAFE,
            confidence = 1f - maxOf(nsfwScore, underageRiskScore),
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

    fun mappedReportReasonForSafetyViolation(verdict: FrameSafetyVerdict): ReportReason? = when (verdict) {
        FrameSafetyVerdict.VIOLATION_UNDERAGE_RISK -> ReportReason.UNDERAGE_SUSPICION
        FrameSafetyVerdict.VIOLATION_INAPPROPRIATE -> ReportReason.INAPPROPRIATE_VIDEO
        else -> null
    }
}
