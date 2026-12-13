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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.GiftType
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceRoomCategory
import com.example.domain.model.VoiceRoomMessage
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import com.example.domain.model.WalletSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.theme.KarsimaCallBackground
import com.example.ui.theme.KarsimaCoral
import com.example.ui.theme.KarsimaError
import com.example.ui.theme.KarsimaSuccess

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceRoomsLobbyTab(
    rooms: List<VoiceRoomSummary>,
    onEnterRoom: (String) -> Unit,
    onCreateRoom: (String, String, VoiceRoomCategory) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<VoiceRoomCategory?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filteredRooms = remember(rooms, selectedCategory) {
        if (selectedCategory == null) rooms else rooms.filter { it.category == selectedCategory }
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
                    Text(
                        text = "Sesli Odalar",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Xena ve Somatch tarzı canlı mikrofon odaları — otur, konuş veya dinle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                        title = "Bu kategoride aktif oda yok",
                        body = "Sağ alttaki + butonuna basarak kendi sesli odanı hemen açabilirsin."
                    )
                }
            } else {
                items(filteredRooms, key = { it.id }) { room ->
                    Surface(
                        onClick = { onEnterRoom(room.id) },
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
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = room.category.labelTr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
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
                                        text = "${room.listenerCount} dinleyici • ${room.occupiedSeatsCount}/8 koltuk",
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
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateVoiceRoomDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, topic, cat ->
                showCreateDialog = false
                onCreateRoom(title, topic, cat)
            }
        )
    }
}

@Composable
fun ActiveVoiceRoomScreen(
    room: VoiceRoomSummary,
    currentUser: UserProfile,
    seats: List<VoiceRoomSeat>,
    messages: List<VoiceRoomMessage>,
    wallet: WalletSummary,
    onTakeOrLeaveSeat: (Int) -> Unit,
    onToggleSeatMute: (Int) -> Unit,
    onToggleSeatLock: (Int) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendGiftToSpeaker: (String, String, GiftType) -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onLeaveRoom)

    var chatInput by remember { mutableStateOf("") }
    var giftTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val isCurrentUserHost = room.hostId == currentUser.id
    val currentUserSeat = remember(seats, currentUser.id) {
        seats.firstOrNull { it.occupantId == currentUser.id }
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Üst oda başlığı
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
                            .size(48.dp)
                            .testTag("voice_room_leave_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Odadan ayrıl",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = room.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(room.category.labelTr)
                                if (!room.agencyName.isNullOrBlank()) append(" • ${room.agencyName}")
                                if (room.isSimulatedRoom) append(" • Yerel Test Odası")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9EDAE6)
                        )
                    }
                }

                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "${room.listenerCount} Dinleyici",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // 8 Mikrofon Koltuğu (4x2 Izgara)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = seats.chunked(4)
                rows.forEach { rowSeats ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSeats.forEach { seat ->
                            VoiceSeatTile(
                                seat = seat,
                                isMe = seat.occupantId == currentUser.id,
                                canHostManage = isCurrentUserHost && !seat.isHostSeat,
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
                            .size(48.dp)
                            .background(
                                if (currentUserSeat.isMuted) KarsimaError else KarsimaSuccess,
                                CircleShape
                            )
                            .testTag("room_self_mute_button")
                    ) {
                        Icon(
                            imageVector = if (currentUserSeat.isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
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
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .testTag("room_chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Gönder", tint = Color.White)
                }

                val hostSeat = seats.firstOrNull { it.isHostSeat && it.occupantId != null }
                if (hostSeat?.occupantId != null && hostSeat.occupantUsername != null) {
                    IconButton(
                        onClick = { giftTarget = hostSeat.occupantId to hostSeat.occupantUsername },
                        modifier = Modifier
                            .size(48.dp)
                            .background(KarsimaCoral, CircleShape)
                            .testTag("room_gift_host_button")
                    ) {
                        Icon(Icons.Outlined.CardGiftcard, contentDescription = "Oda yayıncısına hediye gönder", tint = Color.White)
                    }
                }
            }
        }
    }

    val target = giftTarget
    if (target != null) {
        GiftBottomSheet(
            coinBalance = wallet.coinBalance,
            onDismiss = { giftTarget = null },
            onSendGift = { gift ->
                giftTarget = null
                onSendGiftToSpeaker(target.first, target.second, gift)
            }
        )
    }
}

@Composable
private fun VoiceSeatTile(
    seat: VoiceRoomSeat,
    isMe: Boolean,
    canHostManage: Boolean,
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
            .height(96.dp)
            .testTag("voice_seat_${seat.seatIndex}")
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (seat.occupantId != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .background(
                                if (seat.isMuted) Color(0xFF3E2626) else Color(0xFF0F5C6E),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (seat.isMuted) Icons.Outlined.MicOff else Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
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
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    if (seat.isHostSeat) {
                        Text("Oda Sahibi", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
                    } else if (!isMe) {
                        TextButton(
                            onClick = onGiftClick,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.height(20.dp)
                        ) {
                            Text("Hediye", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
                        }
                    }
                } else {
                    Icon(
                        imageVector = if (seat.isLocked) Icons.Outlined.Lock else Icons.Outlined.Chair,
                        contentDescription = if (seat.isLocked) "Kilitli koltuk" else "Boş koltuk",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = if (seat.isLocked) "Kilitli" else "Koltuk ${seat.seatIndex + 1}",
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
                        .size(24.dp)
                ) {
                    Icon(
                        imageVector = if (seat.isLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                        contentDescription = "Koltuğu kilitle/aç",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateVoiceRoomDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, VoiceRoomCategory) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(VoiceRoomCategory.SOHBET) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Yeni sesli oda aç") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, topic, category) },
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
