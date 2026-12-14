package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.BiometricVerificationStatus
import com.example.security.BiometricAuthHelper
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BiometricVerificationScreen(
    status: BiometricVerificationStatus,
    isRecordingVoiceprint: Boolean,
    lastVoiceRmsPeak: Float?,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onDeviceBiometricPassed: () -> Unit,
    onCaptureVoiceprint: () -> Unit,
    onSaveLivenessSelfie: (String) -> Unit,
    onOpenAgencyHub: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var localError by remember { mutableStateOf<String?>(null) }
    var showCameraLiveness by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            localError = null
            onCaptureVoiceprint()
        } else {
            localError = "Ses imzası kaydı için mikrofon izni vermelisin."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            localError = null
            showCameraLiveness = true
        } else {
            localError = "Canlı kamera önizlemesi için izin reddedildi. Fotoğraf Seçici ile selfie doğrulayabilirsin."
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            localError = null
            onSaveLivenessSelfie(uri.toString())
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Biyometrik Doğrulama Merkezi") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("biometric_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    color = if (status.isFullyVerified) KarsimaSuccessContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (status.isFullyVerified) Icons.Outlined.Verified else Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            tint = if (status.isFullyVerified) KarsimaSuccess else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = if (status.isFullyVerified) {
                                    "Biyometrik Doğrulama Tamamlandı"
                                } else {
                                    "3 Adımlı Güvenlik Kaydı"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (status.isFullyVerified) {
                                    "Artık Ajanslara yayıncı başvurusu yapabilir, yeni ajans kurabilir ve sesli odalarda doğrulanmış rozet taşıyabilirsin."
                                } else {
                                    "Cihaz kilidi, ses örneği ve selfie kayıtlarını tamamlayabilirsin. Bunlar kimlik veya yaş doğrulaması değildir; güvenilir sunucu doğrulaması henüz bağlı değil."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (localError != null) {
                item { KarsimaMessageBanner(message = localError!!, isError = true) }
            } else if (bannerMessage != null) {
                item { KarsimaMessageBanner(message = bannerMessage, isError = bannerIsError) }
            }

            // Adım 1: Cihaz Biyometrik Kilidi (BiometricPrompt)
            item {
                BiometricStepCard(
                    stepNumber = "Adım 1",
                    title = "Cihaz Parmak İzi / Yüz Kilidi",
                    description = status.hardwareStatusLabelTr,
                    completed = status.deviceBiometricPassed
                ) {
                    KarsimaPrimaryButton(
                        text = if (status.deviceBiometricPassed) "Yeniden doğrula" else "Cihaz biyometrisiyle doğrula",
                        leadingIcon = Icons.Outlined.Fingerprint,
                        onClick = {
                            val activity = context as? FragmentActivity
                            if (activity == null) {
                                localError = "Biyometrik pencere açılamadı."
                            } else {
                                BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = "Joyo Biyometrik Onay",
                                    subtitle = "Bu cihazı kullandığını parmak izi, yüz veya ekran kilidiyle onayla",
                                    onSuccess = {
                                        localError = null
                                        onDeviceBiometricPassed()
                                    },
                                    onError = { err -> localError = err }
                                )
                            }
                        },
                        testTag = "biometric_step_device_button"
                    )
                }
            }

            // Adım 2: Ses İmzası (Voiceprint) Kaydı
            item {
                BiometricStepCard(
                    stepNumber = "Adım 2",
                    title = "Ses İmzası (Voiceprint) Kaydı",
                    description = buildString {
                        append("Kısa bir ses örneği kaydet. Bu kayıt yalnızca örnek yakalandığını gösterir; sesin kime ait olduğunu veya yaşını doğrulamaz.")
                        if (status.voiceprintDigestShort != null) {
                            append("\nKayıtlı ses imzası: ${status.voiceprintDigestShort}…")
                        }
                        if (lastVoiceRmsPeak != null) {
                            append(" • Tepe ses: ${(lastVoiceRmsPeak * 100).toInt()}%")
                        }
                    },
                    completed = status.voiceprintCaptured
                ) {
                    KarsimaPrimaryButton(
                        text = if (isRecordingVoiceprint) {
                            "Dinleniyor (2.4 sn konuşun)…"
                        } else if (status.voiceprintCaptured) {
                            "Ses imzasını yenile"
                        } else {
                            "Ses imzası kaydet"
                        },
                        isLoading = isRecordingVoiceprint,
                        leadingIcon = Icons.Outlined.GraphicEq,
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                localError = null
                                onCaptureVoiceprint()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        testTag = "biometric_step_voice_button"
                    )
                }
            }

            // Adım 3: Canlı Yüz / Selfie Kontrolü
            item {
                BiometricStepCard(
                    stepNumber = "Adım 3",
                    title = "Selfie Kaydı (Doğrulama Bekliyor)",
                    description = "Ön kamerayla selfie kaydedebilir veya Fotoğraf Seçici kullanabilirsin. Bu adım tek başına yüz eşleşmesi ya da canlılık doğrulaması yapmaz; güvenilir doğrulama sunucu entegrasyonu gerektirir.",
                    completed = status.livenessSelfieCaptured
                ) {
                    if (showCameraLiveness) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                LivenessCameraPreview(modifier = Modifier.fillMaxSize())
                            }
                            KarsimaPrimaryButton(
                                text = "Kameraya baktım, canlılığı onayla",
                                leadingIcon = Icons.Outlined.CheckCircle,
                                onClick = {
                                    showCameraLiveness = false
                                    onSaveLivenessSelfie("camerax_liveness_${System.currentTimeMillis()}")
                                },
                                testTag = "biometric_confirm_camera_liveness"
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            KarsimaPrimaryButton(
                                text = "Ön kamera ile canlılık doğrula",
                                leadingIcon = Icons.Outlined.CameraAlt,
                                onClick = {
                                    val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                        PackageManager.PERMISSION_GRANTED
                                    if (camGranted) {
                                        showCameraLiveness = true
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                testTag = "biometric_step_camera_button"
                            )
                            KarsimaSecondaryButton(
                                text = "Fotoğraf Seçici ile selfie doğrula",
                                leadingIcon = Icons.Outlined.Face,
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                testTag = "biometric_step_picker_button"
                            )
                        }
                    }
                }
            }

            if (status.isFullyVerified) {
                item {
                    KarsimaPrimaryButton(
                        text = "Ajanslara başvur / Yayıncı ol",
                        onClick = onOpenAgencyHub,
                        testTag = "biometric_go_to_agency_button"
                    )
                }
            }

            item {
                KarsimaInfoCallout(
                    title = "Biyometrik gizlilik ve üretim altyapısı",
                    body = "Ses imzası yalnızca tek yönlü özet (SHA-256) olarak saklanır. Gerçek sunucu canlılık/KYC doğrulaması için üretimde harici biyometrik doğrulama servisi bağlanır."
                )
            }
        }
    }
}

@Composable
private fun BiometricStepCard(
    stepNumber: String,
    title: String,
    description: String,
    completed: Boolean,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (completed) KarsimaSuccess else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$stepNumber • $title",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (completed) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Tamamlandı",
                        tint = KarsimaSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun LivenessCameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
            }
        }
        future.addListener(listener, executor)
        onDispose { runCatching { future.get().unbindAll() } }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
