package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.VoiceRoomParticipantDto
import com.example.data.remote.RoomModerationActionDto
import com.example.domain.model.ExtendedGiftCatalog
import com.example.domain.model.GiftCategory
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.GiftLeaderboardRow
import com.example.domain.model.GiftType
import com.example.domain.model.PkHistoryEntry
import com.example.domain.model.RoomAuthorityRole
import com.example.domain.model.RoomParticipantInfo
import com.example.domain.model.SpeakerRequestItem
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeakerQueueAndParticipantsSheet(
    room: VoiceRoomSummary,
    currentUserId: String,
    isHost: Boolean,
    isModerator: Boolean,
    speakerRequests: List<SpeakerRequestItem>,
    participants: List<RoomParticipantInfo>,
    remoteParticipants: List<VoiceRoomParticipantDto>? = null,
    seats: List<VoiceRoomSeat>,
    onReviewRequest: (String, Boolean) -> Unit,
    onSetRole: (String, String, RoomAuthorityRole) -> Unit,
    onDemoteSeat: (Int) -> Unit,
    onToggleMuteSeat: (Int) -> Unit,
    onKickOrBan: (String, String, Boolean, Boolean) -> Unit,
    onRemoteModeration: (String, String, Int?) -> Unit = { _, _, _ -> },
    onRemoteModerator: (String, Boolean) -> Unit = { _, _ -> },
    moderationActions: List<RoomModerationActionDto> = emptyList(),
    onUnbanRemote: (String) -> Unit = {},
    onRefreshModerationActions: () -> Unit = {},
    onReportParticipant: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(if (speakerRequests.isNotEmpty()) 0 else 1) }
    var pendingRemoteAction by remember { mutableStateOf<Triple<String, String, Int?>?>(null) }
    val canModerate = isHost || isModerator

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Katılımcılar & Mikrofon Sırası",
                style = MaterialTheme.typography.titleLarge
            )

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("İstekler (${speakerRequests.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Katılımcılar (${remoteParticipants?.size ?: participants.size})") }
                )
            }

            if (selectedTab == 0) {
                if (!canModerate) {
                    Text(
                        text = "Mikrofon istekleri yalnızca oda yöneticileri ve moderatörler tarafından görüntülenebilir.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (speakerRequests.isEmpty()) {
                    Text(
                        text = "Şu an bekleyen mikrofon / konuşmacı isteği yok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    speakerRequests.forEach { req ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${req.username}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (req.desiredSeatIndex != null) {
                                            "Koltuk #${req.desiredSeatIndex + 1} için izin istiyor"
                                        } else {
                                            "Uygun konuşmacı koltuğu istiyor"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canModerate) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = { onReviewRequest(req.id, false) },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("reject_speaker_${req.id}")
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Reddet", tint = MaterialTheme.colorScheme.error)
                                        }
                                        IconButton(
                                            onClick = { onReviewRequest(req.id, true) },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("approve_speaker_${req.id}")
                                        ) {
                                            Icon(Icons.Outlined.Check, contentDescription = "Onayla", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (remoteParticipants != null) {
                    if (remoteParticipants.isEmpty()) {
                        Text(
                            text = "Bu odada şu anda kayıtlı katılımcı görünmüyor.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        remoteParticipants.forEach { member ->
                            val roleLabel = when (member.role.uppercase()) {
                                "HOST" -> "Oda sahibi"
                                "MODERATOR" -> "Moderatör"
                                "SPEAKER" -> "Konuşmacı"
                                else -> "Dinleyici"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(member.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = buildString {
                                                    append(roleLabel)
                                                    if (member.seatIndex != null) append(" • Koltuk #${member.seatIndex + 1}")
                                                    if (member.isMuted) append(" • Susturuldu")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (member.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        when (member.role.uppercase()) {
                                            "HOST" -> Icon(Icons.Outlined.EmojiEvents, contentDescription = "Oda sahibi", tint = androidx.compose.ui.graphics.Color(0xFFFFC84D), modifier = Modifier.size(18.dp))
                                            "MODERATOR" -> Icon(Icons.Outlined.AdminPanelSettings, contentDescription = "Moderatör", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    val targetIsProtected = member.role.equals("HOST", true) ||
                                        (isModerator && !isHost && member.role.equals("MODERATOR", true))
                                    if (canModerate && member.role != "HOST" && !targetIsProtected &&
                                        member.displayName.isNotBlank() &&
                                        member.participantKey.isNotBlank()
                                    ) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FilterChip(
                                                selected = member.isMuted,
                                                onClick = { onRemoteModeration(member.participantKey, if (member.isMuted) "UNMUTE" else "MUTE", null) },
                                                label = { Text(if (member.isMuted) "Sesi Aç" else "Sustur") },
                                                leadingIcon = { Icon(if (member.isMuted) Icons.Outlined.Mic else Icons.Outlined.MicOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                modifier = Modifier.testTag("remote_mute_${member.participantKey.take(8)}")
                                            )
                                            FilterChip(
                                                selected = false,
                                                onClick = { pendingRemoteAction = Triple(member.participantKey, "KICK", null) },
                                                label = { Text("Odadan çıkar") },
                                                leadingIcon = { Icon(Icons.Outlined.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            )
                                            FilterChip(
                                                selected = false,
                                                onClick = { pendingRemoteAction = Triple(member.participantKey, "BAN", 24) },
                                                label = { Text("24 saat yasakla") },
                                                leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            )
                                            FilterChip(
                                                selected = false,
                                                onClick = { pendingRemoteAction = Triple(member.participantKey, "BAN", null) },
                                                label = { Text("Kalıcı yasakla") }
                                            )
                                            if (isHost) {
                                                FilterChip(
                                                    selected = member.role.equals("MODERATOR", true),
                                                    onClick = { onRemoteModerator(member.participantKey, !member.role.equals("MODERATOR", true)) },
                                                    label = { Text(if (member.role.equals("MODERATOR", true)) "Moderatörlüğü kaldır" else "Moderatör yap") },
                                                    leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (canModerate) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Moderasyon geçmişi", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = onRefreshModerationActions) { Text("Yenile") }
                        }
                        val activeBans = moderationActions.filter { action ->
                            action.action == "BAN" && action.revokedAt == null &&
                                (action.expiresAt == null || runCatching {
                                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).parse(action.expiresAt)?.after(Date()) == true
                                }.getOrDefault(false))
                        }
                        if (activeBans.isEmpty()) {
                            Text("Aktif yasak kaydı görünmüyor.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            activeBans.forEach { action ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Oda yasağı", style = MaterialTheme.typography.bodyMedium)
                                        Text(action.reason.ifBlank { action.expiresAt?.let { "Süreli yasak" } ?: "Kalıcı yasak" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onUnbanRemote(action.id) }) { Text("Yasağı kaldır") }
                                }
                            }
                        }
                    }
                } else if (participants.isEmpty()) {
                    Text(
                        text = "Aktif koltukta konuşmacı veya kayıtlı katılımcı yok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    participants.forEach { member ->
                        val seat = seats.firstOrNull { it.occupantId == member.userId }
                        val visibleUsername = if (member.isIdentityHidden) "Gizli Kişi" else member.username
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (!member.isIdentityHidden && member.role == RoomAuthorityRole.HOST) {
                                                Icon(
                                                    imageVector = Icons.Outlined.EmojiEvents,
                                                    contentDescription = "Oda lideri rozeti",
                                                    tint = androidx.compose.ui.graphics.Color(0xFFFFC84D),
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            if (!member.isIdentityHidden && member.role == RoomAuthorityRole.MODERATOR) {
                                                Icon(
                                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                                    contentDescription = "Moderatör rozeti",
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            if (!member.isIdentityHidden && member.isAgencyLeader && member.role != RoomAuthorityRole.HOST) {
                                                Icon(
                                                    imageVector = Icons.Outlined.EmojiEvents,
                                                    contentDescription = "Ajans lideri rozeti",
                                                    tint = androidx.compose.ui.graphics.Color(0xFFFFC84D),
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            if (!member.isIdentityHidden && member.isApprovedPublisher) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Mic,
                                                    contentDescription = "Yayıncı rozeti",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Text(
                                                text = "@$visibleUsername",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        val statusText = buildString {
                                            append(member.role.labelTr)
                                            if (seat != null) append(" • Koltuk #${seat.seatIndex + 1}")
                                            if (member.isBannedFromChat) append(" • Sohbet Engelli")
                                            if (member.isKicked) append(" • Odadan Çıkarıldı")
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (member.userId != currentUserId) {
                                        IconButton(
                                            onClick = { onReportParticipant(member.userId, visibleUsername) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Flag,
                                                contentDescription = "Kullanıcıyı şikayet et",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                if (canModerate && member.userId != room.hostId && member.userId != currentUserId) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (seat != null) {
                                            FilterChip(
                                                selected = seat.isMuted,
                                                onClick = { onToggleMuteSeat(seat.seatIndex) },
                                                label = { Text(if (seat.isMuted) "Sesi Aç" else "Sustur") },
                                                leadingIcon = { Icon(Icons.Outlined.MicOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            )
                                            FilterChip(
                                                selected = false,
                                                onClick = { onDemoteSeat(seat.seatIndex) },
                                                label = { Text("Dinleyici Yap") }
                                            )
                                        }
                                        if (isHost) {
                                            val isMod = member.role == RoomAuthorityRole.MODERATOR
                                            FilterChip(
                                                selected = isMod,
                                                onClick = {
                                                    onSetRole(
                                                        member.userId,
                                                        member.username,
                                                        if (isMod) RoomAuthorityRole.LISTENER else RoomAuthorityRole.MODERATOR
                                                    )
                                                },
                                                label = { Text(if (isMod) "Mod Al" else "Moderatör Yap") },
                                                leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            )
                                        }
                                        FilterChip(
                                            selected = member.isBannedFromChat,
                                            onClick = { onKickOrBan(member.userId, member.username, false, true) },
                                            label = { Text("Sohbet Ban") },
                                            leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        FilterChip(
                                            selected = member.isKicked,
                                            onClick = { onKickOrBan(member.userId, member.username, true, false) },
                                            label = { Text("Odadan At") },
                                            leadingIcon = { Icon(Icons.Outlined.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
    val pendingAction = pendingRemoteAction
    if (pendingAction != null) {
        val isBan = pendingAction.second == "BAN"
        AlertDialog(
            onDismissRequest = { pendingRemoteAction = null },
            title = { Text(if (isBan) "Oda yasağını onayla" else "Katılımcıyı odadan çıkar") },
            text = {
                Text(
                    when {
                        isBan && pendingAction.third == null -> "Bu katılımcı odadan kalıcı olarak çıkarılacak ve tekrar katılamayacak. Devam edilsin mi?"
                        isBan -> "Bu katılımcı 24 saat boyunca odaya katılamayacak. Devam edilsin mi?"
                        else -> "Katılımcı mevcut odadan çıkarılacak. Devam edilsin mi?"
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRemoteModeration(pendingAction.first, pendingAction.second, pendingAction.third)
                    pendingRemoteAction = null
                }) { Text(if (isBan) "Yasağı uygula" else "Odadan çıkar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoteAction = null }) { Text("Vazgeç") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoomGiftSheetWithLeaderboard(
    coinBalance: Long,
    seats: List<VoiceRoomSeat>,
    initialTarget: Pair<String, String>?,
    giftHistory: List<GiftHistoryEntry>,
    leaderboard: List<GiftLeaderboardRow>,
    canModerate: Boolean = false,
    onSendGift: (String, String, GiftType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf(GiftCategory.ALL) }

    val availableRecipients = remember(seats, initialTarget, canModerate) {
        val seated = seats.mapNotNull { s ->
            if (s.occupantId != null && s.occupantUsername != null) {
                s.occupantId to (if (s.isIdentityHidden) "Gizli Kişi" else s.occupantUsername)
            } else null
        }
        val base = if (initialTarget != null && seated.none { it.first == initialTarget.first }) {
            listOf(initialTarget) + seated
        } else seated
        base.distinctBy { it.first }
    }
    var selectedRecipient by remember(initialTarget, availableRecipients) {
        mutableStateOf(initialTarget ?: availableRecipients.firstOrNull())
    }

    val filteredGifts = remember(selectedCategory) {
        val all = ExtendedGiftCatalog.specs
        if (selectedCategory == GiftCategory.ALL) all else all.filter { it.category == selectedCategory }
    }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Oda Hediyeleri", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "$coinBalance Jeton",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Gönder") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Sıralama") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Geçmiş") })
            }

            when (activeTab) {
                0 -> {
                    if (availableRecipients.isNotEmpty()) {
                        Text("Alıcı Seç", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableRecipients.forEach { (uid, uname) ->
                                FilterChip(
                                    selected = selectedRecipient?.first == uid,
                                    onClick = { selectedRecipient = uid to uname },
                                    label = { Text("@$uname") }
                                )
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GiftCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.labelTr) }
                            )
                        }
                    }

                    filteredGifts.forEach { spec ->
                        val gift = spec.giftType
                        val canAfford = coinBalance >= gift.coinCost && selectedRecipient != null
                        Surface(
                            onClick = {
                                val target = selectedRecipient ?: return@Surface
                                onSendGift(target.first, target.second, gift)
                            },
                            enabled = canAfford,
                            color = if (canAfford) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (canAfford) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .testTag("room_gift_item_${gift.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${gift.emoji} ${gift.labelTr}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${spec.descriptionTr} (+${gift.diamondReward} Elmas • ${spec.animationStyleTr})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = if (canAfford) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(9.dp)
                                ) {
                                    Text(
                                        text = "${gift.coinCost} Jeton",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (canAfford) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (leaderboard.isEmpty()) {
                        Text(
                            text = "Bu odada henüz hediye gönderilmedi. İlk destekçi sen olabilirsin!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        leaderboard.forEachIndexed { idx, row ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("#${idx + 1} @${if (row.isIdentityHidden) "Gizli Kişi" else row.username}", style = MaterialTheme.typography.titleSmall)
                                    }
                                    Text(
                                        text = "${row.totalCoinsOrDiamonds} Jeton (${row.giftCount} hediye)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (giftHistory.isEmpty()) {
                        Text(
                            text = "Oda içi hediye geçmişi henüz boş.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        giftHistory.take(25).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.giftType.emoji} @${if (entry.isSenderIdentityHidden) "Gizli Kişi" else entry.senderUsername} → @${if (entry.isRecipientIdentityHidden) "Gizli Kişi" else entry.recipientUsername}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${entry.coinCost} Jeton • ${fmt.format(Date(entry.createdAtMillis))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun RoomRulesAndDetailsDialog(
    room: VoiceRoomSummary,
    isHostOrMod: Boolean,
    pkHistory: List<PkHistoryEntry>,
    onUpdateRules: (String) -> Unit,
    onRequestLiveKitSync: () -> Unit,
    onCloseRoom: () -> Unit,
    onDismiss: () -> Unit
) {
    var rulesDraft by remember(room.id, room.rulesText) { mutableStateOf(room.rulesText) }
    var confirmClose by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Oda Bilgileri, Kurallar & PK Geçmişi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Oda: ${room.title}", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Kategori: ${room.category.labelTr} • Seviye Lv.${room.roomLevel} • Koltuk: ${room.occupiedSeatsCount}/${room.seatCapacity}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (room.isRoomLocked) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        Text("Oda şu an kilitli (yalnızca onaylı konuşmacılar)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }

                HorizontalDivider()
                Text("Oda Kuralları", style = MaterialTheme.typography.labelLarge)
                if (isHostOrMod) {
                    OutlinedTextField(
                        value = rulesDraft,
                        onValueChange = { if (it.length <= 300) rulesDraft = it },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onUpdateRules(rulesDraft) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Kuralları Kaydet")
                    }
                } else {
                    Text(room.rulesText, style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider()
                OutlinedButton(
                    onClick = onRequestLiveKitSync,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("LiveKit Sunucu Yetki Kontrolü")
                }

                if (pkHistory.isNotEmpty()) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Son PK Geçmişi", style = MaterialTheme.typography.labelLarge)
                    }
                    pkHistory.take(5).forEach { pk ->
                        Text(
                            text = "• ${pk.mode.labelTr} (${pk.durationLabel}): ${pk.winnerSummaryTr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isHostOrMod) {
                    HorizontalDivider()
                    if (!confirmClose) {
                        OutlinedButton(
                            onClick = { confirmClose = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().testTag("close_room_trigger")
                        ) {
                            Icon(Icons.Outlined.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Odayı Kalıcı Olarak Kapat")
                        }
                    } else {
                        Button(
                            onClick = {
                                onDismiss()
                                onCloseRoom()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().testTag("confirm_close_room_button")
                        ) {
                            Text("Evet, Odayı Kapat")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}
