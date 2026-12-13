package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.domain.model.ActiveCallSession
import com.example.domain.model.AudioOutputRoute
import com.example.domain.model.CallMode
import com.example.domain.model.ConnectionQuality
import com.example.domain.model.GiftType
import com.example.domain.model.ReportReason
import com.example.domain.model.UserProfile
import com.example.domain.model.UserSettingsPreferences
import com.example.domain.model.WalletSummary
import com.example.safety.SafetyModerator
import com.example.ui.state.JoyoFeatureUiState
import com.example.ui.theme.KarsimaCallBackground
import com.example.ui.theme.KarsimaCoral
import com.example.ui.theme.KarsimaError
import com.example.ui.theme.KarsimaSuccess
import kotlin.math.roundToInt

@Composable
fun ActiveCallScreen(
    currentUser: UserProfile,
    session: ActiveCallSession,
    joyoState: JoyoFeatureUiState,
    settings: UserSettingsPreferences,
    wallet: WalletSummary,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleAudioRoute: () -> Unit,
    onCycleConnectionQuality: () -> Unit,
    onSimulateReconnectDrop: () -> Unit,
    onTriggerSafetyInspection: (Float, Float) -> Unit,
    onSendInCallMessage: (String) -> Unit,
    onSendGift: (GiftType) -> Unit,
    onAddFriend: (String) -> Unit,
    onSubmitReport: (String, ReportReason, String, String?) -> Unit,
    onNextMatch: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onEndCall)

    var showChatDrawer by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }

    var pipOffsetX by remember { mutableFloatStateOf(0f) }
    var pipOffsetY by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    val cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(KarsimaCallBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Karşı taraf tam ekran alanı
        RemotePeerCallSurface(
            session = session,
            joyoState = joyoState,
            blockScreenshots = settings.blockScreenshotsInCall,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Üst çubuk: Karşı taraf adı, ülke/şehir, Arkadaş ekle, araç menüsü
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "@${session.peer.username}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("call_peer_username")
                            )
                            if (session.peer.phoneVerified) {
                                Icon(
                                    imageVector = Icons.Outlined.Verified,
                                    contentDescription = "Doğrulanmış hesap",
                                    tint = Color(0xFF7AD7F0),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = "${session.peer.city}, ${session.peer.country}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = { onAddFriend(session.peer.id) },
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_add_friend_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = "Arkadaş ekle",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Ekle",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showToolsMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .testTag("call_tools_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Bağlantı ve güvenlik araçları",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showToolsMenu,
                        onDismissRequest = { showToolsMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Bağlantı kalitesini test et (${joyoState.connectionQuality.resolutionLabel})") },
                            onClick = {
                                showToolsMenu = false
                                onCycleConnectionQuality()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("10 sn bağlantı kopma testi") },
                            onClick = {
                                showToolsMenu = false
                                onSimulateReconnectDrop()
                            }
                        )
                        if (settings.autoSafetyModerationEnabled) {
                            DropdownMenuItem(
                                text = { Text("Otomatik görüntü güvenlik kontrolü (NSFW)") },
                                onClick = {
                                    showToolsMenu = false
                                    onTriggerSafetyInspection(0.92f, 0.1f)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bağlantı kalitesi ve güvenlik rozetleri (üstte başlığın altında)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 80.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val qualityColor = when (joyoState.connectionQuality) {
                    ConnectionQuality.EXCELLENT, ConnectionQuality.GOOD -> KarsimaSuccess
                    ConnectionQuality.WEAK -> KarsimaCoral
                    ConnectionQuality.RECONNECTING -> KarsimaError
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SignalCellularAlt,
                            contentDescription = "Bağlantı kalitesi",
                            tint = qualityColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${joyoState.connectionQuality.labelTr} (${joyoState.connectionQuality.resolutionLabel})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.testTag("call_quality_label")
                        )
                    }
                }

                if (settings.blockScreenshotsInCall) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = "Ekran kaydı koruması aktif",
                                tint = Color(0xFF7AD7F0),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Kayıt koruması",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (joyoState.safetyWarningBanner != null) {
                Surface(
                    color = KarsimaError,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = joyoState.safetyWarningBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 3. Kendi görüntüm: Sağ altta sürüklenebilir küçük pencere (CameraX PreviewView)
        if (session.mode == CallMode.VIDEO) {
            Surface(
                color = Color(0xFF1D283A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 164.dp)
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    .size(width = 112.dp, height = 156.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(-500f, 40f)
                            pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(-700f, 40f)
                        }
                    }
                    .testTag("call_self_pip")
            ) {
                if (joyoState.isCameraEnabled && cameraGranted) {
                    SelfCameraPreview(
                        useFrontCamera = joyoState.useFrontCamera,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.VideocamOff,
                                contentDescription = "Kamera kapalı",
                                tint = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = if (cameraGranted) "Kamera kapalı" else "İzin yok",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // 4. Görüşme içi kısa yazılı mesaj çekmecesi (en çok 500 karakter)
        if (showChatDrawer) {
            Surface(
                color = Color(0xEE182232),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 148.dp)
                    .height(250.dp)
                    .testTag("call_chat_drawer")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Görüşme içi sohbet (en çok 500 karakter)",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        IconButton(onClick = { showChatDrawer = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Sohbeti kapat", tint = Color.White)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(joyoState.inCallMessages, key = { it.id }) { msg ->
                            Text(
                                text = "${msg.senderLabel}: ${msg.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (msg.senderId == "SYSTEM") Color(0xFFFFD166) else Color.White
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = {
                                if (it.length <= SafetyModerator.MAX_IN_CALL_CHAT_LENGTH) {
                                    chatInput = it
                                }
                            },
                            placeholder = { Text("Mesaj yaz…", color = Color.White.copy(alpha = 0.6f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("call_chat_input")
                        )
                        IconButton(
                            onClick = {
                                if (chatInput.isNotBlank()) {
                                    onSendInCallMessage(chatInput)
                                    chatInput = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .testTag("call_chat_send")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "Mesaj gönder",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // 5. Yeniden bağlanma 10 saniye sayacı
        if (joyoState.reconnectSecondsLeft != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Bağlantı koptu",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Yeniden bağlanılıyor… ${joyoState.reconnectSecondsLeft} sn",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.testTag("call_reconnect_countdown")
                    )
                }
            }
        }

        // 6. Alt çubuk: kontroller + büyük "Sonraki" butonu
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircle(
                    icon = if (joyoState.isMicMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                    contentDescription = if (joyoState.isMicMuted) "Mikrofonu aç" else "Mikrofonu kapat",
                    active = !joyoState.isMicMuted,
                    onClick = onToggleMic,
                    testTag = "call_mic_button"
                )
                if (session.mode == CallMode.VIDEO) {
                    CallControlCircle(
                        icon = if (joyoState.isCameraEnabled) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                        contentDescription = if (joyoState.isCameraEnabled) "Kamerayı kapat" else "Kamerayı aç",
                        active = joyoState.isCameraEnabled,
                        onClick = onToggleCamera,
                        testTag = "call_camera_button"
                    )
                    CallControlCircle(
                        icon = Icons.Outlined.Cameraswitch,
                        contentDescription = "Kamerayı çevir",
                        active = true,
                        onClick = onSwitchCamera,
                        testTag = "call_flip_camera_button"
                    )
                } else {
                    CallControlCircle(
                        icon = if (joyoState.audioRoute == AudioOutputRoute.SPEAKER) {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        } else {
                            Icons.Outlined.Hearing
                        },
                        contentDescription = joyoState.audioRoute.labelTr,
                        active = joyoState.audioRoute == AudioOutputRoute.SPEAKER,
                        onClick = onToggleAudioRoute,
                        testTag = "call_audio_route_button"
                    )
                }
                CallControlCircle(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "Görüşme içi mesaj",
                    active = showChatDrawer,
                    onClick = { showChatDrawer = !showChatDrawer },
                    testTag = "call_chat_toggle_button"
                )
                CallControlCircle(
                    icon = Icons.Outlined.CardGiftcard,
                    contentDescription = "Hediye gönder",
                    active = true,
                    onClick = { showGiftSheet = true },
                    testTag = "call_gift_button"
                )
                CallControlCircle(
                    icon = Icons.Outlined.Flag,
                    contentDescription = "Şikayet et",
                    active = false,
                    tint = Color(0xFFFFB4A2),
                    onClick = { showReportDialog = true },
                    testTag = "call_report_button"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier
                        .size(54.dp)
                        .background(KarsimaError, RoundedCornerShape(16.dp))
                        .testTag("call_hangup_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CallEnd,
                        contentDescription = "Görüşmeyi bitir",
                        tint = Color.White
                    )
                }

                Button(
                    onClick = onNextMatch,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KarsimaCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("call_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sonraki", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    if (showGiftSheet) {
        GiftBottomSheet(
            coinBalance = wallet.coinBalance,
            onDismiss = { showGiftSheet = false },
            onSendGift = { gift ->
                showGiftSheet = false
                onSendGift(gift)
            }
        )
    }

    if (showReportDialog) {
        ReportUserDialog(
            targetUsername = session.peer.username,
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, note ->
                showReportDialog = false
                onSubmitReport(session.peer.id, reason, note, session.sessionId)
            }
        )
    }
}

@Composable
private fun RemotePeerCallSurface(
    session: ActiveCallSession,
    joyoState: JoyoFeatureUiState,
    blockScreenshots: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(KarsimaCallBackground),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF1E2D3D),
                border = BorderStroke(2.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
            ) {
                if (!session.peer.avatarUri.isNullOrBlank()) {
                    AsyncImage(
                        model = session.peer.avatarUri,
                        contentDescription = "Karşı taraf profil fotoğrafı",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (session.mode == CallMode.VIDEO) {
                                Icons.Outlined.Videocam
                            } else {
                                Icons.Outlined.GraphicEq
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }

            Text(
                text = "@${session.peer.username}",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            if (session.peer.bio.isNotBlank()) {
                Text(
                    text = session.peer.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
            if (session.peer.interests.isNotEmpty()) {
                Text(
                    text = session.peer.interests.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9EDAE6)
                )
            }
            if (session.peerIsSimulated) {
                Surface(
                    color = Color(0xFF283747),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("call_simulated_peer_badge")
                ) {
                    Text(
                        text = "Yerel Test Modu — Canlı WebRTC/TURN sunucusu bağlı değil (${session.iceServersSummary.firstOrNull().orEmpty()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFD166),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (!blockScreenshots) {
                Text(
                    text = "Uyarı: Karşı cihazda harici ekran kaydı tam engellenemeyebilir.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun SelfCameraPreview(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
            }
        }
        cameraProviderFuture.addListener(listener, executor)
        onDispose {
            runCatching {
                cameraProviderFuture.get().unbindAll()
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun CallControlCircle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    tint: Color = Color.White
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .background(
                color = if (active) Color.White.copy(alpha = 0.18f) else Color(0xFF3B2424),
                shape = CircleShape
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GiftBottomSheet(
    coinBalance: Long,
    onDismiss: () -> Unit,
    onSendGift: (GiftType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Hediye gönder", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Mevcut bakiyen: $coinBalance jeton",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GiftType.entries.forEach { gift ->
                Surface(
                    onClick = { onSendGift(gift) },
                    enabled = coinBalance >= gift.coinCost,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("gift_item_${gift.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${gift.emoji} ${gift.labelTr}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${gift.coinCost} Jeton",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun ReportUserDialog(
    targetUsername: String,
    onDismiss: () -> Unit,
    onSubmit: (ReportReason, String) -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.INAPPROPRIATE_VIDEO) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("@$targetUsername kullanıcısını şikayet et") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportReason.entries.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            modifier = Modifier.testTag("report_reason_${reason.name.lowercase()}")
                        )
                        Text(
                            text = reason.labelTr + if (reason.isHighPriority) " (Öncelikli)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (reason.isHighPriority) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 200) note = it },
                    label = { Text("Ek açıklama (isteğe bağlı)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(selectedReason, note) },
                modifier = Modifier.testTag("confirm_report_button")
            ) {
                Text("Şikayeti gönder", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Vazgeç") }
        }
    )
}
