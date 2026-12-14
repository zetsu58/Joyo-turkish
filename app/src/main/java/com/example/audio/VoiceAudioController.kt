package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioOutputRoute

/**
 * Gerçek Android AudioManager tabanlı ses yönlendirme, mikrofon sessize alma ve AudioFocus yaşam döngüsü yöneticisi.
 * Bluetooth kulaklık, ahize ve hoparlör geçişlerini Android API seviyesine göre yönetir.
 */
class VoiceAudioController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus: Boolean = false

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isBluetoothAudioAvailable(): Boolean {
        val manager = audioManager ?: return false
        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { info ->
            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    fun availableRoutes(): List<AudioOutputRoute> = buildList {
        add(AudioOutputRoute.SPEAKER)
        add(AudioOutputRoute.EARPIECE)
        if (isBluetoothAudioAvailable()) {
            add(AudioOutputRoute.BLUETOOTH)
        }
    }

    fun startVoiceSession(initialRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        val manager = audioManager ?: return
        runCatching {
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (!hasFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAcceptsDelayedFocusGain(true)
                        .setOnAudioFocusChangeListener { /* Ses odağı kaybı durumunda UI sessizliğini koru */ }
                        .build()
                    focusRequest = req
                    hasFocus = manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } else {
                    @Suppress("DEPRECATION")
                    val res = manager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    )
                    hasFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }
            }
            applyRoute(initialRoute)
        }
    }

    fun applyRoute(route: AudioOutputRoute) {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetTypes = when (route) {
                    AudioOutputRoute.SPEAKER -> setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                    AudioOutputRoute.EARPIECE -> setOf(
                        AudioDeviceInfo.TYPE_WIRED_HEADSET,
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                        AudioDeviceInfo.TYPE_USB_HEADSET,
                        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    )
                    AudioOutputRoute.BLUETOOTH -> setOf(
                        AudioDeviceInfo.TYPE_BLE_HEADSET,
                        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    )
                }
                val device = manager.availableCommunicationDevices.firstOrNull { it.type in targetTypes }
                if (device != null) {
                    manager.setCommunicationDevice(device)
                } else if (route == AudioOutputRoute.EARPIECE) {
                    manager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                when (route) {
                    AudioOutputRoute.SPEAKER -> {
                        if (manager.isBluetoothScoOn) {
                            manager.stopBluetoothSco()
                            manager.isBluetoothScoOn = false
                        }
                        manager.isSpeakerphoneOn = true
                    }
                    AudioOutputRoute.EARPIECE -> {
                        if (manager.isBluetoothScoOn) {
                            manager.stopBluetoothSco()
                            manager.isBluetoothScoOn = false
                        }
                        manager.isSpeakerphoneOn = false
                    }
                    AudioOutputRoute.BLUETOOTH -> {
                        manager.isSpeakerphoneOn = false
                        manager.startBluetoothSco()
                        manager.isBluetoothScoOn = true
                    }
                }
            }
        }
    }

    fun setMicrophoneMuted(muted: Boolean) {
        runCatching {
            audioManager?.isMicrophoneMute = muted
        }
    }

    fun release() {
        val manager = audioManager ?: return
        runCatching {
            manager.isMicrophoneMute = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                if (manager.isBluetoothScoOn) {
                    manager.stopBluetoothSco()
                    manager.isBluetoothScoOn = false
                }
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = false
            }
            if (hasFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { manager.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    manager.abandonAudioFocus(null)
                }
                hasFocus = false
            }
            manager.mode = AudioManager.MODE_NORMAL
        }
    }
}
