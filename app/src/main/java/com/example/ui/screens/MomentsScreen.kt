package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.FriendItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.MomentFilter
import com.example.domain.model.MomentPostItem
import com.example.domain.model.ReportReason
import com.example.data.remote.MomentCommentDto
import com.example.data.remote.PublicProfileDto
import com.example.domain.model.LevelCatalog
import com.example.domain.model.UserProfile
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.PublicProfileSummaryCard
import com.example.ui.theme.KarsimaCoral

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MomentsTab(
    currentUser: UserProfile,
    posts: List<MomentPostItem>,
    friends: List<FriendItem>,
    selectedFilter: MomentFilter,
    onSelectFilter: (MomentFilter) -> Unit,
    onPublishMoment: suspend (String, String?) -> Boolean,
    onToggleLike: (String) -> Unit,
    onAddComment: (String, String) -> Unit,
    comments: List<MomentCommentDto>,
    onLoadComments: (String) -> Unit,
    onDeleteMoment: (String) -> Unit,
    onReportMoment: (String, String, String) -> Unit,
    onRefreshMoments: () -> Unit,
    onOpenChatWithReference: (String) -> Unit,
    onAddFriendByReference: (String) -> Unit,
    onBlockActorByReference: (String) -> Unit,
    onReportActorByReference: (String, ReportReason, String) -> Unit,
    publicProfile: PublicProfileDto?,
    publicProfileLoading: Boolean,
    onOpenPublicProfile: (String) -> Unit,
    onDismissPublicProfile: () -> Unit,
    onEnterRoom: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showComposeDialog by remember { mutableStateOf(false) }
    var commentTargetId by remember { mutableStateOf<String?>(null) }
    var deleteTargetId by remember { mutableStateOf<String?>(null) }
    var reportTargetId by remember { mutableStateOf<String?>(null) }
    var reportActorTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        onRefreshMoments()
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(4 * 60 * 1000L)
                onRefreshMoments()
            }
        }
    }

    val friendIds = remember(friends) {
        friends.filter { it.status == FriendshipStatus.ACCEPTED }.map { it.peer.id }.toSet() + currentUser.id
    }

    val filteredPosts = remember(posts, selectedFilter, friendIds) {
        when (selectedFilter) {
            MomentFilter.POPULER -> posts.sortedByDescending { it.likesCount + it.commentsCount }
            MomentFilter.YENI -> posts.sortedByDescending { it.createdAtMillis }
            MomentFilter.TAKIP -> posts.filter { it.authorId in friendIds }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showComposeDialog = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.testTag("moments_compose_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Yeni Moment paylaş")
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
            item {
                Text(
                    text = "Momentler",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Sesli topluluk akışı — paylaş, beğen ve tek dokunuşla sohbete bağlan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MomentFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.labelTr) },
                            modifier = Modifier.testTag("moments_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredPosts.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "Henüz gönderi yok",
                        body = "Sağ alttaki + butonuna dokunarak ilk fotoğraf veya metin momentini paylaşabilirsin."
                    )
                }
            } else {
                items(filteredPosts, key = { it.id }) { post ->
                    MomentPostCard(
                        post = post,
                        isMine = post.authorId == currentUser.id,
                        onToggleLike = { onToggleLike(post.id) },
                        onComment = { commentTargetId = post.id; onLoadComments(post.id) },
                        onDelete = { deleteTargetId = post.id },
                        onReport = { reportTargetId = post.id },
                        onOpenChat = { onOpenChatWithReference(post.actorRef ?: post.authorId) },
                        hasActorReference = !post.actorRef.isNullOrBlank(),
                        onAddFriend = { post.actorRef?.let(onAddFriendByReference) },
                        onBlockActor = { post.actorRef?.let(onBlockActorByReference) },
                        onReportActor = { post.actorRef?.let { ref -> reportActorTarget = ref to (post.authorUsername ?: "JOYO üyesi") } },
                        onOpenProfile = { onOpenPublicProfile(post.actorRef ?: post.authorId) },
                        onEnterRoom = { post.activeRoomId?.let(onEnterRoom) }
                    )
                }
            }
        }
    }

    if (publicProfileLoading || publicProfile != null) {
        AlertDialog(
            onDismissRequest = onDismissPublicProfile,
            title = { Text("Kullanıcı Profili") },
            text = {
                if (publicProfileLoading) Text("Profil yükleniyor...")
                else publicProfile?.let { PublicProfileSummaryCard(profile = it) }
            },
            confirmButton = {
                TextButton(onClick = onDismissPublicProfile) { Text("Kapat") }
            }
        )
    }
    if (showComposeDialog) {
        ComposeMomentDialog(
            onDismiss = { showComposeDialog = false },
            onPublish = onPublishMoment
        )
    }
    deleteTargetId?.let { postId ->
        AlertDialog(onDismissRequest = { deleteTargetId = null }, title = { Text("Moment silinsin mi?") }, text = { Text("Bu paylaşım ve yorumları kalıcı olarak silinecek.") }, confirmButton = { Button(onClick = { onDeleteMoment(postId); deleteTargetId = null }) { Text("Sil") } }, dismissButton = { TextButton(onClick = { deleteTargetId = null }) { Text("Vazgeç") } })
    }
    reportActorTarget?.let { (actorRef, username) ->
        ReportUserDialog(
            targetUsername = username,
            onDismiss = { reportActorTarget = null },
            onSubmit = { reason, details ->
                onReportActorByReference(actorRef, reason, details)
                reportActorTarget = null
            }
        )
    }
    reportTargetId?.let { postId ->
        MomentReportDialog(
            onDismiss = { reportTargetId = null },
            onSubmit = { reason, details ->
                onReportMoment(postId, reason, details)
                reportTargetId = null
            }
        )
    }
    commentTargetId?.let { postId ->
        MomentCommentDialog(
            comments = comments,
            onDismiss = { commentTargetId = null },
            onSubmit = { body -> onAddComment(postId, body) },
            onOpenProfile = { reference -> onOpenPublicProfile(reference) },
            onAddFriend = onAddFriendByReference,
            onBlockActor = onBlockActorByReference
        )
    }
}

