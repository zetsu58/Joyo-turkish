package com.example.ui.screens

import androidx.activity.compose.BackHandler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.billing.BillingAvailability
import com.example.domain.model.CoinCatalog
import com.example.domain.model.CoinPackage
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.ModerationActionType
import com.example.domain.model.ModerationAuditEntry
import com.example.domain.model.ModerationStats
import com.example.domain.model.PlayBillingCatalog
import com.example.domain.model.PlayBillingProductSpec
import com.example.domain.model.ReportItem
import com.example.domain.model.ReportStatus
import com.example.domain.model.TransactionCategory
import com.example.domain.model.TransactionStatus
import com.example.domain.model.UserProfile
import com.example.domain.model.WalletSummary
import com.example.domain.model.WalletTransaction
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.theme.KarsimaErrorContainer
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModeratorPanelScreen(
    stats: ModerationStats?,
    reports: List<ReportItem>,
    searchedUsers: List<UserProfile>,
    auditEntries: List<ModerationAuditEntry>,
    onRefresh: (String) -> Unit,
    onApplyAction: (String?, String, ModerationActionType, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onRefresh("")
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Yönetici ve moderatör paneli") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mod_panel_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (stats != null) {
                item {
                    Text("Platform istatistikleri", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile("Toplam kullanıcı", stats.totalUsers.toString())
                        StatTile("Açık şikayet", stats.openReports.toString())
                        StatTile("18- altı kritik", stats.criticalUnderageReports.toString(), highlightError = stats.criticalUnderageReports > 0)
                        StatTile("Görüşme sayısı", stats.totalCallSessions.toString())
                        StatTile("Ort. eşleşme", "${String.format(Locale.US, "%.1f", stats.avgMatchWaitSeconds)} sn")
                        StatTile("Şikayet/görüşme", String.format(Locale.US, "%.2f", stats.reportPerCallRatio))
                    }
                }
            }

            item {
                Text(
                    text = "Öncelikli şikayet kuyruğu (${reports.count { it.status == ReportStatus.OPEN }} açık)",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (reports.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "Kuyruk temiz",
                        body = "Bekleyen şikayet kaydı yok."
                    )
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    val cardColor = if (report.isCriticalPriority && report.status == ReportStatus.OPEN) {
                        KarsimaErrorContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mod_report_card_${report.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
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
                                    if (report.isCriticalPriority) {
                                        Icon(
                                            imageVector = Icons.Outlined.Warning,
                                            contentDescription = "Kritik öncelik",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = report.reason.labelTr,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = report.status.labelTr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Şikayet edilen: @${report.targetUsername} • Bildiren: @${report.reporterUsername}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (report.note.isNotBlank()) {
                                Text(
                                    text = "Not: ${report.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (report.status == ReportStatus.OPEN) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ModerationActionType.entries.forEach { action ->
                                        OutlinedButton(
                                            onClick = {
                                                onApplyAction(
                                                    report.id,
                                                    report.targetId,
                                                    action,
                                                    "Şikayet incelemesi: ${report.reason.labelTr}"
                                                )
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("mod_action_${action.name.lowercase()}_${report.targetUsername}")
                                        ) {
                                            Text(action.labelTr, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Kullanıcı arama", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            onRefresh(it)
                        },
                        placeholder = { Text("Kullanıcı adı veya e-posta ara…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mod_user_search_input")
                    )
                }
            }

            items(searchedUsers.take(8), key = { it.id }) { user ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("@${user.username}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${user.email} • Durum: ${user.status.labelTr}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                onApplyAction(
                                    null,
                                    user.id,
                                    ModerationActionType.BAN_24H,
                                    "Yönetici araması üzerinden askıya alındı"
                                )
                            }
                        ) {
                            Text("24s askı")
                        }
                    }
                }
            }

            if (auditEntries.isNotEmpty()) {
                item {
                    Text("Son moderasyon işlemleri", style = MaterialTheme.typography.titleMedium)
                }
                items(auditEntries.take(10), key = { it.id }) { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "@${entry.targetUsername} → ${entry.action.labelTr}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = entry.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    highlightError: Boolean = false
) {
    Surface(
        color = if (highlightError) KarsimaErrorContainer else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = if (highlightError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletAndVipScreen(
    wallet: WalletSummary,
    transactions: List<WalletTransaction>,
    onPurchasePackage: (CoinPackage) -> Unit,
    onUpgradeVip: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    giftHistory: List<GiftHistoryEntry> = emptyList(),
    billingAvailability: BillingAvailability = BillingAvailability.Blocked("Google Play Billing kontrol ediliyor."),
    storePriceDisplays: Map<String, String> = emptyMap(),
    bannerMessage: String? = null,
    bannerIsError: Boolean = false,
    onDismissBanner: () -> Unit = {},
    onRequestPlayProduct: (PlayBillingProductSpec) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    var selectedCategory by remember { mutableStateOf(TransactionCategory.ALL) }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("tr")) }
    val vipDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("tr")) }

    val filteredTransactions = remember(transactions, selectedCategory) {
        if (selectedCategory == TransactionCategory.ALL) transactions
        else transactions.filter { TransactionCategory.fromTxType(it.type) == selectedCategory }
    }
    val sentGiftCoins = remember(giftHistory, wallet.userId) {
        giftHistory.filter { it.senderId == wallet.userId }.sumOf { it.coinCost }
    }
    val receivedGiftDiamonds = remember(giftHistory, wallet.userId) {
        giftHistory.filter { it.recipientId == wallet.userId }.sumOf { it.diamondReward }
    }
    val recentGiftHistory = remember(giftHistory) {
        giftHistory.sortedByDescending { it.createdAtMillis }.take(8)
    }
    val vipPlayPlans = remember { PlayBillingCatalog.products.filter { it.isVipSubscription } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Jeton cüzdanı ve JOYO PLUS") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("wallet_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (bannerMessage != null) {
                item {
                    KarsimaMessageBanner(
                        message = bannerMessage,
                        isError = bannerIsError,
                        onDismiss = onDismissBanner
                    )
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Mevcut bakiye", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${wallet.coinBalance} Jeton  •  ${wallet.diamondBalance} Elmas",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.testTag("wallet_balance_text")
                        )
                        val vipLine = if (wallet.isVip) {
                            val exp = wallet.vipExpiresAtMillis?.let { " • Bitiş: ${vipDateFmt.format(Date(it))}" } ?: ""
                            "JOYO PLUS aktif$exp — gelişmiş filtreler ve öncelikli eşleşme açık."
                        } else {
                            "Standart JOYO üyeliği"
                        }
                        Text(
                            text = vipLine,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Hediye Gelir / Harcama Özeti
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("wallet_gift_summary")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CardGiftcard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Hediye özeti", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.weight(1f))
                            Text("${giftHistory.size} hareket", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(
                                modifier = Modifier.weight(1f).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("GÖNDERİLEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$sentGiftCoins Jeton", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            }
                            Column(
                                modifier = Modifier.weight(1f).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("KAZANILAN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("+$receivedGiftDiamonds Elmas", style = MaterialTheme.typography.titleSmall, color = KarsimaSuccess)
                            }
                        }
                    }
                }
            }

            item {
                Text("Son hediye hareketleri", style = MaterialTheme.typography.titleMedium)
            }
            if (recentGiftHistory.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "Henüz hediye hareketi yok",
                        body = "Gönderdiğin veya aldığın hediyeler burada listelenecek."
                    )
                }
            } else {
                items(recentGiftHistory, key = { "wallet_gift_${it.id}" }) { gift ->
                    val sentByMe = gift.senderId == wallet.userId
                    val counterpart = if (sentByMe) gift.recipientUsername else gift.senderUsername
                    val directionLabel = if (sentByMe) "GÖNDERİLDİ" else "ALINDI"
                    val directionColor = if (sentByMe) MaterialTheme.colorScheme.error else KarsimaSuccess
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth().testTag("wallet_gift_${gift.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(gift.giftType.emoji, style = MaterialTheme.typography.headlineSmall)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = if (sentByMe) "Hediye gönderdin" else "Hediye aldın",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "@$counterpart • ${dateFmt.format(Date(gift.createdAtMillis))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(directionLabel, style = MaterialTheme.typography.labelSmall, color = directionColor)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (sentByMe) {
                                    Text("-${gift.coinCost} Jeton", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                                } else {
                                    Text("+${gift.diamondReward} Elmas", style = MaterialTheme.typography.labelLarge, color = KarsimaSuccess)
                                }
                            }
                        }
                    }
                }
            }

            // JOYO PLUS Üyelik Kartı (Google Play aboneliği)
            item {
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
                            Icon(
                                imageVector = Icons.Outlined.WorkspacePremium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("JOYO PLUS & JOYO PLUS+", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Gelişmiş sesli filtreleme, özel taç rozeti, öncelikli eşleşme ve JOYO PLUS hediye ayrıcalıkları. Reklam içermez.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!wallet.isVip) {
                            Text(
                                "JOYO PLUS üyeliği yerel jeton bakiyesiyle açılamaz. Yalnızca Google Play aboneliği doğrulandıktan sonra etkinleşir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        vipPlayPlans.forEach { plan ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(plan.title, style = MaterialTheme.typography.titleSmall)
                                        val localizedPrice = storePriceDisplays[plan.productId] ?: plan.fallbackPriceDisplayTr
                                        Text(
                                            text = "${plan.descriptionTr} • $localizedPrice",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onRequestPlayProduct(plan) },
                                        enabled = billingAvailability is BillingAvailability.Ready,
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    ) {
                                        Text("Play Abone")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                val billingTitle = when (billingAvailability) {
                    is BillingAvailability.Ready -> "Google Play Billing Hazır"
                    is BillingAvailability.Blocked -> "Google Play Billing Bağlantı Durumu"
                }
                val billingBody = when (billingAvailability) {
                    is BillingAvailability.Ready -> "Satın alımlar Play Store ve sunucu fiş doğrulaması üzerinden işlenir."
                    is BillingAvailability.Blocked -> billingAvailability.reasonTr
                }
                KarsimaInfoCallout(title = billingTitle, body = billingBody)
            }

            item {
                Text("Jeton paketleri", style = MaterialTheme.typography.titleMedium)
            }

            items(CoinCatalog.packages, key = { it.id }) { pack ->
                val playProduct = PlayBillingCatalog.products.firstOrNull {
                    !it.isVipSubscription && it.coinAmount == pack.coins
                }
                val localizedPrice = playProduct?.let { storePriceDisplays[it.productId] } ?: pack.priceDisplayTr
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(pack.title, style = MaterialTheme.typography.titleSmall)
                                Text(localizedPrice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Button(
                            onClick = { onPurchasePackage(pack) },
                            enabled = billingAvailability is BillingAvailability.Ready,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("wallet_buy_${pack.id}")
                        ) {
                            Text("Yükle")
                        }
                    }
                }
            }

            item {
                Text("İşlem geçmişi", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransactionCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.labelTr) }
                        )
                    }
                }
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "İşlem kaydı bulunamadı",
                        body = "Seçilen kategoriye ait cüzdan hareketi henüz yok."
                    )
                }
            } else {
                items(filteredTransactions.take(25), key = { it.id }) { tx ->
                    val txStatus = TransactionStatus.fromNameOrDefault(tx.status)
                    val statusBadgeColor = when (txStatus) {
                        TransactionStatus.COMPLETED -> KarsimaSuccessContainer
                        TransactionStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer
                        TransactionStatus.REJECTED, TransactionStatus.REVERSED -> KarsimaErrorContainer
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(tx.description, style = MaterialTheme.typography.bodyMedium)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = statusBadgeColor,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = txStatus.labelTr,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            append(dateFmt.format(Date(tx.createdAtMillis)))
                                            if (!tx.referenceCode.isNullOrBlank()) {
                                                append(" • #${tx.referenceCode.take(10)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val unit = if (tx.type.contains("DIAMOND", ignoreCase = true) || tx.type.contains("BONUS", ignoreCase = true)) "Elmas" else "Jeton"
                            Text(
                                text = (if (tx.amount >= 0) "+" else "") + "${tx.amount} $unit",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (tx.amount >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersScreen(
    blockedUsers: List<UserProfile>,
    onUnblock: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Engellenenler listesi") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("blocked_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (blockedUsers.isEmpty()) {
                item {
                    KarsimaInfoCallout(
                        title = "Engellediğin kimse yok",
                        body = "Görüşme içinde veya sonunda şikayet ettiğin/engellediğin kullanıcılar burada listelenir ve bir daha karşına çıkmaz."
                    )
                }
            } else {
                items(blockedUsers, key = { it.id }) { user ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Column {
                                    Text("@${user.username}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${user.city}, ${user.country}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onUnblock(user.actorRef ?: user.id) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("unblock_user_${user.username}")
                            ) {
                                Text("Engeli kaldır")
                            }
                        }
                    }
                }
            }
        }
    }
}