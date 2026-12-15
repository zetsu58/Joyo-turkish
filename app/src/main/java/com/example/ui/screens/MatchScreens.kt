package com.example.ui.screens

import android.animation.ValueAnimator
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.domain.model.GenderFilter
import com.example.domain.model.LocationCatalog
import com.example.domain.model.MatchEntryMode
import com.example.domain.model.MatchFilter
import com.example.domain.model.ReportReason
import com.example.domain.model.UserEconomyProgress
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceVibe
import com.example.domain.model.WalletSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.state.JoyoFeatureUiState
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeMatchTab(
    profile: UserProfile,
    joyoState: JoyoFeatureUiState,
    economy: UserEconomyProgress,
    onlineCount: Int,
    liveRoomsCount: Int,
    unreadNotificationsCount: Int,
    wallet: WalletSummary,
    onSelectEntryMode: (MatchEntryMode) -> Unit,
    onSelectVibe: (VoiceVibe) -> Unit,
    onUpdateFilter: (MatchFilter) -> Unit,
    onStartMatch: () -> Unit,
    onOpenVoiceRooms: () -> Unit,
    onOpenBiometricCenter: () -> Unit,
    onOpenAgencyHub: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilterSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Üst durum satırı: Joyo Sesli, çevrimiçi sayısı, jeton/elmas & bildirim
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF9C6BCE), Color(0xFF4C326F))),
                            CircleShape
                        )
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    if (!profile.avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = profile.avatarUri,
                            contentDescription = "Profil fotoğrafı",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Joyo Sesli",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(KarsimaSuccess, CircleShape)
                        )
                        Text(
                            text = "$onlineCount kişi seste • $liveRoomsCount canlı oda",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("home_online_count")
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onOpenWallet,
                    shape = RoundedCornerShape(20.dp),
                    color = if (wallet.isVip) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_wallet_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WorkspacePremium,
                            contentDescription = "Jeton, elmas ve JOYO PLUS",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "${wallet.coinBalance} Jeton",
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (wallet.isVip) {
                                Text(
                                    text = "JOYO PLUS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_notifications_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationsCount > 0) {
                                Badge { Text(unreadNotificationsCount.toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Bildirimler"
                        )
                    }
                }
            }
        }

        Surface(
            onClick = onStartMatch,
            color = Color(0xFF20152F),
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, Color(0xFF5A3A70)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_hero_match_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF24153F), Color(0xFF60305E), Color(0xFF9A456B))
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        color = Color(0x33FFFFFF),
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Text(
                            "JOYO • SOSYAL KEŞİF",
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        text = "Yeni insanlarla\ntanışmaya hazır mısın?",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Sesli eşleşmeye katıl, canlı odaları keşfet ve yeni arkadaşlıklar kur.",
                        color = Color(0xFFEADDEC),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = Color(0xFFFFD479), modifier = Modifier.size(17.dp))
                        Text(
                            text = "Hemen eşleşmeye başla",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = Color(0x66FFFFFF), modifier = Modifier.size(34.dp))
                    }
                }
            }
        }

        if (joyoState.bannerMessage != null) {
            KarsimaMessageBanner(
                message = joyoState.bannerMessage,
                isError = joyoState.bannerIsError,
                testTag = "home_status_banner"
            )
        }

        if (joyoState.showInsufficientCoinPrompt) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "1v1 Sesli Arama için Jeton gerekli.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenWallet) { Text("Jeton Yükle") }
                }
            }
        }

        if (joyoState.rateLimitSecondsLeft > 0) {
            KarsimaInfoCallout(
                title = "Kısa mola (${joyoState.rateLimitSecondsLeft} sn)",
                body = "Dakikada en fazla 20 geçiş yapılabilir. Kısa bekleme süresi bitince yeniden eşleşebilirsin."
            )
        }

        // SoMatch 3 Eşleşme Modu Kartları: Rastgele Sesli / 1v1 Sesli Arama / Yazılı Sohbet
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Eşleşme Modu Seç", style = MaterialTheme.typography.titleMedium)
                MatchEntryMode.entries.forEach { mode ->
                    val selected = joyoState.matchEntryMode == mode
                    val badgeText = when (mode) {
                        MatchEntryMode.RASTGELE_SESLI -> "Ücretsiz"
                        MatchEntryMode.SESLI_ARAMA -> "20 Jeton/dk"
                        MatchEntryMode.YAZILI -> "Kalan: ${economy.dailyFreeTextMatchesLeft}/5"
                    }
                    Surface(
                        onClick = { onSelectEntryMode(mode) },
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("match_mode_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when (mode) {
                                        MatchEntryMode.RASTGELE_SESLI -> Icons.Outlined.GraphicEq
                                        MatchEntryMode.SESLI_ARAMA -> Icons.Outlined.PhoneInTalk
                                        MatchEntryMode.YAZILI -> Icons.Outlined.ChatBubbleOutline
                                    },
                                    contentDescription = mode.labelTr,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(mode.labelTr, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = mode.subtitleTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Biyometrik Rozet & Ajans Kayıt Hızlı Kartları
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = onOpenBiometricCenter,
                color = if (profile.biometricVerified) KarsimaSuccessContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 68.dp)
                    .testTag("home_biometric_card")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = "Biyometrik doğrulama",
                        tint = if (profile.biometricVerified) KarsimaSuccess else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (profile.biometricVerified) "Biyometrik Onaylı" else "Biyometrik Doğrula",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (profile.voiceVerified) "Ses imzası aktif" else "Ses & yüz rozeti al",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenAgencyHub,
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 68.dp)
                    .testTag("home_agency_card")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BusinessCenter,
                        contentDescription = "Ajansa kayıt ve yayıncı paneli",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Column {
                        Text(
                            text = "Ajans & Yayıncı",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = profile.hostStatus.labelTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Sesli Oda Keşfi (Xena / Somatch Tarzı)
        Surface(
            onClick = onOpenVoiceRooms,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_open_voice_rooms_card")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MeetingRoom,
                        contentDescription = "Canlı sesli odalar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "Sesli Sohbet Odaları ($liveRoomsCount aktif)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "8–48 kişilik mikrofon koltuklarına otur, PK kapışmalarına katıl ve hediye gönder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Somatch Tarzı Sesli Vibe Seçimi & Filtre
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
                Text(
                    text = "Sesli sohbet atmosferi (Somatch modu)",
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceVibe.entries.forEach { vibe ->
                        FilterChip(
                            selected = joyoState.activeFilter.vibe == vibe,
                            onClick = { onSelectVibe(vibe) },
                            label = { Text(vibe.labelTr) },
                            modifier = Modifier.testTag("vibe_chip_${vibe.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = joyoState.activeFilter.vibe.subtitleTr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Aktif sesli filtreler", style = MaterialTheme.typography.labelLarge)
                        val f = joyoState.activeFilter
                        Text(
                            text = "${f.genderFilter.labelTr} • ${f.country} / ${f.city} • ${f.minAge}-${f.maxAge} yaş",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("home_filter_summary")
                        )
                    }
                    TextButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_open_filter_button")
                    ) {
                        Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Filtrele")
                    }
                }
            }
        }

        // Büyük CTA butonu
        Button(
            onClick = onStartMatch,
            enabled = joyoState.rateLimitSecondsLeft == 0L,
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .testTag("home_match_button")
        ) {
            Icon(
                imageVector = when (joyoState.matchEntryMode) {
                    MatchEntryMode.YAZILI -> Icons.Outlined.ChatBubbleOutline
                    MatchEntryMode.SESLI_ARAMA -> Icons.Outlined.PhoneInTalk
                    MatchEntryMode.RASTGELE_SESLI -> Icons.Outlined.Mic
                },
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = when (joyoState.matchEntryMode) {
                    MatchEntryMode.RASTGELE_SESLI -> "Rastgele sesli eşleş"
                    MatchEntryMode.SESLI_ARAMA -> "1v1 Sesli Arama başlat (20 Jeton)"
                    MatchEntryMode.YAZILI -> "Yazılı sohbet eşleş"
                },
                style = MaterialTheme.typography.titleMedium
            )
        }
    }

    if (showFilterSheet) {
        MatchFilterBottomSheet(
            currentFilter = joyoState.activeFilter,
            isVip = wallet.isVip,
            onDismiss = { showFilterSheet = false },
            onApply = { updated ->
                onUpdateFilter(updated)
                showFilterSheet = false
            },
            onOpenWallet = {
                showFilterSheet = false
                onOpenWallet()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MatchFilterBottomSheet(
    currentFilter: MatchFilter,
    isVip: Boolean,
    onDismiss: () -> Unit,
    onApply: (MatchFilter) -> Unit,
    onOpenWallet: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var gender by remember(currentFilter) { mutableStateOf(currentFilter.genderFilter) }
    var country by remember(currentFilter) { mutableStateOf(currentFilter.country) }
    var city by remember(currentFilter) { mutableStateOf(currentFilter.city) }
    var ageRange by remember(currentFilter) {
        mutableStateOf(currentFilter.minAge.toFloat()..currentFilter.maxAge.toFloat())
    }

    val countries = remember { listOf("Hepsi") + LocationCatalog.countryCities.keys.toList() }
    val cities = remember(country) {
        if (country == "Hepsi") listOf("Hepsi")
        else listOf("Hepsi") + (LocationCatalog.countryCities[country] ?: emptyList())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Sesli eşleşme filtreleri", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Kapat")
                }
            }

            Text(
                text = "Karşılıklılık kuralı: Yalnızca iki tarafın filtresi de birbirini kapsadığında eşleşirsiniz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Cinsiyet tercihi", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GenderFilter.entries.forEach { option ->
                    FilterChip(
                        selected = gender == option,
                        onClick = { gender = option },
                        label = { Text(option.labelTr) },
                        modifier = Modifier.testTag("filter_gender_${option.name.lowercase()}")
                    )
                }
            }

            Text("Ülke", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                countries.forEach { item ->
                    FilterChip(
                        selected = country == item,
                        onClick = {
                            country = item
                            city = "Hepsi"
                        },
                        label = { Text(item) }
                    )
                }
            }

            if (country != "Hepsi") {
                Text("Şehir", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cities.forEach { item ->
                        FilterChip(
                            selected = city == item,
                            onClick = { city = item },
                            label = { Text(item) }
                        )
                    }
                }
            }

            Text(
                text = "Yaş aralığı: ${ageRange.start.toInt()} - ${ageRange.endInclusive.toInt()} yaş",
                style = MaterialTheme.typography.titleSmall
            )
            RangeSlider(
                value = ageRange,
                onValueChange = { ageRange = it },
                valueRange = 18f..65f
            )

            if (!isVip) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "VIP ile gelişmiş filtre önceliği kazan.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenWallet) { Text("VIP'e bak") }
                    }
                }
            }

            KarsimaPrimaryButton(
                text = "Filtreyi uygula",
                leadingIcon = Icons.Outlined.Tune,
                onClick = {
                    onApply(
                        currentFilter.copy(
                            genderFilter = gender,
                            country = country,
                            city = city,
                            minAge = ageRange.start.toInt(),
                            maxAge = ageRange.endInclusive.toInt()
                        )
                    )
                },
                testTag = "filter_apply_button"
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SearchingOverlayScreen(
    elapsedSeconds: Int,
    vibe: VoiceVibe,
    showRelaxSuggestion: Boolean,
    relaxNotice: String?,
    onRelaxFilters: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    val animatorsEnabled = !LocalInspectionMode.current &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled())
    val pulseScale = if (animatorsEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "search_pulse")
        infiniteTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        ).value
    } else {
        1f
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(148.dp)
                        .scale(pulseScale)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(96.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = "Sesli eşleşme aranıyor",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Text(
                    text = "Sesli eşleşme aranıyor…",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("searching_title")
                )
                Text(
                    text = "${vibe.labelTr} kuyruğundasın • ${elapsedSeconds} sn",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (relaxNotice != null) {
                    KarsimaMessageBanner(message = relaxNotice, isError = false)
                }

                if (showRelaxSuggestion) {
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
                            Text(
                                text = "Şu an az kişi var, filtreni gevşetmek ister misin?",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.testTag("searching_relax_prompt")
                            )
                            KarsimaPrimaryButton(
                                text = "Filtreyi gevşet",
                                onClick = onRelaxFilters,
                                testTag = "searching_relax_button"
                            )
                        }
                    }
                }

                KarsimaSecondaryButton(
                    text = "İptal",
                    leadingIcon = Icons.Outlined.Close,
                    onClick = onCancel,
                    testTag = "searching_cancel_button"
                )
            }
        }
    }
}

