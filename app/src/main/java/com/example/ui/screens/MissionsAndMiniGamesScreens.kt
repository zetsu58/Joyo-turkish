package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.MiniGameSpinResult
import com.example.domain.model.MiniGameType
import com.example.domain.model.MissionPeriod
import com.example.domain.model.MissionTaskItem
import com.example.domain.model.UserEconomyProgress
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.theme.KarsimaSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionCenterScreen(
    missions: List<MissionTaskItem>,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onClaimMission: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var selectedPeriod by remember { mutableStateOf(MissionPeriod.GUNLUK_COIN) }
    val filtered = remember(missions, selectedPeriod) {
        missions.filter { it.period == selectedPeriod }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Görev Merkezi") },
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
                val claimedCount = remember(missions) { missions.count { it.isClaimed } }
                val readyCount = remember(missions) { missions.count { it.isReadyToClaim && !it.isClaimed } }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tamamlanan: $claimedCount / ${missions.size}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Alınabilir ödül: $readyCount",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (readyCount > 0) KarsimaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MissionPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = { selectedPeriod = period },
                            label = { Text(period.labelTr) },
                            modifier = Modifier.testTag("mission_period_${period.name.lowercase()}")
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { task ->
                val progress = (task.currentCount.toFloat() / task.targetCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mission_card_${task.id}")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = task.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "+${task.rewardAmount} ${task.rewardUnitLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "İlerleme: ${task.currentCount} / ${task.targetCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            when {
                                task.isClaimed -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Alındı",
                                            tint = KarsimaSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("Alındı", color = KarsimaSuccess, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                task.isReadyToClaim -> {
                                    Button(
                                        onClick = { onClaimMission(task.id) },
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    ) {
                                        Text("Ödülü Al")
                                    }
                                }
                                else -> {
                                    Text(
                                        text = "Devam ediyor",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MiniGamesHubScreen(
    economy: UserEconomyProgress,
    lastResult: MiniGameSpinResult?,
    onPlayGame: (MiniGameType, String) -> Unit,
    onOpenPointStore: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var activeGame by remember { mutableStateOf<MiniGameType?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Oda Mini Oyunları") },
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
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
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
                            Text("Sanal Oyun Puanın", style = MaterialTheme.typography.labelMedium)
                            Text("${economy.gamePoints} Puan", style = MaterialTheme.typography.headlineSmall)
                            if (lastResult != null) {
                                val netDelta = lastResult.earnedPoints - lastResult.spentPoints
                                Text(
                                    text = "Son tur: ${if (netDelta >= 0) "+" else ""}$netDelta Puan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (lastResult.won) KarsimaSuccess else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        TextButton(onClick = onOpenPointStore) {
                            Text("Puan Alanı Mağazası")
                        }
                    }
                }
            }

            item {
                KarsimaInfoCallout(
                    title = "Yalnızca sanal puan eğlencesi",
                    body = "Tüm mini oyunlar nakde dönüştürülemeyen sanal Oyun Puanı kullanır. Kazandığın puanları Puan Alanı mağazasında çerçeve, taşıt ve Şanslı ID için harcayabilirsin."
                )
            }

            if (lastResult != null) {
                item {
                    KarsimaMessageBanner(
                        message = "${lastResult.game.emoji} ${lastResult.outcomeSummaryTr}",
                        isError = !lastResult.won
                    )
                }
            }

            items(MiniGameType.entries, key = { it.name }) { game ->
                Surface(
                    onClick = { activeGame = game },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("minigame_${game.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("${game.emoji} ${game.labelTr}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = game.subtitleTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { activeGame = game },
                            enabled = economy.gamePoints >= game.entryPoints,
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Text("Oyna (${game.entryPoints})")
                        }
                    }
                }
            }
        }
    }

    val currentGame = activeGame
    if (currentGame != null) {
        PlayMiniGameDialog(
            game = currentGame,
            availablePoints = economy.gamePoints,
            onDismiss = { activeGame = null },
            onPlayChoice = { choice ->
                activeGame = null
                onPlayGame(currentGame, choice)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayMiniGameDialog(
    game: MiniGameType,
    availablePoints: Long,
    onDismiss: () -> Unit,
    onPlayChoice: (String) -> Unit
) {
    val choices = remember(game) {
        when (game) {
            MiniGameType.GREEDY_CAT -> listOf("🐟 Balık (2x)", "🍗 Tavuk (3x)", "🥛 Süt (2x)")
            MiniGameType.ROCKET_CRASH -> listOf("🚀 1.8x Durdur", "🔥 2.5x Durdur", "🌟 4.0x Durdur")
            MiniGameType.GREEDY_DICE -> listOf("🎲 Çift Zar", "🎯 7 Üstü", "🔥 10 Üstü")
            MiniGameType.WHEEL_ROULETTE -> listOf("🔴 Kırmızı", "🔵 Mavi", "🟡 Altın Dilim")
            MiniGameType.LUCKY_LOTTERY -> listOf("🎟️ 07-19-42", "🍀 05-23-58", "⭐ 11-34-61")
            MiniGameType.FISHING -> listOf("🐠 Mercan", "🐡 Altın Balık", "🐋 Dev Balina")
            MiniGameType.SLOT_FUN -> listOf("🍒 Kiraz Turu", "🍋 Limon Turu", "🔔 Zil Turu")
            MiniGameType.PACHINKO -> listOf("🔮 Sol Kanal", "✨ Orta Kanal", "💎 Sağ Kanal")
            MiniGameType.LUDO -> listOf("♟️ Kırmızı Piyon", "💚 Yeşil Piyon", "💙 Mavi Piyon")
            MiniGameType.UEFA_QUIZ -> listOf("⚽ Ev Sahibi", "🤝 Beraberlik", "🏃 Deplasman")
        }
    }
    var selected by remember(game) { mutableStateOf(choices.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Outlined.SportsEsports, contentDescription = null) },
        title = { Text("${game.emoji} ${game.labelTr}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${game.subtitleTr}\nKatılım: ${game.entryPoints} Sanal Puan (Mevcut: $availablePoints)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    choices.forEach { option ->
                        FilterChip(
                            selected = selected == option,
                            onClick = { selected = option },
                            label = { Text(option) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPlayChoice(selected) },
                enabled = availablePoints >= game.entryPoints
            ) {
                Text("Turu Başlat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}
