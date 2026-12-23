package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.PublicProfileDto
import com.example.data.remote.SocialActorMessageDto
import com.example.domain.model.DirectMessage
import com.example.domain.model.FriendItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.NotificationItem
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceRoomSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.theme.KarsimaSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_EMOJIS = listOf("☕", "👋", "😊", "🎉", "🎧", "🌟")

@Composable
fun FriendsTab(
    friends: List<FriendItem>,
    onRespondRequest: (String, Boolean) -> Unit,
    onStartChat: (UserProfile) -> Unit,
    onCallFriend: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val incoming = remember(friends) { friends.filter { it.status == FriendshipStatus.PENDING_INCOMING } }
    val outgoing = remember(friends) { friends.filter { it.status == FriendshipStatus.PENDING_OUTGOING } }
    val accepted = remember(friends) { friends.filter { it.status == FriendshipStatus.ACCEPTED } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Kişiler & Arkadaşlar",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (incoming.isNotEmpty()) {
            item {
                Text(
                    text = "Gelen arkadaşlık istekleri (${incoming.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(incoming, key = { it.friendshipId }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FriendAvatar(item.peer, isOnline = item.isOnlineVisible)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("@${item.peer.username}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${item.peer.city}, ${item.peer.country}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onRespondRequest(item.friendshipId, false) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("decline_friend_${item.peer.username}")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "İsteği reddet")
                        }
                        IconButton(
                            onClick = { onRespondRequest(item.friendshipId, true) },
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                .testTag("accept_friend_${item.peer.username}")
                        ) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = "İsteği kabul et",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        if (outgoing.isNotEmpty()) {
            item {
                Text(
                    text = "Bekleyen gönderilen istekler (${outgoing.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(outgoing, key = { it.friendshipId }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FriendAvatar(item.peer, isOnline = false)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("@${item.peer.username}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Karşı onay bekleniyor",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (accepted.isEmpty() && incoming.isEmpty() && outgoing.isEmpty()) {
            item {
                KarsimaInfoCallout(
                    title = "Henüz arkadaşın yok",
                    body = "Görüşme sırasında veya sonunda \"Arkadaş ekle\" butonuna dokunarak karşılıklı arkadaş olabilirsin."
                )
            }
        } else if (accepted.isNotEmpty()) {
            item {
                Text(
                    text = "Arkadaş listen (${accepted.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(accepted, key = { it.friendshipId }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FriendAvatar(item.peer, isOnline = item.isOnlineVisible)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("@${item.peer.username}", style = MaterialTheme.typography.titleMedium)
                                if (item.peer.phoneVerified) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = "Doğrulanmış hesap",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (item.isOnlineVisible) "Çevrimiçi" else "Çevrimdışı",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.isOnlineVisible) KarsimaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.peer.actorRef == null) {
                            IconButton(
                                onClick = { onCallFriend(item.peer) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("friend_audio_call_${item.peer.username}")
                            ) {
                                Icon(Icons.Outlined.Call, contentDescription = "Sesli ara")
                            }
                        }
                        IconButton(
                            onClick = { onStartChat(item.peer) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("friend_chat_${item.peer.username}")
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "Mesaj gönder")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessagesTab(
    friends: List<FriendItem>,
    liveRooms: List<VoiceRoomSummary>,
    notificationsCount: Int,
    onEnterRoom: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onRespondRequest: (String, Boolean) -> Unit,
    onCallFriend: (UserProfile) -> Unit,
    onOpenConversation: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var showContactsView by remember { mutableStateOf(false) }
    val accepted = remember(friends) { friends.filter { it.status == FriendshipStatus.ACCEPTED } }
    val pendingIncomingCount = remember(friends) {
        friends.count { it.status == FriendshipStatus.PENDING_INCOMING }
    }

    if (showContactsView) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.FilterChip(
                    selected = false,
                    onClick = { showContactsView = false },
                    label = { Text("Mesajlar & Partiler") }
                )
                androidx.compose.material3.FilterChip(
                    selected = true,
                    onClick = {},
                    enabled = false,
                    label = { Text("Kişiler (${accepted.size + pendingIncomingCount})") }
                )
            }
            FriendsTab(
                friends = friends,
                onRespondRequest = onRespondRequest,
                onStartChat = onOpenConversation,
                onCallFriend = onCallFriend,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mesajlar & Kişiler",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("messages_notifications_button")
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sistem ($notificationsCount)")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(
                    selected = true,
                    onClick = {},
                    enabled = false,
                    label = { Text("Mesajlar") }
                )
                androidx.compose.material3.FilterChip(
                    selected = false,
                    onClick = { showContactsView = true },
                    label = {
                        Text(
                            if (pendingIncomingCount > 0) "Kişiler ($pendingIncomingCount istek)"
                            else "Kişiler & Arkadaşlar"
                        )
                    },
                    modifier = Modifier.testTag("messages_switch_contacts")
                )
            }
        }

        // Üstte Somatch "Partiye Katıl" Canlı Sesli Odalar Karuseli
        if (liveRooms.isNotEmpty()) {
            item {
                Text(
                    text = "Partiye Katıl (Canlı Odalar)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    items(liveRooms, key = { it.id }) { room ->
                        Surface(
                            onClick = { onEnterRoom(room.id) },
                            color = Color(0xFF30203F),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, Color(0xFF654579)),
                            modifier = Modifier
                                .widthIn(min = 170.dp, max = 220.dp)
                                .testTag("party_carousel_${room.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = room.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "@${room.hostUsername} • ${room.listenerCount} dinleyici",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (accepted.isEmpty()) {
            item {
                KarsimaInfoCallout(
                    title = "Aktif sohbet yok",
                    body = "Momentler akışındaki 'Sohbet' butonuna basabilir veya arkadaşlarınla buradan yazışabilirsin."
                )
            }
        } else {
            items(accepted, key = { it.friendshipId }) { item ->
                Surface(
                    onClick = { onOpenConversation(item.peer) },
                    color = Color(0xFF241B30),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF493458)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conversation_row_${item.peer.username}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FriendAvatar(item.peer, isOnline = item.isOnlineVisible)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("@${item.peer.username}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = item.lastMessagePreview ?: "Henüz mesaj yok — selam ver!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.unreadCount > 0) {
                            Badge { Text(item.unreadCount.toString()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DirectChatScreen(
    currentUserId: String,
    peer: UserProfile,
    messages: List<DirectMessage>,
    onSendMessage: suspend (String) -> Boolean,
    onCallFriend: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Surface(
        color = Color(0xFF120F20),
        contentColor = Color.White,
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("joyo_direct_chat_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color(0xFF120F20), Color(0xFF1D142B), Color(0xFF120F20))
                    )
                )
        ) {
            // Üst sohbet çubuğu
            Surface(
                color = Color(0xFF21172F),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color(0xFF493458))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                    FriendAvatar(peer, isOnline = false)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("@${peer.username}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${peer.city}, ${peer.country}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onCallFriend,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.Call, contentDescription = "Sesli ara")
                    }
                }
            }

            // Mesaj listesi
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        KarsimaInfoCallout(
                            title = "Yeni sohbet",
                            body = "Arkadaşına merhaba diyerek sohbeti başlatabilirsin. Güvenlik gereği ilk sürümde yalnızca metin ve emoji gönderilir."
                        )
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.fromId == currentUserId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (isMine) Color(0xFF75418D) else Color(0xFF292035),
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomEnd = if (isMine) 5.dp else 18.dp,
                                bottomStart = if (isMine) 18.dp else 5.dp
                            ),
                            border = if (isMine) null else BorderStroke(1.dp, Color(0xFF493458)),
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = msg.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        Color(0xFFF0E8F5)
                                    }
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = timeFormatter.format(Date(msg.createdAtMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (isMine) {
                                        Icon(
                                            imageVector = if (msg.readAtMillis != null) {
                                                Icons.Outlined.DoneAll
                                            } else {
                                                Icons.Outlined.Check
                                            },
                                            contentDescription = if (msg.readAtMillis != null) "Okundu" else "Gönderildi",
                                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Hızlı emoji barı + metin girişi
            Surface(
                color = Color(0xFF21172F),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color(0xFF493458))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        items(QUICK_EMOJIS) { emoji ->
                            Surface(
                                onClick = { inputText += emoji },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text(
                                    text = emoji,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { if (it.length <= 500) inputText = it },
                            placeholder = { Text("Mesaj veya emoji yaz…") },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("direct_chat_input")
                        )
                        IconButton(
                            onClick = {
                                val message = inputText.trim()
                                if (message.isNotEmpty() && !isSending) {
                                    scope.launch {
                                        isSending = true
                                        try {
                                            if (onSendMessage(message)) inputText = ""
                                        } finally {
                                            isSending = false
                                        }
                                    }
                                }
                            },
                            enabled = inputText.isNotBlank() && !isSending,
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .testTag("direct_chat_send")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "Mesajı gönder",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsDialog(
    notifications: List<NotificationItem>,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
        title = { Text("Bildirimler") },
        text = {
            if (notifications.isEmpty()) {
                Text(
                    text = "Henüz bildirimin yok.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notifications, key = { it.id }) { item ->
                        Surface(
                            color = if (item.isRead) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = item.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onMarkAllRead()
                    onDismiss()
                },
                modifier = Modifier.testTag("notifications_mark_read_button")
            ) {
                Text("Tümünü okundu yap")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}

@Composable
private fun FriendAvatar(
    peer: UserProfile,
    isOnline: Boolean
) {
    Box(modifier = Modifier.size(48.dp)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        ) {
            if (!peer.avatarUri.isNullOrBlank()) {
                AsyncImage(
                    model = peer.avatarUri,
                    contentDescription = "${peer.username} profil fotoğrafı",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Person, contentDescription = null)
                }
            }
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.BottomEnd)
                    .background(KarsimaSuccess, CircleShape)
            )
        }
    }
}


/**
 * Chat opened from an encrypted, viewer-bound social actor reference.
 * This screen deliberately has no account UUID or legacy peer model.
 */
@Composable
fun ActorReferenceChatScreen(
    profile: PublicProfileDto?,
    messages: List<SocialActorMessageDto>,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onSendMessage: suspend (String) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Surface(
        color = Color(0xFF120F20),
        contentColor = Color.White,
        modifier = modifier.fillMaxSize().imePadding().testTag("joyo_actor_reference_chat_screen")
    ) {
        Column(
            modifier = Modifier.background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0xFF120F20), Color(0xFF1D142B), Color(0xFF120F20))
                )
            ).fillMaxSize()
        ) {
            Surface(color = Color(0xFF21172F), border = BorderStroke(1.dp, Color(0xFF493458))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("actor_chat_back")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.displayName ?: if (isLoading) "Profil yükleniyor..." else "JOYO üyesi",
                            style = MaterialTheme.typography.titleMedium)
                        Text("Güvenli sohbet", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onRefresh) { Text("Yenile") }
                }
            }
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading && messages.isEmpty()) {
                    item { KarsimaInfoCallout(title = "Sohbet yükleniyor", body = "Güvenli sohbet bağlantısı hazırlanıyor.") }
                } else if (messages.isEmpty()) {
                    item { KarsimaInfoCallout(title = "Yeni sohbet", body = "İlk mesajını göndererek sohbeti başlatabilirsin.") }
                }
                items(messages, key = { it.id }) { message ->
                    val mine = message.direction == "OUTGOING"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (mine) Color(0xFF75418D) else Color(0xFF292035),
                            shape = RoundedCornerShape(16.dp),
                            border = if (mine) null else BorderStroke(1.dp, Color(0xFF493458)),
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(message.body, color = Color(0xFFF0E8F5))
                                Text(message.createdAt.take(16).replace("T", " "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD2C4DB))
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= 500) inputText = it },
                    modifier = Modifier.weight(1f).testTag("actor_chat_input"),
                    placeholder = { Text("Mesaj yaz...") },
                    maxLines = 4
                )
                IconButton(
                    enabled = inputText.isNotBlank() && !isSending,
                    onClick = {
                        val body = inputText.trim()
                        if (body.isNotEmpty()) {
                            isSending = true
                            scope.launch {
                                if (onSendMessage(body)) inputText = ""
                                isSending = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("actor_chat_send")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Mesaj gönder")
                }
            }
        }
    }
}
