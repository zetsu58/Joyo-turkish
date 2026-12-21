package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.local.StoredSessionState
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.HostStatus
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.MatchFilter
import com.example.domain.model.UserEconomyProgress
import com.example.domain.model.UserProfile
import com.example.domain.model.UserSettingsPreferences
import com.example.domain.model.WalletSummary
import com.example.domain.validation.AccountValidators
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.components.KvkkPolicyDialog
import com.example.ui.state.AccountUiState
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileAndSettingsTab(
    profile: UserProfile,
    sessionState: StoredSessionState,
    uiState: AccountUiState,
    settings: UserSettingsPreferences,
    wallet: WalletSummary,
    economy: UserEconomyProgress,
    blockedCount: Int,
    onEditProfile: () -> Unit,
    onOpenEmailVerification: () -> Unit,
    onUpdateSettings: (UserSettingsPreferences) -> Unit,
    onToggleHiddenIdentity: () -> Unit,
    onOpenBiometricCenter: () -> Unit,
    onOpenAgencyHub: () -> Unit,
    onOpenVoiceRooms: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenRichClub: () -> Unit,
    onOpenMissions: () -> Unit,
    onOpenMiniGames: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenModeratorPanel: () -> Unit,
    onOpenNotifications: () -> Unit,
    onRefreshSessionToken: () -> Unit,
    onFreezeAccount: () -> Unit,
    onDeleteAccount: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    friendsCount: Int = 0,
    pendingRequestsCount: Int = 0,
    onClearCache: () -> Unit = {},
    giftHistory: List<GiftHistoryEntry> = emptyList(),
    isAgencyLeader: Boolean = false
) {
    val context = LocalContext.current
    var showKvkkDialog by rememberSaveable { mutableStateOf(false) }
    var showHelpDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showFreezeDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    val ageYears = remember(profile.birthDateIso) {
        AccountValidators.parseBirthDate(profile.birthDateIso)?.let { (y, m, d) ->
            AccountValidators.calculateAgeYears(y, m, d)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Profilim",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (uiState.errorMessage != null) {
            KarsimaMessageBanner(message = uiState.errorMessage, isError = true)
        } else if (uiState.infoMessage != null) {
            KarsimaMessageBanner(message = uiState.infoMessage, isError = false)
        }

        // Profil Kartı
        Surface(
            color = Color(0xFF21172F),
            contentColor = Color.White,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, Color(0xFF624477)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_premium_summary_card")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF21172F), Color(0xFF352044), Color(0xFF24172F))
                        )
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "JOYO • ÜYE KARTI",
                            color = Color(0xFFD8B9F0),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            "Topluluğun bir parçasısın",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.WorkspacePremium,
                        contentDescription = "Joyo üye kartı",
                        tint = Color(0xFFFFD479),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(72.dp)
                            .border(
                                width = 2.dp,
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFFFFE2A3), Color(0xFF9B72C8), Color(0xFFFFD479))
                                ),
                                shape = CircleShape
                            )
                            .padding(3.dp)
                            .clip(CircleShape)
                    ) {
                        if (!profile.avatarUri.isNullOrBlank()) {
                            AsyncImage(
                                model = profile.avatarUri,
                                contentDescription = "Profil fotoğrafı",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = "Profil simgesi",
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "@${profile.username}",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.testTag("profile_summary_username")
                            )
                            if (profile.phoneVerified) {
                                Icon(
                                    imageVector = Icons.Outlined.Verified,
                                    contentDescription = "Doğrulanmış hesap rozeti",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                if (ageYears != null) append("$ageYears yaş • ")
                                append("${profile.city}, ${profile.country}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD8CDE2)
                        )
                        Text(
                            text = "${profile.gender.labelTr} • ${profile.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBFAFCB)
                        )
                    }
                }

                if (profile.bio.isNotBlank()) {
                    Text(text = profile.bio, style = MaterialTheme.typography.bodyLarge)
                }

                if (profile.interests.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        profile.interests.forEach { tag ->
                            AssistChip(
                                onClick = {},
                                enabled = false,
                                label = { Text(tag, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProfileStatusBadge(text = "Zenginlik Lv.${economy.wealthLevel}", verified = true)
                    ProfileStatusBadge(text = "Karizma Lv.${economy.charmLevel}", verified = true)
                    economy.richClubTier?.let { tier ->
                        ProfileStatusBadge(text = tier.labelTr, verified = true)
                    }
                    economy.luckyId?.let { id ->
                        ProfileStatusBadge(text = "Şanslı ID: $id", verified = true)
                    }
                    ProfileStatusBadge(
                        text = if (profile.emailVerified) "E-posta doğrulandı" else "E-posta doğrulanmadı",
                        verified = profile.emailVerified
                    )
                    if (profile.biometricVerified) {
                        ProfileStatusBadge(text = "Biyometrik Doğrulandı", verified = true)
                    }
                    if (profile.voiceVerified) {
                        ProfileStatusBadge(text = "Ses Doğrulandı", verified = true)
                    }
                    if (isAgencyLeader) {
                        AgencyRoleBadge(
                            icon = Icons.Outlined.WorkspacePremium,
                            background = Color(0xFFFFE2A3),
                            foreground = Color(0xFF694300),
                            contentDescription = "Ajans lideri rozeti"
                        )
                        AgencyRoleBadge(
                            text = "Coin Bank",
                            icon = Icons.Outlined.Storefront,
                            background = Color(0xFFFFD54F),
                            foreground = Color(0xFF553B00)
                        )
                    }
                    if (profile.hostStatus == HostStatus.APPROVED) {
                        AgencyRoleBadge(
                            icon = Icons.Outlined.Mic,
                            background = Color(0xFFE3D5FF),
                            foreground = Color(0xFF512A83),
                            contentDescription = "Yayıncı rozeti"
                        )
                    } else if (profile.hostStatus == HostStatus.PENDING) {
                        ProfileStatusBadge(text = "Ajans Başvurusu Bekliyor", verified = false)
                    }
                    if (profile.phoneVerified) {
                        ProfileStatusBadge(text = "Telefon doğrulandı", verified = true)
                    }
                    if (wallet.isVip) {
                        ProfileVipBadge()
                    }
                }

                // Sosyal İstatistik Özeti
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileMiniStat(
                        label = "Arkadaş",
                        value = friendsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMiniStat(
                        label = "İstek",
                        value = pendingRequestsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMiniStat(
                        label = "Engelli",
                        value = blockedCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Son Hediye Hareketleri
                val recentGiftHistory = remember(giftHistory) {
                    giftHistory.sortedByDescending { it.createdAtMillis }.take(4)
                }
                Surface(
                    color = Color(0xFF21172F),
                    contentColor = Color(0xFFF8F1FF),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF75558F)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_recent_gift_history")
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF21172F), Color(0xFF382747), Color(0xFF24182F))
                                )
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CardGiftcard,
                                contentDescription = null,
                                tint = Color(0xFFFFD479)
                            )
                            Text("Son Hediye Hareketleri", style = MaterialTheme.typography.titleSmall)
                        }
                        if (recentGiftHistory.isEmpty()) {
                            Text(
                                "Henüz hediye hareketi bulunmuyor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD0C4DA)
                            )
                        } else {
                            recentGiftHistory.forEach { gift ->
                                val sentByMe = gift.senderId == wallet.userId
                                val direction = if (sentByMe) "Gönderdin" else "Aldın"
                                val counterpart = if (sentByMe) gift.recipientUsername else gift.senderUsername
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${gift.giftType.emoji} $direction • @$counterpart",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            "${gift.coinCost} Jeton • ${gift.diamondReward} Elmas",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD0C4DA)
                                        )
                                    }
                                    Text(
                                        if (sentByMe) "GÖNDERİLDİ" else "ALINDI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFDFA0)
                                    )
                                }
                            }
                        }
                    }
                }

                KarsimaPrimaryButton(
                    text = "Profili düzenle",
                    leadingIcon = Icons.Outlined.Edit,
                    onClick = onEditProfile,
                    testTag = "settings_edit_profile_button"
                )
                if (!profile.emailVerified) {
                    KarsimaSecondaryButton(
                        text = "E-postayı doğrula",
                        leadingIcon = Icons.Outlined.MarkEmailRead,
                        onClick = onOpenEmailVerification,
                        testTag = "settings_verify_email_button"
                    )
                }
            }
        }

        // JOYO Araçları: Görevler, Market & Çantam, Parıltı & İhtişam, Mini Oyunlar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Joyo Ekonomi & Araçlar", style = MaterialTheme.typography.titleMedium)
                KarsimaSecondaryButton(
                    text = "Market, Şanslı ID & Çantam (${economy.gamePoints} Puan)",
                    leadingIcon = Icons.Outlined.Storefront,
                    onClick = onOpenStore,
                    testTag = "settings_store_button"
                )
                KarsimaSecondaryButton(
                    text = "Parıltı & İhtişam Merkezi (1–10 / 1–5)",
                    leadingIcon = Icons.Outlined.AutoAwesome,
                    onClick = onOpenRichClub,
                    testTag = "settings_rich_club_button"
                )
                KarsimaSecondaryButton(
                    text = "Görev Merkezi (Günlük Jeton & Haftalık Elmas)",
                    leadingIcon = Icons.Outlined.TaskAlt,
                    onClick = onOpenMissions,
                    testTag = "settings_missions_button"
                )
                KarsimaSecondaryButton(
                    text = "Oda Mini Oyunları (${economy.gamePoints} Puan)",
                    leadingIcon = Icons.Outlined.SportsEsports,
                    onClick = onOpenMiniGames,
                    testTag = "settings_minigames_button"
                )
            }
        }

        // Biyometri, Ajans, Sesli Odalar, Cüzdan ve Moderatör Paneli
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Üyelik, biyometri ve ajans", style = MaterialTheme.typography.titleMedium)
                KarsimaSecondaryButton(
                    text = if (profile.biometricVerified) {
                        "Biyometrik Doğrulama Merkezi (Onaylı)"
                    } else {
                        "Biyometrik Doğrulama Merkezi"
                    },
                    leadingIcon = Icons.Outlined.Fingerprint,
                    onClick = onOpenBiometricCenter,
                    testTag = "settings_biometric_button"
                )
                KarsimaSecondaryButton(
                    text = "Ajanslar ve Yayıncı Merkezi (${wallet.diamondBalance} Elmas)",
                    leadingIcon = Icons.Outlined.BusinessCenter,
                    onClick = onOpenAgencyHub,
                    testTag = "settings_agency_button"
                )
                KarsimaSecondaryButton(
                    text = "Canlı Sesli Odalar",
                    leadingIcon = Icons.Outlined.MeetingRoom,
                    onClick = onOpenVoiceRooms,
                    testTag = "settings_voice_rooms_button"
                )
                KarsimaSecondaryButton(
                    text = "Jeton cüzdanı ve JOYO PLUS (${wallet.coinBalance} jeton • ${wallet.diamondBalance} elmas)",
                    leadingIcon = Icons.Outlined.WorkspacePremium,
                    onClick = onOpenWallet,
                    testTag = "settings_wallet_button"
                )
                KarsimaSecondaryButton(
                    text = "Yönetici ve moderatör paneli",
                    leadingIcon = Icons.Outlined.AdminPanelSettings,
                    onClick = onOpenModeratorPanel,
                    testTag = "settings_moderator_button"
                )
                KarsimaSecondaryButton(
                    text = "Bildirim merkezi",
                    leadingIcon = Icons.Outlined.Notifications,
                    onClick = onOpenNotifications,
                    testTag = "settings_notifications_button"
                )
            }
        }

        // Eşleşme, Gizlilik ve Bildirim Tercihleri
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Eşleşme, gizlilik ve bildirimler", style = MaterialTheme.typography.titleMedium)
                KarsimaSecondaryButton(
                    text = "Varsayılan filtre tercihlerini düzenle",
                    leadingIcon = Icons.Outlined.Tune,
                    onClick = { showFilterSheet = true },
                    testTag = "settings_filter_button"
                )
                SettingSwitchRow(
                    title = "Çevrimiçi durumunu gizle",
                    subtitle = "Arkadaşların çevrimiçi olup olmadığını göremez",
                    checked = settings.hideOnlineStatus,
                    onCheckedChange = { onUpdateSettings(settings.copy(hideOnlineStatus = it)) },
                    testTag = "switch_hide_online"
                )
                SettingSwitchRow(
                    title = "Gizli Kişi modu",
                    subtitle = if (economy.wealthXp >= 40_000L) {
                        "Açıkken odada Gizli Kişi görünürsün. Odadan çıkmadan değiştirebilirsin; önce mikrofon koltuğundan in. Yeni kimlik ses bağlantısı yenilenince uygulanır."
                    } else {
                        "İhtişam 1 için 40.000 Zenginlik XP gerekir. Açıldığında odadaki diğer üyelere Gizli Kişi görünürsün."
                    },
                    checked = economy.invisibleRoomEntry,
                    onCheckedChange = { onToggleHiddenIdentity() },
                    testTag = "switch_hidden_identity"
                )
                Text("Gizlilik", style = MaterialTheme.typography.titleSmall)
                SettingSwitchRow(title = "Her yerde anonim ol", subtitle = "Desteklenen profil ve sosyal alanlarda anonim görünüm kullanılır.", checked = settings.anonymousEverywhere, onCheckedChange = { onUpdateSettings(settings.copy(anonymousEverywhere = it)) }, testTag = "privacy_anonymous_everywhere")
                SettingSwitchRow(title = "Sıralamada anonim ol", subtitle = "Liderlik tablolarında görünen adın gizlenir.", checked = settings.anonymousLeaderboard, onCheckedChange = { onUpdateSettings(settings.copy(anonymousLeaderboard = it)) }, testTag = "privacy_anonymous_leaderboard")
                SettingSwitchRow(title = "Odaya girişini gizle", subtitle = "Oda giriş duyurusunu gizleme tercihi; mevcut Gizli Kişi kimliğinin yerine geçmez.", checked = settings.invisibleRoomEntry, onCheckedChange = { onUpdateSettings(settings.copy(invisibleRoomEntry = it)) }, testTag = "privacy_invisible_room_entry")
                SettingSwitchRow(title = "Kazanan bildirimini gizle", subtitle = "Kazanan duyurularında adının gösterilmesini kapatır.", checked = settings.hideWinnerNotifications, onCheckedChange = { onUpdateSettings(settings.copy(hideWinnerNotifications = it)) }, testTag = "privacy_hide_winner")
                SettingSwitchRow(title = "Profilini ve fotoğrafını koru", subtitle = "Profil koruma tercihini kaydeder; tüm cihazlarda ekran görüntüsünü engellemez.", checked = settings.protectProfile, onCheckedChange = { onUpdateSettings(settings.copy(protectProfile = it)) }, testTag = "privacy_protect_profile")
                SettingSwitchRow(title = "Yaşını gizle", subtitle = "Yaşının herkese açık profil alanlarında gösterilmemesini tercih eder.", checked = settings.hideAge, onCheckedChange = { onUpdateSettings(settings.copy(hideAge = it)) }, testTag = "privacy_hide_age")
                SettingSwitchRow(title = "Mesaj dolaşımı", subtitle = "Mesajların bulut üzerinden eşitlenmesine izin verir.", checked = settings.messageCloudSyncEnabled, onCheckedChange = { onUpdateSettings(settings.copy(messageCloudSyncEnabled = it)) }, testTag = "privacy_message_cloud_sync")
                SettingSwitchRow(title = "Cazibe seviyesini gizle", subtitle = "Cazibe seviyesinin herkese açık alanlarda gösterilmesini kapatır.", checked = settings.hideCharmLevel, onCheckedChange = { onUpdateSettings(settings.copy(hideCharmLevel = it)) }, testTag = "privacy_hide_charm")
                SettingSwitchRow(title = "Yayıncı simgesini gizle", subtitle = "Yayıncı rozetinin profil ve mini kartlarda gösterilmesini kapatır.", checked = settings.hidePublisherBadge, onCheckedChange = { onUpdateSettings(settings.copy(hidePublisherBadge = it)) }, testTag = "privacy_hide_publisher")
                SettingSwitchRow(title = "Görüntüleme kaydını gizle", subtitle = "Profil görüntüleme geçmişi için gizlilik tercihi.", checked = settings.hideProfileViewHistory, onCheckedChange = { onUpdateSettings(settings.copy(hideProfileViewHistory = it)) }, testTag = "privacy_hide_view_history")
                SettingSwitchRow(title = "Merhaba de seçeneğini kapat", subtitle = "Diğer kullanıcıların hızlı selam gönderme seçeneğini kapatır.", checked = settings.disableGreeting, onCheckedChange = { onUpdateSettings(settings.copy(disableGreeting = it)) }, testTag = "privacy_disable_greeting")
                SettingSwitchRow(
                    title = "Görüşmede ekran görüntüsü koruması",
                    subtitle = "Görüşme sırasında ekran kaydını uygulama içinde kısıtlar",
                    checked = settings.blockScreenshotsInCall,
                    onCheckedChange = { onUpdateSettings(settings.copy(blockScreenshotsInCall = it)) },
                    testTag = "switch_block_screenshots"
                )
                SettingSwitchRow(
                    title = "Otomatik ses güvenlik denetimi",
                    subtitle = "Uygunsuz ses veya hakaret tespitinde görüşmeyi sonlandırır",
                    checked = settings.autoSafetyModerationEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoSafetyModerationEnabled = it)) },
                    testTag = "switch_auto_safety"
                )
                SettingSwitchRow(
                    title = "Biyometrik uygulama kilidi",
                    subtitle = "Joyo açılışında cihaz biyometrisi (parmak izi / yüz) ister",
                    checked = settings.biometricAppLockEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(biometricAppLockEnabled = it)) },
                    testTag = "switch_biometric_lock"
                )
                SettingSwitchRow(
                    title = "Gürültü engelleme (HD Ses)",
                    subtitle = "Sesli görüşme ve odalarda arka plan gürültüsünü filtreler",
                    checked = settings.voiceNoiseSuppressionEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(voiceNoiseSuppressionEnabled = it)) },
                    testTag = "switch_noise_suppression"
                )
                SettingSwitchRow(
                    title = "Arkadaşlık isteği bildirimleri",
                    subtitle = "Yeni istek geldiğinde bildirim göster",
                    checked = settings.notificationsFriendRequests,
                    onCheckedChange = { onUpdateSettings(settings.copy(notificationsFriendRequests = it)) }
                )
                SettingSwitchRow(
                    title = "Mesaj bildirimleri",
                    subtitle = "Arkadaşlarından gelen mesajları bildir",
                    checked = settings.notificationsMessages,
                    onCheckedChange = { onUpdateSettings(settings.copy(notificationsMessages = it)) }
                )
                KarsimaSecondaryButton(
                    text = "Engellenenler listesi ($blockedCount)",
                    leadingIcon = Icons.Outlined.Block,
                    onClick = onOpenBlockedUsers,
                    testTag = "settings_blocked_users_button"
                )
            }
        }

        // Görünüm (Tema), Ses & 7 Dil Tercihi
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Görünüm, ses ve dil", style = MaterialTheme.typography.titleMedium)
                }
                Text("Tema modu", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                            label = { Text(mode.labelTr) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Uygulama dili", style = MaterialTheme.typography.labelLarge)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.languageCode.equals(lang.code, ignoreCase = true),
                            onClick = { onUpdateSettings(settings.copy(languageCode = lang.code)) },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }

                SettingSwitchRow(
                    title = "Uygulama ve oda ses efektleri",
                    subtitle = "Hediye, bildirim ve geçiş seslerini aç/kapat",
                    checked = settings.soundEffectsEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(soundEffectsEnabled = it)) },
                    testTag = "switch_sound_effects"
                )
            }
        }

        // Güvenlik, İzinler ve Yardım
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Güvenlik, izinler ve destek", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Tek cihaz oturumu aktif • Cihaz: ${sessionState.deviceId.take(16)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Mikrofon (sesli sohbet): ${if (micGranted) "Açık" else "Kapalı"} • Kamera (yalnızca biyometrik selfie): ${if (cameraGranted) "Açık" else "İsteğe bağlı"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                KarsimaSecondaryButton(
                    text = "Erişim jetonunu yenile",
                    leadingIcon = Icons.Outlined.Refresh,
                    onClick = onRefreshSessionToken,
                    testTag = "settings_refresh_token_button"
                )
                KarsimaSecondaryButton(
                    text = "Uygulama izin ayarlarını aç",
                    leadingIcon = Icons.Outlined.Settings,
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    }
                )
                KarsimaSecondaryButton(
                    text = "Yardım ve güvenlik merkezi",
                    leadingIcon = Icons.AutoMirrored.Outlined.HelpOutline,
                    onClick = { showHelpDialog = true }
                )
                KarsimaSecondaryButton(
                    text = "KVKK ve topluluk kuralları",
                    leadingIcon = Icons.Outlined.Policy,
                    onClick = { showKvkkDialog = true }
                )
                KarsimaSecondaryButton(
                    text = "Uygulama önbelleğini temizle",
                    leadingIcon = Icons.Outlined.CleaningServices,
                    onClick = onClearCache,
                    testTag = "settings_clear_cache_button"
                )
                KarsimaSecondaryButton(
                    text = "Hakkında, Gizlilik & Koşullar",
                    leadingIcon = Icons.Outlined.Info,
                    onClick = { showAboutDialog = true },
                    testTag = "settings_about_button"
                )
            }
        }

        // Hesap İşlemleri
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Hesap işlemleri", style = MaterialTheme.typography.titleMedium)
                KarsimaSecondaryButton(
                    text = "Çıkış yap",
                    leadingIcon = Icons.AutoMirrored.Outlined.Logout,
                    onClick = onLogout,
                    testTag = "settings_logout_button"
                )
                KarsimaSecondaryButton(
                    text = "Hesabı dondur",
                    leadingIcon = Icons.Outlined.AcUnit,
                    onClick = { showFreezeDialog = true },
                    testTag = "settings_freeze_button"
                )
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_delete_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Hesabı sil", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showFilterSheet) {
        MatchFilterBottomSheet(
            currentFilter = settings.defaultFilter,
            isVip = wallet.isVip,
            onDismiss = { showFilterSheet = false },
            onApply = { updated: MatchFilter ->
                showFilterSheet = false
                onUpdateSettings(settings.copy(defaultFilter = updated))
            },
            onOpenWallet = {
                showFilterSheet = false
                onOpenWallet()
            }
        )
    }

    if (showKvkkDialog) {
        KvkkPolicyDialog(onDismiss = { showKvkkDialog = false })
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Yardım ve güvenlik") },
            text = {
                Text(
                    "Görüşme sırasında rahatsız edici bir durum yaşarsan tek dokunuşla \"Sonraki\" butonuna basabilir veya \"Şikayet et\" ile kişiyi bildirebilirsin. Şikayet ettiğin kişi bir daha karşına çıkmaz; reşit olmayan şüphesi en yüksek öncelikle incelenir.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("Tamam") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            title = { Text("Joyo Hakkında & Politikalar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sürüm: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Joyo yalnızca 18+ yetişkin kullanıcılar için tasarlanmış sesli sohbet, oda ve sosyal topluluk platformudur. Reklam SDK'sı içermez; medya seçiminde sıfır izinli Fotoğraf Seçici (Photo Picker) kullanılır.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Gizlilik Politikası ve Kullanım Koşulları: Kişisel veriler yalnızca oturum güvenliği, +18 yaş doğrulama ve topluluk güvenliği için işlenir. Hesap silme talebinde veriler 30 gün içinde kalıcı olarak temizlenir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Kapat") }
            }
        )
    }

    if (showFreezeDialog) {
        AlertDialog(
            onDismissRequest = { showFreezeDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Hesabı dondur", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Hesabını dondurduğunda profilin görünmez olur ve oturumun kapatılır. İstediğin zaman tekrar giriş yaparak hesabını açabilirsin.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFreezeDialog = false
                        onFreezeAccount()
                    },
                    modifier = Modifier.testTag("confirm_freeze_button")
                ) {
                    Text("Dondur")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFreezeDialog = false }) { Text("Vazgeç") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Hesabı sil", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Kişisel verilerin 30 gün içinde kalıcı olarak silinir. Güvenlik ve moderasyon amaçlı şikayet kayıtları kimliğinden arındırılarak anonim biçimde saklanır.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Hesabı sil", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun ProfileVipBadge() {
    Surface(
        color = Color(0xFF49305F),
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, Color(0xFFFFD479))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WorkspacePremium,
                contentDescription = "JOYO PLUS üyeliği",
                tint = Color(0xFFFFD479),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "JOYO PLUS",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFDFA0)
            )
        }
    }
}

@Composable
private fun AgencyRoleBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    background: Color,
    foreground: Color,
    contentDescription: String
) {
    Surface(
        color = background,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, foreground.copy(alpha = 0.28f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = foreground,
            modifier = Modifier.padding(7.dp).size(17.dp)
        )
    }
}

@Composable
private fun ProfileStatusBadge(
    text: String,
    verified: Boolean
) {
    Surface(
        color = if (verified) KarsimaSuccessContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (verified) KarsimaSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ProfileMiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