@Composable
fun CallEndedScreen(
    peer: UserProfile,
    sessionId: String?,
    endReason: String?,
    bannerMessage: String?,
    onAddFriend: (String) -> Unit,
    onSubmitReport: (String, ReportReason, String, String?) -> Unit,
    onMatchAgain: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackHome)
    var showReportDialog by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Sesli görüşme sona erdi",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("call_ended_title")
                )
                Text(
                    text = "@${peer.username} (${peer.city}, ${peer.country}) ile sesli sohbet tamamlandı.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (endReason == "RECONNECT_TIMEOUT") {
                    KarsimaMessageBanner(
                        message = "Ses bağlantısı 10 saniye içinde yeniden kurulamadı.",
                        isError = true
                    )
                }
                if (bannerMessage != null) {
                    KarsimaMessageBanner(message = bannerMessage, isError = false)
                }

                Surface(
                    color = KarsimaSuccessContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("@${peer.username}", style = MaterialTheme.typography.titleMedium)
                                if (peer.phoneVerified || peer.biometricVerified) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = "Doğrulanmış hesap",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (peer.bio.isNotBlank()) {
                                Text(
                                    text = peer.bio,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                KarsimaPrimaryButton(
                    text = "Yeniden sesli eşleş",
                    leadingIcon = Icons.Outlined.Refresh,
                    onClick = onMatchAgain,
                    testTag = "call_ended_rematch_button"
                )
                KarsimaSecondaryButton(
                    text = "Arkadaş ekle",
                    leadingIcon = Icons.Outlined.PersonAdd,
                    onClick = { onAddFriend(peer.id) },
                    testTag = "call_ended_add_friend_button"
                )
                KarsimaSecondaryButton(
                    text = "Şikayet et",
                    leadingIcon = Icons.Outlined.Flag,
                    onClick = { showReportDialog = true },
                    testTag = "call_ended_report_button"
                )
                TextButton(
                    onClick = onBackHome,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_ended_home_button")
                ) {
                    Text("Ana ekrana dön")
                }
            }
        }
    }

    if (showReportDialog) {
        ReportUserDialog(
            targetUsername = peer.username,
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, note ->
                showReportDialog = false
                onSubmitReport(peer.id, reason, note, sessionId)
            }
        )
    }
}
