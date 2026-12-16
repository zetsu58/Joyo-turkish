package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backpack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.InventoryItemSummary
import com.example.domain.model.LevelCatalog
import com.example.domain.model.SoMatchStoreCatalog
import com.example.domain.model.StoreCatalogItem
import com.example.domain.model.StoreCurrency
import com.example.domain.model.UserEconomyProgress
import com.example.domain.model.WalletSummary
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner

private enum class StoreTabMode(val labelTr: String) {
    ALTIN("Altın Alanı"),
    PUAN("Puan Alanı"),
    CANTAM("Çantam")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreAndBagScreen(
    wallet: WalletSummary,
    economy: UserEconomyProgress,
    inventory: List<InventoryItemSummary>,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onPurchaseItem: (StoreCatalogItem) -> Unit,
    onEquipItem: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var activeMode by remember { mutableStateOf(StoreTabMode.ALTIN) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Market, Şanslı ID & Çantam") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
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
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bannerMessage != null) {
                item {
                    KarsimaMessageBanner(message = bannerMessage, isError = bannerIsError)
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Altın (Jeton)", style = MaterialTheme.typography.labelMedium)
                            Text("${wallet.coinBalance} Jeton", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Sanal Oyun Puanı", style = MaterialTheme.typography.labelMedium)
                            Text("${economy.gamePoints} Puan", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StoreTabMode.entries.forEach { tab ->
                        FilterChip(
                            selected = activeMode == tab,
                            onClick = { activeMode = tab },
                            label = { Text(tab.labelTr) },
                            modifier = Modifier.testTag("store_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            if (activeMode == StoreTabMode.CANTAM) {
                if (inventory.isEmpty()) {
                    item {
                        KarsimaInfoCallout(
                            title = "Çantan boş",
                            body = "Altın Alanı veya Puan Alanı'ndan avatar çerçevesi, taşıt, yüzük veya Şanslı ID edinebilirsin."
                        )
                    }
                } else {
                    items(inventory, key = { it.id }) { item ->
                        Surface(
                            color = Color(0xFF21172F),
                            contentColor = Color(0xFFF8F1FF),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                if (item.isEquipped) 2.dp else 1.dp,
                                if (item.isEquipped) Color(0xFFFFD479) else Color(0xFF574A63)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF21172F), Color(0xFF382747), Color(0xFF24182F))
                                        )
                                    )
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.emoji} ${item.title}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = buildString {
                                            append(item.category.labelTr)
                                            append(if (item.expiresAtMillis == null) " • Kalıcı" else " • Süreli")
                                            if (item.luckyIdValue != null) append(" • ID: ${item.luckyIdValue}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.isEquipped) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Kuşanıldı",
                                            tint = Color(0xFFFFD479)
                                        )
                                        Text(
                                            "KUŞANILDI",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color(0xFFFFDFA0)
                                        )
                                    }
                                } else {
                                    OutlinedButton(onClick = { onEquipItem(item.id) }) {
                                        Text("Kuşan")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val targetCurrency = if (activeMode == StoreTabMode.ALTIN) StoreCurrency.ALTIN else StoreCurrency.PUAN
                val catalog = SoMatchStoreCatalog.items.filter { it.currency == targetCurrency }
                items(catalog, key = { it.id }) { item ->
                    val owned = inventory.any { it.itemId == item.id }
                    val canAfford = if (item.currency == StoreCurrency.ALTIN) {
                        wallet.coinBalance >= item.price
                    } else {
                        economy.gamePoints >= item.price
                    }
                    Surface(
                        color = Color(0xFF21172F),
                        contentColor = Color(0xFFF8F1FF),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            if (owned) 1.dp else 1.5.dp,
                            when {
                                owned -> Color(0xFF756783)
                                canAfford -> Color(0xFFFFD479)
                                else -> Color(0xFF574A63)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF21172F), Color(0xFF352344), Color(0xFF24182F))
                                    )
                                )
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${item.emoji} ${item.title}", style = MaterialTheme.typography.titleMedium)
                                Surface(
                                    color = Color(0xFF49305F),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${item.category.labelTr} • ${if (item.durationDays == null) "Kalıcı" else "${item.durationDays} Gün"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFDFA0),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD0C4DA)
                                )
                            }
                            Button(
                                onClick = { onPurchaseItem(item) },
                                enabled = canAfford && !owned,
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text(
                                    text = when {
                                        owned -> "Çantada"
                                        item.currency == StoreCurrency.ALTIN -> "${item.price} Jeton"
                                        else -> "${item.price} Puan"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RichClubAndLevelsScreen(
    economy: UserEconomyProgress,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onToggleInvisibleEntry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isVip: Boolean = false,
    vipExpiresAtMillis: Long? = null
) {
    BackHandler(onBack = onBack)
    val currentTier = economy.richClubTier
    val nextTier = remember(economy.wealthXp) {
        LevelCatalog.richClubTiers.firstOrNull { it.requiredWealthXp > economy.wealthXp }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Parıltı & İhtişam Merkezi") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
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
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bannerMessage != null) {
                item {
                    KarsimaMessageBanner(message = bannerMessage, isError = bannerIsError)
                }
            }

            // Üçlü Seviye Özeti
            item {
                Surface(
                    color = Color(0xFF21172F),
                    contentColor = Color(0xFFF8F1FF),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF8B6AA8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rich_club_summary_card")
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF21172F), Color(0xFF49305F), Color(0xFF24172F))
                                )
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WorkspacePremium,
                                contentDescription = null,
                                tint = Color(0xFFFFD479),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                "Üçlü Seviye Statün",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = "Zenginlik Lv.${economy.wealthLevel} (${economy.wealthXp} XP)",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = "Karizma Lv.${economy.charmLevel} (${economy.charmXp} XP)",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            if (isVip) {
                                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(10.dp)) {
                                    val daysLeft = vipExpiresAtMillis?.let {
                                        ((it - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0L)
                                    }
                                    Text(
                                        text = if (daysLeft != null) "✨ JOYO PLUS aktif ($daysLeft gün)" else "✨ JOYO PLUS aktif",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (economy.luckyId != null) {
                                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "🍀 Şanslı ID: ${economy.luckyId}",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (nextTier != null) {
                            Text(
                                text = "Sonraki kademe (${nextTier.labelTr}) için kalan: ${(nextTier.requiredWealthXp - economy.wealthXp).coerceAtLeast(0L)} Zenginlik XP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (LevelCatalog.hasPermanentUsernameChange(economy.wealthXp)) {
                            Text(
                                text = "✓ Kalıcı isim değiştirme hakkın açık (Parıltı 3)",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFFFD479),
                                modifier = Modifier.testTag("permanent_username_change_unlocked")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Gizli Kişi Ayarları", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (LevelCatalog.hasHiddenIdentityMode(economy.wealthXp)) {
                                        "Açıkken odadaki diğer üyelere “Gizli Kişi” olarak görünürsün. Açık/kapalı ayarını odadan çıkmadan değiştirebilirsin; önce mikrofon koltuğundan inmen gerekir. Yeni kimlik, ses bağlantısı yenilendiğinde uygulanır."
                                    } else {
                                        "40.000 Zenginlik XP (İhtişam 1) seviyesinde açılır. Kilit açıldığında buradan istediğin zaman yönetebilirsin."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = economy.invisibleRoomEntry,
                                onCheckedChange = { onToggleInvisibleEntry() },
                                enabled = LevelCatalog.hasHiddenIdentityMode(economy.wealthXp)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Parıltı 1–10 & İhtişam 1–5",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(LevelCatalog.richClubTiers, key = { it.level }) { tier ->
                val unlocked = economy.wealthXp >= tier.requiredWealthXp
                val progress = (economy.wealthXp.toFloat() / tier.requiredWealthXp.toFloat()).coerceIn(0f, 1f)
                Surface(
                    color = when {
                        currentTier?.level == tier.level -> Color(0xFF49305F)
                        tier.isApex -> Color(0xFF30213F)
                        else -> Color(0xFF211A2C)
                    },
                    contentColor = Color(0xFFF8F1FF),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        if (currentTier?.level == tier.level) 2.dp else 1.dp,
                        when {
                            currentTier?.level == tier.level -> Color(0xFFFFD479)
                            unlocked -> Color(0xFF9B72C8)
                            else -> Color(0xFF574A63)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rich_club_tier_${tier.level}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${tier.labelTr}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (unlocked) "AÇIK ✓" else "${tier.requiredWealthXp} XP",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (unlocked) Color(0xFFFFD479) else Color(0xFFC8BBD3)
                            )
                        }
                        tier.unlockFeaturesTr.forEachIndexed { featureIndex, feature ->
                            Text(
                                text = "${if (unlocked) "✓" else "🔒"} $feature",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unlocked) Color(0xFFFFDFA0) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("rich_club_feature_${tier.level}_$featureIndex")
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }
            }
        }
    }
}
