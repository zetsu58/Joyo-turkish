package com.example

import com.example.domain.model.BiometricVerificationStatus
import org.junit.Assert.assertFalse
import org.junit.Test

class BiometricEvidenceUnitTest {
    @Test
    fun localDeviceVoiceAndSelfieCapturesDoNotCountAsVerifiedIdentity() {
        val status = BiometricVerificationStatus(
            hardwareAvailable = true,
            hardwareStatusLabelTr = "Cihaz biyometrisi hazır",
            deviceBiometricPassed = true,
            voiceprintCaptured = true,
            livenessSelfieCaptured = true,
            voiceprintDigestShort = "0123456789ab",
            verifiedAtMillis = null
        )

        assertFalse(status.isFullyVerified)
    }
}
