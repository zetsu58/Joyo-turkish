package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.AgencyIncentiveSnapshotDto
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun AgencyIncentiveDashboard(
    snapshot: AgencyIncentiveSnapshotDto?,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("agency_incentive_dashboard"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Aylık ajans teşvikleri", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("P2 elmas hacmi + P3 aktif yayıncı performansı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.testTag("agency_incentive_refresh")) {
                if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Refresh, contentDescription = "Teşvik verilerini yenile")
            }
        }

        if (error != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(error, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (snapshot == null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ajans teşvik verisi yüklenmedi", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "P2 elmas teşviki, P3 aktif yayıncı teşviki ve tahmini hakediş sunucudan alınır. Veriler yüklenmeden örnek kazanç gösterilmez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            return
        }

        val diamonds = snapshot.eligibleDiamonds.toLongOrNull() ?: 0L
        val nextDiamonds = snapshot.p2NextTargetDiamonds?.toLongOrNull()
        val p2Progress = if (nextDiamonds != null && nextDiamonds > 0L) (diamonds.toDouble() / nextDiamonds).coerceIn(0.0, 1.0).toFloat() else 1f
        val nextPublisherTarget = snapshot.p3NextPublisherTarget
        val p3Progress = if (nextPublisherTarget != null && nextPublisherTarget > 0) (snapshot.activePublishers.toFloat() / nextPublisherTarget).coerceIn(0f, 1f) else 1f
        val combinedRate = snapshot.totalRatePercent

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dönem özeti", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(if (snapshot.isFinalized) "Kesinleşti" else "Tahmini", color = if (snapshot.isFinalized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelMedium)
                }
                Text("${snapshot.periodStartsAt.take(10)} – ${snapshot.periodEndsAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Uygun elmas", formatCount(snapshot.eligibleDiamonds), Modifier.weight(1f))
                    MetricTile("Aktif yayıncı", formatCount(snapshot.activePublishers.toString()), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("P2 oranı", "%${snapshot.p2RatePercent}", Modifier.weight(1f))
                    MetricTile("P3 oranı", "%${snapshot.p3RatePercent}", Modifier.weight(1f))
                    MetricTile("Toplam oran", "%$combinedRate", Modifier.weight(1f), highlight = true)
                }
            }
        }

        snapshot.activePublisherMinDiamonds?.let { minimum ->
            Text(
                "Aktif yayıncı tanımı: ay içinde en az ${formatCount(minimum)} uygun elmas üreten yayıncı. Bu kural geçici politika sürümüdür.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IncentiveProgressCard(
            title = "P2 • Elmas teşvik payı",
            currentValue = formatCount(snapshot.eligibleDiamonds),
            currentRate = "%${snapshot.p2RatePercent}",
            nextValue = snapshot.p2NextTargetDiamonds?.let(::formatCount),
            nextRate = snapshot.p2NextRatePercent?.let { "%$it" },
            progress = p2Progress,
            remaining = if (nextDiamonds != null && nextDiamonds > diamonds) formatCount((nextDiamonds - diamonds).toString()) + " elmas kaldı" else "Mevcut P2 hedefi tamamlandı"
        )

        IncentiveProgressCard(
            title = "P3 • Aktif yayıncı teşviki",
            currentValue = "${snapshot.activePublishers} yayıncı",
            currentRate = "%${snapshot.p3RatePercent}",
            nextValue = snapshot.p3NextPublisherTarget?.let { "$it yayıncı" },
            nextRate = snapshot.p3NextRatePercent?.let { "%$it" },
            progress = p3Progress,
            remaining = if (nextPublisherTarget != null && nextPublisherTarget > snapshot.activePublishers) "${nextPublisherTarget - snapshot.activePublishers} aktif yayıncı daha gerekli" else "Mevcut P3 hedefi tamamlandı"
        )

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tahmini ajans teşvik hakedişi", style = MaterialTheme.typography.titleMedium)
                Text(formatCount(snapshot.estimatedRewardDiamonds) + " elmas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                snapshot.estimatedRewardTry?.let {
                    Text("Yaklaşık ${formatTry(it)} TL", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    "P2 ve P3 ayrı hesaplanır; toplam oran uygun elmas matrahına uygulanır. Bu tutar yayıncı bonusu ve ajans komisyonundan ayrıdır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!snapshot.isFinalized) {
                    Text("Dönem kapanana kadar tutar değişebilir.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }

        snapshot.calculatedAt?.let { calculatedAt ->
            Text(
                "Son hesaplama: ${calculatedAt.replace('T', ' ').take(16)} • ${snapshot.periodTimeZone ?: "Türkiye saati"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (snapshot.usdTryRate != null || snapshot.diamondsPerUsd != null) {
            Text(
                "Hesaplama varsayımları: ${snapshot.diamondsPerUsd ?: "—"} elmas/USD • ${snapshot.usdTryRate?.let(::formatTry) ?: "—"} TL/USD",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Surface(
        modifier = modifier,
        color = if (highlight) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun IncentiveProgressCard(
    title: String,
    currentValue: String,
    currentRate: String,
    nextValue: String?,
    nextRate: String?,
    progress: Float,
    remaining: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(currentRate, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(currentValue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (nextValue != null && nextRate != null) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(nextRate, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(nextValue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth().height(8.dp))
            Text(remaining, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatCount(raw: String): String {
    val number = raw.toLongOrNull() ?: return raw
    return NumberFormat.getIntegerInstance(Locale("tr", "TR")).format(number)
}

private fun formatTry(value: Double): String =
    NumberFormat.getNumberInstance(Locale("tr", "TR")).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(value)
