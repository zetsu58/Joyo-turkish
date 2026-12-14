package com.example.data.billing

import com.example.data.local.ClaimedNonceEntity
import com.example.data.local.FeatureDao
import com.example.data.remote.KarsimaApiService
import com.example.data.remote.NetworkClient
import com.example.data.remote.PlayPurchaseVerifyRequestDto
import com.example.domain.model.PlayBillingCatalog
import com.example.domain.model.PlayBillingProductSpec
import com.example.domain.model.VipMembershipStatus
import java.util.UUID
import java.security.MessageDigest

sealed interface BillingAvailability {
    data object Ready : BillingAvailability
    data class Blocked(val reasonTr: String) : BillingAvailability
}

sealed interface PlayPurchaseOutcome {
    data class VerifiedAndApplied(
        val productId: String,
        val transactionId: String,
        val newCoinBalance: Long?,
        val vipStatus: VipMembershipStatus?
    ) : PlayPurchaseOutcome

    data class PendingVerification(val messageTr: String) : PlayPurchaseOutcome
    data class BlockedOrUnavailable(val reasonTr: String) : PlayPurchaseOutcome
    data class DuplicateIgnored(val reasonTr: String) : PlayPurchaseOutcome
}

/**
 * Google Play Billing entegrasyon sözleşmesi ve sunucu fiş doğrulama koordinatörü.
 * - Ürün kataloğunu Play Console SKU'larıyla eşler.
 * - Aynı purchaseToken/orderId için tekrar kredi yüklemesini engeller (idempotency).
 * - Sunucu (KARSIMA_API_BASE_URL) veya Play BillingClient SDK bağlı değilse sahte satın alma ONAYI üretmez.
 */
class PlayBillingCoordinator(
    private val featureDao: FeatureDao,
    private val apiService: KarsimaApiService?,
    private val packageName: String,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    fun getCatalog(): List<PlayBillingProductSpec> = PlayBillingCatalog.products

    fun checkBillingAvailability(): BillingAvailability {
        val baseStatus = NetworkClient.getConnectionStatus()
        return when (baseStatus) {
            is com.example.data.remote.BackendConnectionStatus.Unconfigured -> {
                BillingAvailability.Blocked(
                    "Google Play Billing SDK (Play Console SKU'ları) ve sunucu fiş doğrulama servisi (KARSIMA_API_BASE_URL) yapılandırılmadığı için gerçek mağaza ödemesi başlatılamaz."
                )
            }
            is com.example.data.remote.BackendConnectionStatus.Configured -> {
                BillingAvailability.Blocked(
                    "Google Play BillingClient SDK bağımlılığı ve Play Console ürün tanımları bağlanmadan satın alma akışı başlatılamaz."
                )
            }
        }
    }

    /**
     * Play Store satın alma akışından dönen token/sipariş bilgilerini doğrular.
     * Tekrarlanan purchaseToken değerlerini reddeder ve sunucu olmadan asla bakiye artırmaz.
     */
    suspend fun verifyAndAcknowledgePurchase(
        userId: String,
        productId: String,
        purchaseToken: String,
        orderId: String?
    ): PlayPurchaseOutcome {
        val cleanToken = purchaseToken.trim()
        if (cleanToken.isEmpty()) {
            return PlayPurchaseOutcome.BlockedOrUnavailable("Geçersiz satın alma jetonu.")
        }

        val tokenDigest = MessageDigest.getInstance("SHA-256").digest(cleanToken.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val nonceKey = "play_purchase:$tokenDigest"
        if (featureDao.getClaimedNonce(nonceKey) != null) {
            return PlayPurchaseOutcome.DuplicateIgnored(
                "Bu satın alma fişi daha önce işlendi (Yinelenen işlem koruması)."
            )
        }

        val service = apiService
            ?: return PlayPurchaseOutcome.BlockedOrUnavailable(
                "Sunucu adresi (KARSIMA_API_BASE_URL) yapılandırılmadığı için Play Store fişi doğrulanamıyor. İşlem bekletildi."
            )

        val response = runCatching {
            service.verifyPlayPurchase(
                idempotencyKey = orderId ?: UUID.randomUUID().toString(),
                body = PlayPurchaseVerifyRequestDto(
                    productId = productId,
                    purchaseToken = cleanToken,
                    orderId = orderId,
                    packageName = packageName
                )
            )
        }.getOrElse { err ->
            return PlayPurchaseOutcome.PendingVerification(
                "Sunucu doğrulamasına ulaşılamadı (${err.message ?: "ağ hatası"}). Fiş onaylanana kadar bakiye eklenmez."
            )
        }

        val body = response.body()
        if (!response.isSuccessful || body == null || !body.verified) {
            return PlayPurchaseOutcome.BlockedOrUnavailable(
                "Satın alma sunucu tarafından doğrulanamadı (HTTP ${response.code()})."
            )
        }

        featureDao.insertClaimedNonce(
            ClaimedNonceEntity(
                nonceKey = nonceKey,
                userId = userId,
                purpose = "PLAY_BILLING:$productId",
                createdAtMillis = clock()
            )
        )

        val vipStatus = body.vipTier?.let { tier ->
            VipMembershipStatus(
                tierCode = tier,
                labelTr = if (tier == "VIP_PLUS") "Joyo VIP Plus" else "Joyo VIP",
                isActive = true,
                expiresAtMillis = body.vipExpiresAtMillis,
                autoRenewing = true,
                billingSource = "PLAY_BILLING"
            )
        }

        return PlayPurchaseOutcome.VerifiedAndApplied(
            productId = productId,
            transactionId = body.transactionId,
            newCoinBalance = body.newCoinBalance,
            vipStatus = vipStatus
        )
    }
}
