package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.theme.KarsimaSuccess

@Composable
fun PermissionsScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    fun checkPermissionsGranted(): Pair<Boolean, Boolean> {
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        return cam to mic
    }

    var cameraGranted by remember { mutableStateOf(checkPermissionsGranted().first) }
    var micGranted by remember { mutableStateOf(checkPermissionsGranted().second) }
    var wasDeniedAfterPrompt by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val cam = result[Manifest.permission.CAMERA] == true || checkPermissionsGranted().first
        val mic = result[Manifest.permission.RECORD_AUDIO] == true || checkPermissionsGranted().second
        cameraGranted = cam
        micGranted = mic
        if (cam && mic) {
            wasDeniedAfterPrompt = false
            onContinue()
        } else {
            wasDeniedAfterPrompt = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(
                    text = "Kamera ve mikrofon izni",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = stringResource(R.string.permission_rationale_single),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        PermissionStatusRow(
                            icon = Icons.Outlined.Videocam,
                            title = "Kamera",
                            description = "Görüntülü eşleşmelerde kendini göstermek için",
                            granted = cameraGranted
                        )
                        PermissionStatusRow(
                            icon = Icons.Outlined.Mic,
                            title = "Mikrofon",
                            description = "Sesli ve görüntülü sohbet edebilmek için",
                            granted = micGranted
                        )
                    }
                }

                if (wasDeniedAfterPrompt && (!cameraGranted || !micGranted)) {
                    KarsimaMessageBanner(
                        message = stringResource(R.string.permission_denied_message),
                        isError = true,
                        testTag = "permission_denied_banner"
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spacer(modifier = Modifier.height(16.dp))

                if (cameraGranted && micGranted) {
                    KarsimaPrimaryButton(
                        text = stringResource(R.string.action_continue),
                        onClick = onContinue,
                        testTag = "permissions_continue_button"
                    )
                } else {
                    KarsimaPrimaryButton(
                        text = stringResource(R.string.action_allow_permissions),
                        onClick = {
                            launcher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    Manifest.permission.RECORD_AUDIO
                                )
                            )
                        },
                        testTag = "request_permissions_button"
                    )
                    if (wasDeniedAfterPrompt) {
                        KarsimaSecondaryButton(
                            text = stringResource(R.string.action_open_settings),
                            leadingIcon = Icons.Outlined.Settings,
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            },
                            testTag = "open_settings_button"
                        )
                    }
                    TextButton(
                        onClick = onContinue,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("permissions_skip_button")
                    ) {
                        Text("Şimdilik geç")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    granted: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "İzin verildi",
                tint = KarsimaSuccess,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