@Composable
private fun MomentPostCard(
    post: MomentPostItem,
    isMine: Boolean,
    onToggleLike: () -> Unit,
    onComment: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onOpenChat: () -> Unit,
    hasActorReference: Boolean,
    onAddFriend: () -> Unit,
    onBlockActor: () -> Unit,
    onReportActor: () -> Unit,
    onOpenProfile: () -> Unit,
    onEnterRoom: () -> Unit
) {
    val tierLabel = LevelCatalog.richClubTiers.firstOrNull { it.level == post.authorVipLevel }?.labelTr ?: "Yeni Üye"
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("moment_card_${post.id}")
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
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("@${post.authorUsername}", style = MaterialTheme.typography.titleMedium)
                        Surface(
                            color = Color(0xFF342444),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFFD7AE68))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WorkspacePremium,
                                    contentDescription = "JOYO seviye rozeti",
                                    tint = Color(0xFFFFD98E),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = tierLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFD98E)
                                )
                            }
                        }
                    }
                    Text(
                        text = post.authorCity,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isMine) {
                    TextButton(onClick = onDelete) { Text("Sil") }
                } else {
                    Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = onOpenProfile) { Text("Profili Gör") }
                    OutlinedButton(
                        onClick = onOpenChat,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("moment_chat_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Sohbet başlat",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sohbet")
                    }
                    if (hasActorReference) {
                        TextButton(onClick = onAddFriend) { Text("Arkadaş ekle") }
                        TextButton(onClick = onBlockActor) { Text("Engelle") }
                        TextButton(onClick = onReportActor) { Text("Kullanıcıyı şikayet et") }
                    }
                    TextButton(onClick = onReport) { Text("Şikayet") }
                    }
                }
            }

            Text(text = post.body, style = MaterialTheme.typography.bodyLarge)

            if (!post.photoUri.isNullOrBlank()) {
                AsyncImage(
                    model = post.photoUri,
                    contentDescription = "@${post.authorUsername} paylaşım fotoğrafı",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onToggleLike,
                        modifier = Modifier.testTag("moment_like_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (post.isLikedByMe) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Beğen",
                            tint = if (post.isLikedByMe) KarsimaCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${post.likesCount}")
                    }
                    TextButton(
                        onClick = onComment,
                        modifier = Modifier.testTag("moment_comment_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ModeComment,
                            contentDescription = "Yorumlar",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${post.commentsCount}")
                    }
                }

                if (!post.activeRoomId.isNullOrBlank()) {
                    Surface(
                        onClick = onEnterRoom,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("moment_join_room_${post.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MeetingRoom,
                                contentDescription = "Aktif odasına katıl",
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Odaya Katıl", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposeMomentDialog(
    onDismiss: () -> Unit,
    onPublish: suspend (String, String?) -> Boolean
) {
    var body by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }
    var isPublishing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        photoUri = uri?.toString()
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Yeni Moment Paylaş") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = body,
                    onValueChange = { if (it.length <= 400) body = it },
                    label = { Text("Neler oluyor?") },
                    placeholder = { Text("Şu an hangi sesli odadasın veya ne dinliyorsun?") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("moment_compose_input")
                )
                OutlinedButton(
                    onClick = {
                        pickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (photoUri == null) "Fotoğraf Ekle (İsteğe Bağlı)" else "Fotoğraf Seçildi ✓")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isPublishing) {
                        scope.launch {
                            isPublishing = true
                            try {
                                if (onPublish(body.trim(), photoUri)) onDismiss()
                            } finally {
                                isPublishing = false
                            }
                        }
                    }
                },
                enabled = !isPublishing && (body.trim().length >= 3 || photoUri != null),
                modifier = Modifier.testTag("moment_publish_button")
            ) {
                Text(if (isPublishing) "Paylaşılıyor…" else "Paylaş")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Vazgeç") }
        }
    )
}


