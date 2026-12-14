package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.FrontHand
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AudioOutputRoute
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.GiftLeaderboardRow
import com.example.domain.model.GiftType
import com.example.domain.model.MiniGameType
import com.example.domain.model.PkBattleMode
import com.example.domain.model.PkDurationOption
import com.example.domain.model.PkHistoryEntry
import com.example.domain.model.ReportReason
import com.example.domain.model.RoomAuditLogItem
import com.example.domain.model.RoomAuthorityRole
import com.example.domain.model.RoomEffectsSettings
import com.example.domain.model.RoomMusicCatalog
import com.example.domain.model.RoomParticipantInfo
import com.example.domain.model.RoomPkState
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.SpeakerRequestItem
import com.example.domain.model.UserEconomyProgress
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceRoomCategory
import com.example.domain.model.VoiceRoomMessage
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import com.example.domain.model.WalletSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.theme.KarsimaCallBackground
import com.example.ui.theme.KarsimaCoral
import com.example.ui.theme.KarsimaError
import com.example.ui.theme.KarsimaSuccess
import kotlinx.coroutines.delay

private enum class RoomLobbyFilter(val labelTr: String) {
    POPULER("Popüler"),
    BENIM("Takip Ettiklerim")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceRoomsLobbyTab(
    currentUserId: String,
    rooms: List<VoiceRoomSummary>,
    followedRoomIds: List<String>,
    onEnterRoom: (String, String?) -> Unit,
    onToggleFollowRoom: (String) -> Unit,
    onCreateRoom: (String, String, VoiceRoomCategory, RoomSeatMode, String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedLobbyFilter by remember { mutableStateOf(RoomLobbyFilter.POPULER) }
    var selectedCategory by remember { mutableStateOf<VoiceRoomCategory?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var passwordPromptRoom by remember { mutableStateOf<VoiceRoomSummary?>(null) }

    val filteredRooms = remember(rooms, selectedCategory, selectedLobbyFilter, followedRoomIds, currentUserId) {
        val base = when (selectedLobbyFilter) {
            RoomLobbyFilter.POPULER -> rooms
            RoomLobbyFilter.BENIM -> rooms.filter { it.hostId == currentUserId || it.id in followedRoomIds }
        }
        if (selectedCategory == null) base else base.filter { it.category == selectedCategory }
    }

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = if (onBack != null) {
            {
                TopAppBar(
                    title = { Text("Sesli Sohbet Odaları") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                        }
                    }
                )
            }
        } else {
            {}
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.testTag("create_voice_room_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Yeni sesli oda kur")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (onBack == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "JOYO • CANLI TOPLULUK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Sesli Odalar",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(100.dp)
                            ) {
                                Text(
                                    text = "${rooms.size} aktif oda",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF24163F), Color(0xFF4A286B), Color(0xFF8B3D69))
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Surface(color = Color(0x33FFFFFF), shape = RoundedCornerShape(100.dp)) {
                                        Text(
                                            "● CANLI",
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Text(
                                        "YENİ İNSANLARLA TANIŞ",
                                        color = Color(0xFFE8DDF5),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(
                                    "Sohbete katıl,\nsohbetin parçası ol.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    "Canlı sesli odalar • Müzik • Eğlence • Yeni arkadaşlar",
                                    color = Color(0xFFE8DDF5),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = Color(0x55FFFFFF),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(64.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoomLobbyFilter.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedLobbyFilter == tab,
                            onClick = { selectedLobbyFilter = tab },
                            label = { Text(tab.labelTr) },
                            modifier = Modifier.testTag("room_lobby_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Tümü") }
                    )
                    VoiceRoomCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.labelTr) },
                            modifier = Modifier.testTag("room_cat_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredRooms.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "Bu görünümde aktif oda yok",
                        body = "Sağ alttaki + butonuna basarak kendi 8–48 koltuklu sesli odanı açabilir veya Popüler odaları takip edebilirsin."
                    )
                }
            } else {
                items(filteredRooms, key = { it.id }) { room ->
                    val isFollowed = room.id in followedRoomIds
                    Surface(
                        onClick = {
                            if (room.isPasswordLocked && room.hostId != currentUserId) {
                                passwordPromptRoom = room
                            } else {
                                onEnterRoom(room.id, null)
                            }
                        },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_room_card_${room.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${room.category.labelTr} • Lv.${room.roomLevel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (room.isPasswordLocked) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = "Şifreli oda",
                                            tint = KarsimaCoral,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Headphones,
                                        contentDescription = null,
                                        tint = KarsimaSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${room.listenerCount} • ${room.occupiedSeatsCount}/${room.seatCapacity} koltuk",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(text = room.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = room.topic,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Host: @${room.hostUsername}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    if (!room.agencyName.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.BusinessCenter,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = room.agencyName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { onToggleFollowRoom(room.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                        contentDescription = if (isFollowed) "Takibi bırak" else "Odayı takip et",
                                        tint = if (isFollowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    Surface(
                        onClick = {
                            if (room.isPasswordLocked && room.hostId != currentUserId) {
                                passwordPromptRoom = room
                            } else {
                                onEnterRoom(room.id, null)
                            }
                        },
                        color = Color(0xFF19152A),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, Color(0xFF51406F)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_room_card_${room.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF211A37), Color(0xFF302044), Color(0xFF482A54))
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Surface(
                                            color = Color(0x33FFFFFF),
                                            shape = RoundedCornerShape(100.dp)
                                        ) {
                                            Text(
                                                text = room.category.labelTr.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                        if (room.isPasswordLocked) {
                                            Icon(
                                                imageVector = Icons.Outlined.Lock,
                                                contentDescription = "Şifreli oda",
                                                tint = Color(0xFFFFC66D),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Headphones,
                                            contentDescription = null,
                                            tint = Color(0xFF8FE3C1),
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = "${room.listenerCount} dinleyici",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFE9E2F2)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = room.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = room.topic,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFD5C9E2),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "HOST  @${room.hostUsername}  •  Lv.${room.roomLevel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFBFA9D8)
                                        )
                                    }
                                    Surface(
                                        color = Color(0x33FFFFFF),
                                        shape = CircleShape,
                                        modifier = Modifier.size(54.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.GraphicEq,
                                                contentDescription = "Sesli oda",
                                                tint = Color.White,
                                                modifier = Modifier.size(29.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "${room.occupiedSeatsCount}/${room.seatCapacity} mikrofon koltuğu",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                        if (!room.agencyName.isNullOrBlank()) {
                                            Text(
                                                text = "✦ ${room.agencyName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFE7B9F2)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onToggleFollowRoom(room.id) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isFollowed) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = if (isFollowed) "Takibi bırak" else "Odayı takip et",
                                            tint = if (isFollowed) Color(0xFFFFD479) else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateVoiceRoomDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, topic, cat, seatMode, pin ->
                showCreateDialog = false
                onCreateRoom(title, topic, cat, seatMode, pin)
            }
        )
    }

    val lockedRoom = passwordPromptRoom
    if (lockedRoom != null) {
        var pinInput by remember(lockedRoom.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { passwordPromptRoom = null },
            title = { Text("Şifreli Oda: ${lockedRoom.title}") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 6) pinInput = it },
                    label = { Text("Oda Şifresi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        passwordPromptRoom = null
                        onEnterRoom(lockedRoom.id, pinInput)
                    }
                ) {
                    Text("Giriş Yap")
                }
            },
            dismissButton = {
                TextButton(onClick = { passwordPromptRoom = null }) { Text("Vazgeç") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActiveVoiceRoomScreen(
    room: VoiceRoomSummary,
    currentUser: UserProfile,
    economy: UserEconomyProgress,
    seats: List<VoiceRoomSeat>,
    messages: List<VoiceRoomMessage>,
    pkState: RoomPkState,
    auditLogs: List<RoomAuditLogItem>,
    effects: RoomEffectsSettings,
    wallet: WalletSummary,
    audioRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    speakerRequests: List<SpeakerRequestItem> = emptyList(),
    participants: List<RoomParticipantInfo> = emptyList(),
    pkHistory: List<PkHistoryEntry> = emptyList(),
    giftHistory: List<GiftHistoryEntry> = emptyList(),
    giftLeaderboard: List<GiftLeaderboardRow> = emptyList(),
    bannerMessage: String? = null,
    bannerIsError: Boolean = false,
    onDismissBanner: () -> Unit = {},
    onToggleAudioRoute: () -> Unit = {},
    onRequestToSpeak: () -> Unit = {},
    onReviewSpeakerRequest: (String, Boolean) -> Unit = { _, _ -> },
    onSetMemberRole: (String, String, RoomAuthorityRole) -> Unit = { _, _, _ -> },
    onDemoteSeat: (Int) -> Unit = {},
    onKickOrBanMember: (String, String, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onToggleRoomLock: () -> Unit = {},
    onUpdateRoomRules: (String) -> Unit = {},
    onRequestLiveKitSync: (RoomAuthorityRole) -> Unit = {},
    onCloseRoom: () -> Unit = {},
    onReportUser: (String, ReportReason, String) -> Unit = { _, _, _ -> },
    onSendEmojiReaction: (String) -> Unit = {},
    onTakeOrLeaveSeat: (Int) -> Unit,
    onToggleSeatMute: (Int) -> Unit,
    onToggleSeatLock: (Int) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendGiftToSpeaker: (String, String, GiftType) -> Unit,
    onChangeSeatMode: (RoomSeatMode) -> Unit,
    onStartPk: (PkBattleMode, PkDurationOption) -> Unit,
    onStopPk: () -> Unit,
    onToggleMusicTrack: (String?) -> Unit,
    onUpdateEffects: (Boolean?, Boolean?, Boolean?) -> Unit,
    onClearChat: () -> Unit,
    onInviteMembersDaily: () -> Unit,
    onPlayMiniGame: (MiniGameType, String) -> Unit,
    onMinimizeRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    liveAudioConnected: Boolean = false,
    liveAudioMicEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onMinimizeRoom)

    var chatInput by remember { mutableStateOf("") }
    var giftTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showPluginsSheet by remember { mutableStateOf(false) }
    var showParticipantsSheet by remember { mutableStateOf(false) }
    var showRoomInfoDialog by remember { mutableStateOf(false) }
    var showPkDialog by remember { mutableStateOf(false) }
    var activeMiniGameDialog by remember { mutableStateOf<MiniGameType?>(null) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val isCurrentUserHost = room.hostId == currentUser.id
    val isCurrentUserMod = remember(participants, currentUser.id) {
        participants.any { it.userId == currentUser.id && it.role == RoomAuthorityRole.MODERATOR }
    }
    val currentUserSeat = remember(seats, currentUser.id) {
        seats.firstOrNull { it.occupantId == currentUser.id }
    }
    val playingTrack = remember(effects.playingTrackId) {
        RoomMusicCatalog.tracks.firstOrNull { it.id == effects.playingTrackId }
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pkState.isActive, pkState.endsAtMillis) {
        while (pkState.isActive && pkState.endsAtMillis != null) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(KarsimaCallBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Üst oda başlığı + Katılımcılar, Kurallar, Ses Yönlendirme, PK, Eklentiler, Küçült
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onLeaveRoom,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("voice_room_leave_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Odadan ayrıl",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = room.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (room.isRoomLocked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Kilitli oda",
                                    tint = Color(0xFFFFD166),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = "${room.category.labelTr} • Lv.${room.roomLevel} • ${room.seatCapacity} koltuk",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9EDAE6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                liveAudioConnected && liveAudioMicEnabled -> "● Canlı ses bağlı • Mikrofon açık"
                                liveAudioConnected -> "● Canlı ses bağlı • Dinliyorsun"
                                else -> "○ Canlı ses bağlantısı bekleniyor"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (liveAudioConnected) Color(0xFF7EE0B8) else Color(0xFFFFD166),
                            maxLines = 1
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onToggleAudioRoute,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("voice_room_audio_route_button")
                    ) {
                        val routeIcon = when (audioRoute) {
                            AudioOutputRoute.BLUETOOTH -> Icons.Outlined.BluetoothAudio
                            AudioOutputRoute.EARPIECE -> Icons.Outlined.Hearing
                            AudioOutputRoute.SPEAKER -> Icons.AutoMirrored.Outlined.VolumeUp
                        }
                        Icon(routeIcon, contentDescription = audioRoute.labelTr, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    BadgedBox(
                        badge = {
                            if (speakerRequests.isNotEmpty() && (isCurrentUserHost || isCurrentUserMod)) {
                                Badge { Text(speakerRequests.size.toString()) }
                            }
                        }
                    ) {
                        IconButton(
                            onClick = { showParticipantsSheet = true },
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                .testTag("voice_room_participants_button")
                        ) {
                            Icon(Icons.Outlined.Group, contentDescription = "Katılımcılar ve mikrofon istekleri", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = { showRoomInfoDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("voice_room_info_button")
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = "Oda kuralları ve detaylar", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { showPkDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("voice_room_pk_button")
                    ) {
                        Icon(Icons.Outlined.Whatshot, contentDescription = "Oda PK", tint = Color(0xFFFFD166), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { showPluginsSheet = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("voice_room_plugins_button")
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Oda eklentileri", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onMinimizeRoom,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("voice_room_minimize_button")
                    ) {
                        Icon(Icons.Outlined.CloseFullscreen, contentDescription = "Odayı küçült", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (bannerMessage != null) {
                KarsimaMessageBanner(
                    message = bannerMessage,
                    isError = bannerIsError,
                    onDismiss = onDismissBanner
                )
            }

            // Aktif Müzik veya PK Barı
            if (effects.isMusicPlaying && playingTrack != null) {
                Surface(
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = Color(0xFF7AD7F0), modifier = Modifier.size(16.dp))
                            Text(
                                text = "Çalıyor: ${playingTrack.title} (${playingTrack.artist})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                        IconButton(
                            onClick = { onToggleMusicTrack(playingTrack.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.Pause, contentDescription = "Müziği durdur", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (pkState.isActive) {
                val total = (pkState.redScore + pkState.blueScore).coerceAtLeast(1L)
                val redRatio = if (pkState.redScore == 0L && pkState.blueScore == 0L) 0.5f else pkState.redScore.toFloat() / total.toFloat()
                val remainingText = pkState.endsAtMillis?.let { endMs ->
                    val diffSec = ((endMs - nowMillis) / 1000L).coerceAtLeast(0L)
                    String.format(java.util.Locale.US, "%02d:%02d", diffSec / 60, diffSec % 60)
                } ?: pkState.durationLabel
                Surface(
                    color = Color(0xCC22152E),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFD166)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_room_pk_bar")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🔴 ${pkState.redScore}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFFF758F)
                            )
                            Text(
                                text = "⚔️ ${pkState.mode.labelTr} • $remainingText",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFD166)
                            )
                            Text(
                                text = "${pkState.blueScore} 🔵",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF7AD7F0)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { redRatio },
                            color = Color(0xFFFF4D6D),
                            trackColor = Color(0xFF3A86FF),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onStopPk,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("PK Bitir", color = Color(0xFFFFD166), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Dinamik 8–48 Mikrofon Koltuk Izgarası (4 sütunlu kaydırılabilir alan)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 168.dp, max = 240.dp)
            ) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val rows = seats.chunked(4)
                    items(rows) { rowSeats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSeats.forEach { seat ->
                                VoiceSeatTile(
                                    seat = seat,
                                    isMe = seat.occupantId == currentUser.id,
                                    canHostManage = (isCurrentUserHost || isCurrentUserMod) && !seat.isHostSeat,
                                    isCompact = seats.size > 12,
                                    onClick = { onTakeOrLeaveSeat(seat.seatIndex) },
                                    onToggleLock = { onToggleSeatLock(seat.seatIndex) },
                                    onGiftClick = {
                                        if (seat.occupantId != null && seat.occupantUsername != null) {
                                            giftTarget = seat.occupantId to seat.occupantUsername
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(4 - rowSeats.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Oda Sohbet Akışı
            Surface(
                color = Color(0xAA182232),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Text(
                            text = if (msg.isGiftSystem) msg.text else "@${msg.senderUsername}: ${msg.text}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (msg.isGiftSystem) Color(0xFFFFD166) else Color.White
                        )
                    }
                }
            }

            // Hızlı Emoji Tepkileri & Dinleyiciler için Mikrofon İsteği Butonu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("👏", "🔥", "❤️", "😂", "💎", "🎉").forEach { emoji ->
                        Surface(
                            onClick = { onSendEmojiReaction(emoji) },
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (currentUserSeat == null) {
                    OutlinedButton(
                        onClick = onRequestToSpeak,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, Color(0xFF7AD7F0)),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("room_request_speak_button")
                    ) {
                        Icon(Icons.Outlined.FrontHand, contentDescription = null, tint = Color(0xFF7AD7F0), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mikrofon İste", style = MaterialTheme.typography.labelSmall, color = Color(0xFF7AD7F0))
                    }
                }
            }

            // Alt kontrol ve mesaj barı
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentUserSeat != null) {
                    IconButton(
                        onClick = { onToggleSeatMute(currentUserSeat.seatIndex) },
                        modifier = Modifier
                            .size(46.dp)
                            .background(
                                if (currentUserSeat.isMuted || effects.isRoomGloballyMuted) KarsimaError else KarsimaSuccess,
                                CircleShape
                            )
                            .testTag("room_self_mute_button")
                    ) {
                        Icon(
                            imageVector = if (currentUserSeat.isMuted || effects.isRoomGloballyMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            contentDescription = "Kendi mikrofonumu aç/kapat",
                            tint = Color.White
                        )
                    }
                }

                OutlinedTextField(
                    value = chatInput,
                    onValueChange = { if (it.length <= 280) chatInput = it },
                    placeholder = { Text("Odaya yaz…", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("room_chat_input")
                )

                IconButton(
                    onClick = {
                        if (chatInput.isNotBlank()) {
                            onSendMessage(chatInput)
                            chatInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .testTag("room_chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Gönder", tint = Color.White)
                }

                IconButton(
                    onClick = { activeMiniGameDialog = MiniGameType.GREEDY_CAT },
                    modifier = Modifier
                        .size(46.dp)
                        .background(Color(0xFF4A3267), CircleShape)
                        .testTag("room_minigame_button")
                ) {
                    Icon(Icons.Outlined.SportsEsports, contentDescription = "Oda içi mini oyun", tint = Color.White)
                }

                val defaultTarget = seats.firstOrNull { it.isHostSeat && it.occupantId != null }
                    ?: seats.firstOrNull { it.occupantId != null }
                IconButton(
                    onClick = {
                        val uid = defaultTarget?.occupantId ?: room.hostId
                        val uname = defaultTarget?.occupantUsername ?: room.hostUsername
                        giftTarget = uid to uname
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .background(KarsimaCoral, CircleShape)
                        .testTag("room_gift_host_button")
                ) {
                    Icon(Icons.Outlined.CardGiftcard, contentDescription = "Oda yayıncısına hediye gönder", tint = Color.White)
                }
            }
        }
    }

    val target = giftTarget
    if (target != null) {
        RoomGiftSheetWithLeaderboard(
            coinBalance = wallet.coinBalance,
            seats = seats,
            initialTarget = target,
            giftHistory = giftHistory,
            leaderboard = giftLeaderboard,
            onSendGift = { uid, uname, gift ->
                giftTarget = null
                onSendGiftToSpeaker(uid, uname, gift)
            },
            onDismiss = { giftTarget = null }
        )
    }

    if (showParticipantsSheet) {
        SpeakerQueueAndParticipantsSheet(
            room = room,
            currentUserId = currentUser.id,
            isHost = isCurrentUserHost,
            isModerator = isCurrentUserMod,
            speakerRequests = speakerRequests,
            participants = participants,
            seats = seats,
            onReviewRequest = onReviewSpeakerRequest,
            onSetRole = onSetMemberRole,
            onDemoteSeat = onDemoteSeat,
            onToggleMuteSeat = onToggleSeatMute,
            onKickOrBan = onKickOrBanMember,
            onReportParticipant = { uid, uname ->
                showParticipantsSheet = false
                reportTarget = uid to uname
            },
            onDismiss = { showParticipantsSheet = false }
        )
    }

    if (showRoomInfoDialog) {
        RoomRulesAndDetailsDialog(
            room = room,
            isHostOrMod = isCurrentUserHost || isCurrentUserMod,
            pkHistory = pkHistory,
            onUpdateRules = onUpdateRoomRules,
            onRequestLiveKitSync = {
                val role = when {
                    isCurrentUserHost -> RoomAuthorityRole.HOST
                    isCurrentUserMod -> RoomAuthorityRole.MODERATOR
                    currentUserSeat != null -> RoomAuthorityRole.SPEAKER
                    else -> RoomAuthorityRole.LISTENER
                }
                onRequestLiveKitSync(role)
            },
            onCloseRoom = onCloseRoom,
            onDismiss = { showRoomInfoDialog = false }
        )
    }

    val rTarget = reportTarget
    if (rTarget != null) {
        ReportUserDialog(
            targetUsername = rTarget.second,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, note ->
                reportTarget = null
                onReportUser(rTarget.first, reason, note)
            }
        )
    }

    if (showPkDialog) {
        StartPkDialog(
            onDismiss = { showPkDialog = false },
            onStart = { mode, duration ->
                showPkDialog = false
                onStartPk(mode, duration)
            }
        )
    }

    if (showPluginsSheet) {
        RoomPluginsBottomSheet(
            room = room,
            isHost = isCurrentUserHost || isCurrentUserMod,
            effects = effects,
            auditLogs = auditLogs,
            onChangeSeatMode = onChangeSeatMode,
            onToggleMusicTrack = onToggleMusicTrack,
            onUpdateEffects = onUpdateEffects,
            onToggleRoomLock = onToggleRoomLock,
            onClearChat = onClearChat,
            onInviteMembersDaily = onInviteMembersDaily,
            onLaunchMiniGame = { game ->
                showPluginsSheet = false
                activeMiniGameDialog = game
            },
            onDismiss = { showPluginsSheet = false }
        )
    }

    val miniGame = activeMiniGameDialog
    if (miniGame != null) {
        PlayMiniGameDialog(
            game = miniGame,
            availablePoints = economy.gamePoints,
            onDismiss = { activeMiniGameDialog = null },
            onPlayChoice = { choice ->
                activeMiniGameDialog = null
                onPlayMiniGame(miniGame, choice)
            }
        )
    }
}

@Composable
private fun VoiceSeatTile(
    seat: VoiceRoomSeat,
    isMe: Boolean,
    canHostManage: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit,
    onToggleLock: () -> Unit,
    onGiftClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = when {
            isMe -> Color(0xFF1F4E5F)
            seat.occupantId != null -> Color(0xFF1A2636)
            else -> Color(0xFF151E2B)
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (seat.isHostSeat) Color(0xFFFFD166) else Color.White.copy(alpha = 0.16f)
        ),
        modifier = modifier
            .height(if (isCompact) 76.dp else 94.dp)
            .testTag("voice_seat_${seat.seatIndex}")
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (seat.occupantId != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isCompact) 28.dp else 36.dp)
                            .background(
                                if (seat.isMuted) Color(0xFF3E2626) else Color(0xFF0F5C6E),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (seat.isMuted) Icons.Outlined.MicOff else Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(if (isCompact) 16.dp else 20.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "@${seat.occupantUsername.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (seat.isVerifiedBiometric) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = "Biyometrik onaylı",
                                tint = Color(0xFF7AD7F0),
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                    if (!isCompact) {
                        if (seat.isHostSeat) {
                            Text("Oda Sahibi", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
                        } else if (!isMe) {
                            TextButton(
                                onClick = onGiftClick,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(18.dp)
                            ) {
                                Text("Hediye", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
                            }
                        }
                    }
                } else {
                    Icon(
                        imageVector = if (seat.isLocked) Icons.Outlined.Lock else Icons.Outlined.Chair,
                        contentDescription = if (seat.isLocked) "Kilitli koltuk" else "Boş koltuk",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(if (isCompact) 18.dp else 22.dp)
                    )
                    Text(
                        text = if (seat.isLocked) "Kilitli" else "${seat.seatIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }

            if (canHostManage) {
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                ) {
                    Icon(
                        imageVector = if (seat.isLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                        contentDescription = "Koltuğu kilitle/aç",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartPkDialog(
    onDismiss: () -> Unit,
    onStart: (PkBattleMode, PkDurationOption) -> Unit
) {
    var mode by remember { mutableStateOf(PkBattleMode.TEAM_PK) }
    var duration by remember { mutableStateOf(PkDurationOption.MIN_5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Oda İçi PK Başlat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PK Modu", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PkBattleMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.labelTr) }
                        )
                    }
                }
                Text("Süre Seçimi", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PkDurationOption.entries.forEach { d ->
                        FilterChip(
                            selected = duration == d,
                            onClick = { duration = d },
                            label = { Text(d.labelTr) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onStart(mode, duration) }) {
                Text("PK Başlat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoomPluginsBottomSheet(
    room: VoiceRoomSummary,
    isHost: Boolean,
    effects: RoomEffectsSettings,
    auditLogs: List<RoomAuditLogItem>,
    onChangeSeatMode: (RoomSeatMode) -> Unit,
    onToggleMusicTrack: (String?) -> Unit,
    onUpdateEffects: (Boolean?, Boolean?, Boolean?) -> Unit,
    onToggleRoomLock: () -> Unit,
    onClearChat: () -> Unit,
    onInviteMembersDaily: () -> Unit,
    onLaunchMiniGame: (MiniGameType) -> Unit,
    onDismiss: () -> Unit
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Oda Eklentileri & Yönetim", style = MaterialTheme.typography.titleLarge)

            if (isHost) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Odayı Kilitle (Yeni Konuşmacı Onaylı)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (room.isRoomLocked) "Kilitli: dinleyiciler konuşmak için izin istemeli" else "Açık: boş koltuklara oturulabilir",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = room.isRoomLocked,
                        onCheckedChange = { onToggleRoomLock() }
                    )
                }
            }

            // 1. Dinamik Koltuk Modları (8–48)
            Text("Koltuk Modu (Oda Seviyesi: Lv.${room.roomLevel})", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RoomSeatMode.entries.forEach { mode ->
                    val unlocked = room.roomLevel >= mode.requiredRoomLevel
                    FilterChip(
                        selected = room.seatCapacity == mode.seatCount,
                        enabled = isHost && unlocked,
                        onClick = { onChangeSeatMode(mode) },
                        label = { Text(mode.labelTr) }
                    )
                }
            }

            // 2. Yerel Müzik Çalar / Çalma Listesi
            Text("Oda İçi Müzik Yayını", style = MaterialTheme.typography.titleSmall)
            RoomMusicCatalog.tracks.forEach { track ->
                val isPlayingThis = effects.isMusicPlaying && effects.playingTrackId == track.id
                Surface(
                    onClick = { onToggleMusicTrack(track.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPlayingThis) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(track.title, style = MaterialTheme.typography.labelLarge)
                            Text("${track.artist} • ${track.durationLabel}", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(
                            imageVector = if (isPlayingThis) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Çal/Durdur"
                        )
                    }
                }
            }

            // 3. Efekt Kapatma & Oda Sessizliği
            Text("Ses & Efekt Ayarları", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Giriş efektlerini sustur", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = effects.muteEntranceEffects,
                    onCheckedChange = { onUpdateEffects(it, null, null) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Zil & Coin yağmuru efektini kapat", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = effects.muteBellAndGiftRain,
                    onCheckedChange = { onUpdateEffects(null, it, null) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Oda sessizliği (Tüm sesleri kıs)", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = effects.isRoomGloballyMuted,
                    onCheckedChange = { onUpdateEffects(null, null, it) }
                )
            }

            // 4. Oda İşlemleri: Sohbeti sil & Oda üyelerini çağır
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onClearChat,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sohbeti Sil")
                }
                Button(
                    onClick = onInviteMembersDaily,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Üyeleri Çağır")
                }
            }

            // 5. Oda İçi Mini Oyun Kısayolları
            Text("Oda İçi Mini Oyunlar (Sanal Puan)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGameType.entries.take(6).forEach { g ->
                    FilterChip(
                        selected = false,
                        onClick = { onLaunchMiniGame(g) },
                        label = { Text("${g.emoji} ${g.labelTr}") }
                    )
                }
            }

            // 6. Operasyon Günlüğü (Audit Log)
            Text("Operasyon Günlüğü (${auditLogs.size})", style = MaterialTheme.typography.titleSmall)
            if (auditLogs.isEmpty()) {
                Text("Henüz oda moderasyon kaydı yok.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                auditLogs.take(6).forEach { log ->
                    Text(
                        text = "• @${log.actorUsername}: ${log.actionSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateVoiceRoomDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, VoiceRoomCategory, RoomSeatMode, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var passwordPin by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(VoiceRoomCategory.SOHBET) }
    var seatMode by remember { mutableStateOf(RoomSeatMode.SEAT_8) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Yeni sesli oda aç") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 45) title = it },
                    label = { Text("Oda adı") },
                    placeholder = { Text("Örn: Gece Kahvesi") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_room_title_input")
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { if (it.length <= 100) topic = it },
                    label = { Text("Konu / Açıklama") },
                    placeholder = { Text("Herkese açık sohbet") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passwordPin,
                    onValueChange = { if (it.length <= 6) passwordPin = it },
                    label = { Text("Oda Şifresi (İsteğe Bağlı)") },
                    placeholder = { Text("Şifresiz için boş bırak") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Kategori", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceRoomCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.labelTr) }
                        )
                    }
                }
                Text("Koltuk Düzeni", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(RoomSeatMode.SEAT_8, RoomSeatMode.SEAT_12, RoomSeatMode.SEAT_16, RoomSeatMode.SEAT_24, RoomSeatMode.SEAT_48).forEach { mode ->
                        FilterChip(
                            selected = seatMode == mode,
                            onClick = { seatMode = mode },
                            label = { Text("${mode.seatCount} Koltuk") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, topic, category, seatMode, passwordPin) },
                enabled = title.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("confirm_create_room_button")
            ) {
                Text("Odayı aç")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Vazgeç") }
        }
    )
}
