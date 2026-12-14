package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class BiometricCapability(
    val isAvailable: Boolean,
    val statusLabelTr: String
)

object BiometricAuthHelper {
    // BIOMETRIC_WEAK already includes BIOMETRIC_STRONG. DEVICE_CREDENTIAL can
    // be combined with biometrics on Android 11+, but not on Android 10 and lower.
    private fun allowedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }

    fun checkCapability(context: Context): BiometricCapability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(allowedAuthenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS ->
                BiometricCapability(true, "Cihaz biyometrisi / kilit doğrulaması hazır")
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                BiometricCapability(false, "Cihazda kayıtlı parmak izi, yüz veya kilit yok")
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                BiometricCapability(false, "Bu cihazda biyometrik donanım bulunamadı")
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                BiometricCapability(false, "Biyometrik sensör şu an kullanılamıyor")
            else ->
                BiometricCapability(false, "Biyometrik doğrulama desteklenmiyor")
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val capability = checkCapability(activity)
        if (!capability.isAvailable) {
            onError(capability.statusLabelTr)
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errString.toString())
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Biyometrik eşleşme başarısız. Tekrar dene.")
            }
        }
        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators())
            .apply {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    setNegativeButtonText("İptal")
                }
            }
            .build()
        prompt.authenticate(promptInfo)
    }
}

data class VoiceprintCaptureResult(
    val digestHex: String,
    val peakRmsNormalized: Float,
    val durationMillis: Long
)

object VoiceprintRecorder {
    private const val SAMPLE_RATE_HZ = 16_000

    /**
     * Gerçek mikrofon akışı üzerinden kısa ses örneği yakalayıp SHA-256 ses imzası çıkarır.
     */
    suspend fun captureVoiceprintSample(
        context: Context,
        durationMillis: Long = 2_400L
    ): Result<VoiceprintCaptureResult> = withContext(Dispatchers.IO) {
        runCatching {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                throw SecurityException("Ses imzası kaydı için mikrofon izni gerekli.")
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                throw IllegalStateException("Cihaz mikrofon örneklemesi başlatılamadı.")
            }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("Mikrofon donanımı şu an başlatılamadı.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ShortArray(minBuf / 2)
            var peakRms = 0f
            val startedAt = System.currentTimeMillis()
            try {
                recorder.startRecording()
                while (System.currentTimeMillis() - startedAt < durationMillis) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        val bytes = ByteArray(read * 2)
                        for (i in 0 until read) {
                            val sample = buffer[i]
                            sumSquares += sample.toDouble() * sample.toDouble()
                            bytes[i * 2] = (sample.toInt() and 0xFF).toByte()
                            bytes[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
                        }
                        val rms = (kotlin.math.sqrt(sumSquares / read) / 32768.0).toFloat()
                        if (rms > peakRms) peakRms = rms
                        digest.update(bytes)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }

            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            val hashHex = digest.digest().joinToString("") { "%02x".format(it) }
            VoiceprintCaptureResult(
                digestHex = hashHex,
                peakRmsNormalized = peakRms.coerceIn(0f, 1f),
                durationMillis = elapsed
            )
        }
    }
}