@Composable
private fun MomentReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var reason by remember { mutableStateOf("INAPPROPRIATE_CONTENT") }
    var details by remember { mutableStateOf("") }
    val reasons = listOf(
        "INAPPROPRIATE_CONTENT" to "Uygunsuz içerik",
        "HARASSMENT" to "Taciz",
        "SPAM" to "Spam",
        "UNDERAGE_SUSPICION" to "Yaş şüphesi",
        "OTHER" to "Diğer"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Moment'i şikayet et") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Şikayet nedenini seç.")
                reasons.forEach { item ->
                    FilterChip(
                        selected = reason == item.first,
                        onClick = { reason = item.first },
                        label = { Text(item.second) }
                    )
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 450) details = it },
                    label = { Text("Açıklama (isteğe bağlı)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(reason, details.trim()) }) { Text("Şikayeti gönder") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

@Composable
private fun MomentCommentDialog(
    comments: List<MomentCommentDto>,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onAddFriend: (String) -> Unit,
    onBlockActor: (String) -> Unit
) {
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yorumlar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (comments.isEmpty()) {
                    Text("Henüz yorum yok. İlk yorumu sen yaz.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(comments, key = { it.id }) { comment ->
                            val actorRef = comment.actorRef
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "@${comment.username ?: "joyo_uyesi"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (!actorRef.isNullOrBlank()) {
                                        Row {
                                            TextButton(onClick = { onOpenProfile(actorRef) }) { Text("Profil") }
                                            TextButton(onClick = { onAddFriend(actorRef) }) { Text("Ekle") }
                                            TextButton(onClick = { onBlockActor(actorRef) }) { Text("Engelle") }
                                        }
                                    }
                                }
                                Text(comment.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { if (it.length <= 300) body = it },
                    label = { Text("Yorumun") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(body.trim()); onDismiss() }, enabled = body.trim().isNotEmpty()) {
                Text("Gönder")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

