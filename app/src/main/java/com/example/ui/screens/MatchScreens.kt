package com.example.ui.screens

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Videocam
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.CallMode
import com.example.domain.model.GenderFilter
import com.example.domain.model.LocationCatalog
import com.example.domain.model.MatchFilter
import com.example.domain.model.ReportReason
import com.example.domain.model.UserProfile
import com.example.domain.model.WalletSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.state.JoyoFeatureUiState
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMatchTab(
    profile: UserProfile,
    joyoState: JoyoFeatureUiState,
    onlineCount: Int,
    unreadNotificationsCount: Int,
    wallet: WalletSummary,
    onSelectMode: (CallMode) -> Unit,
    onUpdateFilter: (MatchFilter) -> Unit,
    onStartMatch: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Üst durum satırı: Joyo marka, çevrimiçi sayısı, jeton & bildirim
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Joyo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(KarsimaSuccess, CircleShape)
                    )
                    Text(
                        text = "$onlineCount kişi çevrimiçi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("home_online_count")
                    )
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
                            contentDescription = "Jeton cüzdanı ve VIP",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${wallet.coinBalance} Jeton" + if (wallet.isVip) " • VIP" else "",
                            style = MaterialTheme.typography.labelLarge
                        )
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

        if (joyoState.bannerMessage != null) {
            KarsimaMessageBanner(
                message = joyoState.bannerMessage,
                isError = joyoState.bannerIsError,
                testTag = "home_status_banner"
            )
        }

        if (joyoState.rateLimitSecondsLeft > 0) {
            KarsimaInfoCallout(
                title = "Kısa mola (${joyoState.rateLimitSecondsLeft} sn)",
                body = "Dakikada en fazla 20 geçiş yapılabilir. Kısa bekleme süresi bitince yeniden eşleşebilirsin."
            )
        }

        // Mod Seçimi: Görüntülü / Sesli
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Sohbet modu",
                    style = MaterialTheme.typography.titleMedium
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = joyoState.activeFilter.mode == CallMode.VIDEO,
                        onClick = { onSelectMode(CallMode.VIDEO) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("mode_video_button")
                    ) {
                        Text("Görüntülü")
                    }
                    SegmentedButton(
                        selected = joyoState.activeFilter.mode == CallMode.AUDIO,
                        onClick = { onSelectMode(CallMode.AUDIO) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Call,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("mode_audio_button")
                    ) {
                        Text("Sesli")
                    }
                }

                // Aktif filtre özeti + Filtre butonu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aktif filtreler",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Filtrele")
                    }
                }
            }
        }

        // Rozet / öncelik veya test kuyruğu bilgilendirmesi
        KarsimaInfoCallout(
            title = "Kafede yan masadaki sohbet hissi",
            body = buildString {
                if (profile.phoneVerified) {
                    append("Doğrulanmış rozetinle eşleşme önceliğin aktif. ")
                }
                append("Engellediğin veya şikayet ettiğin kişiler bir daha karşına çıkmaz. Şu an yerel test kuyruğu etkin (canlı WebRTC/TURN sunucusu bağlı değil).")
            }
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Tek elle erişim için alt yarıda büyük "Eşleş" CTA butonu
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
                imageVector = Icons.Outlined.Bolt,
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (joyoState.activeFilter.mode == CallMode.VIDEO) {
                    "Görüntülü eşleş"
                } else {
                    "Sesli eşleş"
                },
                style = MaterialTheme.typography.titleLarge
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
                Text("Eşleşme filtreleri", style = MaterialTheme.typography.titleLarge)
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
                        TextButton(onClick = onOpenWallet) {
                            Text("VIP'e bak")
                        }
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
    mode: CallMode,
    showRelaxSuggestion: Boolean,
    relaxNotice: String?,
    onRelaxFilters: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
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
                            imageVector = if (mode == CallMode.VIDEO) {
                                Icons.Outlined.Videocam
                            } else {
                                Icons.Outlined.GraphicEq
                            },
                            contentDescription = "Eşleşme aranıyor",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Text(
                    text = "Biri aranıyor…",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("searching_title")
                )
                Text(
                    text = "${mode.labelTr} sohbet kuyruğundasın • ${elapsedSeconds} sn",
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
                    text = "Görüşme sona erdi",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("call_ended_title")
                )
                Text(
                    text = "@${peer.username} (${peer.city}, ${peer.country}) ile sohbet tamamlandı.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (endReason == "RECONNECT_TIMEOUT") {
                    KarsimaMessageBanner(
                        message = "Bağlantı 10 saniye içinde yeniden kurulamadı.",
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
                                if (peer.phoneVerified) {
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
                    text = "Yeniden eşleş",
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
