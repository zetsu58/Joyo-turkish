package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.remote.DiscoveryMatchDto
import com.example.data.remote.DiscoveryUserDto
import com.example.domain.model.ReportReason

@Composable
fun DiscoveryTab(
    users: List<DiscoveryUserDto>,
    matches: List<DiscoveryMatchDto>,
    isLoading: Boolean,
    error: String?,
    matchedActorRef: String?,
    matchedName: String?,
    onRefresh: () -> Unit,
    onLike: (String) -> Unit,
    onPass: (String) -> Unit,
    onBlock: (String) -> Unit,
    onReport: (String, ReportReason) -> Unit,
    onDismissMatch: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    val current = users.firstOrNull()
    var showBlockConfirmation by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var selectedReportReason by remember { mutableStateOf(ReportReason.OTHER) }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Yeni insanlarla tanış", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Karşılıklı beğeniyle eşleş.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.testTag("discovery_refresh")) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Keşfeti yenile")
            }
        }

        if (matches.isNotEmpty()) {
            Text("Son eşleşmeler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxWidth().height(92.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(matches.take(8), key = { it.actorRef }) { match ->
                    Surface(
                        onClick = { onOpenChat(match.actorRef) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(match.username?.takeIf { it.isNotBlank() } ?: "JOYO üyesi", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Text("Sohbeti aç", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        when {
            isLoading && current == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            current != null -> {
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("discovery_profile_card"),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(22.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier.size(104.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    current.username?.firstOrNull()?.uppercase() ?: "J",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(current.username?.takeIf { it.isNotBlank() } ?: "Gizli Kişi", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                current.age?.let { Text("  ·  $it", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            val location = listOf(current.city, current.country).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                            if (location.isNotBlank()) Text(location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (current.bio.isNotBlank()) Text(current.bio, style = MaterialTheme.typography.bodyLarge, maxLines = 5, overflow = TextOverflow.Ellipsis)
                            if (current.interests.isNotEmpty()) {
                                Text(current.interests.take(8).joinToString("  ·  "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = { onPass(current.actorRef) }, modifier = Modifier.weight(1f).testTag("discovery_pass")) {
                                Icon(Icons.Outlined.Close, contentDescription = null)
                                Text("  Geç")
                            }
                            Button(onClick = { onLike(current.actorRef) }, modifier = Modifier.weight(1f).testTag("discovery_like")) {
                                Icon(Icons.Outlined.Favorite, contentDescription = null)
                                Text("  Beğen")
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            TextButton(onClick = { showBlockConfirmation = true }) { Text("Engelle") }
                            TextButton(onClick = { showReportDialog = true }) { Text("Şikayet et") }
                        }
                    }
                }
            }
            error != null -> {
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text("Tekrar dene") }
                }
            }
            else -> {
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Şimdilik yeni profil yok.", style = MaterialTheme.typography.titleMedium)
                    Text("Daha sonra tekrar keşfedebilirsin.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text("Yenile") }
                }
            }
        }
    }

    if (showBlockConfirmation && current != null) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmation = false },
            title = { Text("Kullanıcıyı engelle?") },
            text = { Text("Bu profil keşfet akışından kaldırılacak ve karşılıklı etkileşimler kısıtlanacak.") },
            confirmButton = {
                TextButton(onClick = {
                    onBlock(current.actorRef)
                    showBlockConfirmation = false
                }) { Text("Engelle") }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmation = false }) { Text("Vazgeç") }
            }
        )
    }

    if (showReportDialog && current != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Profili şikayet et") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReportReason.entries.forEach { reason ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedReportReason == reason,
                                onClick = { selectedReportReason = reason }
                            )
                            Text(reason.labelTr)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onReport(current.actorRef, selectedReportReason)
                    showReportDialog = false
                }) { Text("Şikayeti gönder") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Vazgeç") }
            }
        )
    }

    if (matchedActorRef != null) {
        AlertDialog(
            onDismissRequest = onDismissMatch,
            title = { Text("Eşleşme gerçekleşti!") },
            text = { Text("${matchedName ?: "JOYO üyesi"} ile karşılıklı beğendiniz. Sohbete geçebilirsin.") },
            confirmButton = {
                TextButton(onClick = { onOpenChat(matchedActorRef) }) { Text("Sohbete geç") }
            },
            dismissButton = {
                TextButton(onClick = onDismissMatch) { Text("Daha sonra") }
            }
        )
    }
}
