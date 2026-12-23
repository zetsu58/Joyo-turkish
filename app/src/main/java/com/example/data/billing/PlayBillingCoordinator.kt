package com.example.data.billing

import android.content.Context
import android.app.Activity
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.PurchasesUpdatedListener
import java.util.concurrent.atomic.AtomicBoolean
import com.example.data.local.ClaimedNonceEntity
import com.example.data.local.FeatureDao
import com.example.data.remote.KarsimaApiService
import com.example.data.remote.NetworkClient
import com.example.data.remote.PlayPurchaseVerifyRequestDto
import com.example.domain.model.PlayBillingCatalog
import com.example.domain.model.PlayBillingProductSpec
import com.example.domain.model.VipMembershipStatus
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
 * - Tekrar fişleri sunucu idempotency kaydıyla güvenli işler; tüketim/onaylama hatalarında yeniden denemeye izin verir.
 * - Satın alma yalnızca Play Store ürün/fiyat kataloğu hazır ve backend yapılandırılmışsa başlatılır.
 * - Jeton/VIP bakiyesi yalnızca backend fiş doğrulamasından sonra güncellenir.
 */
class PlayBillingCoordinator(
    private val featureDao: FeatureDao,
    private val apiService: KarsimaApiService?,
    private val packageName: String,
    context: Context,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val billingConnected = AtomicBoolean(false)
    private val productQueryInFlight = AtomicBoolean(false)
    private val connectionInFlight = AtomicBoolean(false)
    @Volatile private var connectionError: String? = null
    @Volatile private var queriedProducts: Map<String, ProductDetails> = emptyMap()
    @Volatile private var purchaseUpdateHandler: ((List<Purchase>) -> Unit)? = null

    fun setPurchaseUpdateHandler(handler: (List<Purchase>) -> Unit) {
        purchaseUpdateHandler = handler
        queryExistingPurchases(BillingClient.ProductType.INAPP)
        queryExistingPurchases(BillingClient.ProductType.SUBS)
    }

    private val purchasesUpdatedListener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && !purchases.isNullOrEmpty()) {
            purchaseUpdateHandler?.invoke(purchases)
        }
        if (result.responseCode != BillingClient.BillingResponseCode.OK &&
            result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED
        ) {
            connectionError = "Google Play satın alma yanıtı: ${result.debugMessage}"
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    init {
        connectToPlayStore()
    }

    private fun connectToPlayStore() {
        if (billingClient.isReady || billingConnected.get()) return
        if (!connectionInFlight.compareAndSet(false, true)) return
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connectionInFlight.set(false)
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    billingConnected.set(true)
                    connectionError = null
                    queryStoreProducts()
                    queryExistingPurchases(BillingClient.ProductType.INAPP)
                    queryExistingPurchases(BillingClient.ProductType.SUBS)
                } else {
                    billingConnected.set(false)
                    connectionError = "Google Play bağlantısı kurulamadı: ${result.debugMessage}"
                }
            }

            override fun onBillingServiceDisconnected() {
                connectionInFlight.set(false)
                billingConnected.set(false)
                connectionError = "Google Play bağlantısı kesildi. Otomatik yeniden bağlantı bekleniyor."
            }
        })
    }

    private fun queryStoreProducts() {
        if (!billingClient.isReady) return
        if (!productQueryInFlight.compareAndSet(false, true)) return
        val products = PlayBillingCatalog.products.map { spec ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(spec.productId)
                .setProductType(
                    if (spec.isVipSubscription) BillingClient.ProductType.SUBS
                    else BillingClient.ProductType.INAPP
                )
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        billingClient.queryProductDetailsAsync(params) { result, response ->
            productQueryInFlight.set(false)
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                billingConnected.set(true)
                queriedProducts = response.productDetailsList.associateBy { it.productId }
                val missing = PlayBillingCatalog.products.map { it.productId }.filterNot(queriedProducts::containsKey)
                connectionError = if (missing.isEmpty()) null else
                    "Play Console'da bulunamayan ürün kimlikleri: ${missing.joinToString(", ")}"
            } else {
                billingConnected.set(false)
                connectionError = "Play Store ürünleri sorgulanamadı: ${result.debugMessage}"
            }
        }
    }

    fun getCatalog(): List<PlayBillingProductSpec> = PlayBillingCatalog.products

    private fun queryExistingPurchases(productType: String) {
        if (!billingClient.isReady) return
        val params = QueryPurchasesParams.newBuilder().setProductType(productType).build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases.isNotEmpty()) {
                purchaseUpdateHandler?.invoke(purchases)
            }
        }
    }

    fun launchPurchase(activity: Activity, userId: String, productId: String): BillingResult {
        if (!billingClient.isReady) {
            connectToPlayStore()
            return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.SERVICE_DISCONNECTED)
                .setDebugMessage("Google Play bağlantısı henüz hazır değil.")
                .build()
        }
        val spec = PlayBillingCatalog.products.firstOrNull { it.productId == productId }
            ?: return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.DEVELOPER_ERROR)
                .setDebugMessage("Bilinmeyen ürün kimliği.")
                .build()
        val details = queriedProducts[productId]
            ?: return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE)
                .setDebugMessage("Ürün Play Store kataloğunda bulunamadı.")
                .build()

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
        if (spec.isVipSubscription) {
            val offerToken = details.subscriptionOfferDetails
                ?.firstOrNull()
                ?.offerToken
                ?: return BillingResult.newBuilder()
                    .setResponseCode(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE)
                    .setDebugMessage("Abonelik için geçerli teklif bulunamadı.")
                    .build()
            productParams.setOfferToken(offerToken)
        } else {
            // Billing 9.2.1 multi-option one-time products require the eligible offer token.
            details.oneTimePurchaseOfferDetailsList
                ?.firstOrNull()
                ?.offerToken
                ?.let(productParams::setOfferToken)
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams.build()))
            .setObfuscatedAccountId(PlayAccountObfuscator.forUser(userId))
            .build()
        return billingClient.launchBillingFlow(activity, flowParams)
    }



    fun checkBillingAvailability(): BillingAvailability {
        val baseStatus = NetworkClient.getConnectionStatus()
        if (baseStatus is com.example.data.remote.BackendConnectionStatus.Unconfigured) {
            return BillingAvailability.Blocked(
                "Sunucu fiş doğrulama servisi (KARSIMA_API_BASE_URL) yapılandırılmadığı için satın alma açılamaz."
            )
        }
        if (!billingConnected.get()) {
            queryStoreProducts()
            return BillingAvailability.Blocked(connectionError ?: "Google Play Billing bağlantısı kuruluyor.")
        }
        val missing = PlayBillingCatalog.products.map { it.productId }.filterNot(queriedProducts::containsKey)
        if (missing.isNotEmpty()) {
            return BillingAvailability.Blocked(
                connectionError ?: "Play Console ürünleri eksik: ${missing.joinToString(", ")}"
            )
        }
        val missingPrices = PlayBillingCatalog.products.map { it.productId }.filterNot(getStorePriceDisplays()::containsKey)
        if (missingPrices.isNotEmpty()) {
            return BillingAvailability.Blocked(
                "Play Store yerelleştirilmiş fiyatları alınamadı: ${missingPrices.joinToString(", ")}"
            )
        }
        return BillingAvailability.Ready
    }

    fun getStorePriceDisplays(): Map<String, String> = queriedProducts.mapNotNull { (productId, details) ->
        val formattedPrice = if (details.productType == BillingClient.ProductType.SUBS) {
            details.subscriptionOfferDetails
                ?.firstOrNull()
                ?.pricingPhases
                ?.pricingPhaseList
                ?.lastOrNull()
                ?.formattedPrice
        } else {
            details.oneTimePurchaseOfferDetailsList
                ?.firstOrNull()
                ?.formattedPrice
                ?: details.oneTimePurchaseOfferDetails?.formattedPrice
        }
        formattedPrice?.takeIf { it.isNotBlank() }?.let { productId to it }
    }.toMap()

    fun getLoadedStoreProductIds(): Set<String> = queriedProducts.keys

    fun close() {
        connectionInFlight.set(false)
        billingConnected.set(false)
        billingClient.endConnection()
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
        if (cleanToken.length !in 1..4096) {
            return PlayPurchaseOutcome.BlockedOrUnavailable("Geçersiz satın alma jetonu.")
        }
        if (PlayBillingCatalog.products.none { it.productId == productId }) {
            return PlayPurchaseOutcome.BlockedOrUnavailable("Bilinmeyen Google Play ürün kimliği.")
        }

        val tokenDigest = MessageDigest.getInstance("SHA-256")
            .digest(cleanToken.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, "0") }
        val nonceKey = "play_purchase:$userId:$tokenDigest"
        val priorClaim = featureDao.getClaimedNonce(nonceKey)
        // Always ask the backend to re-check an existing token. It owns idempotency
        // and can retry Play consume/acknowledge after a previous transient failure.

        val service = apiService
            ?: return PlayPurchaseOutcome.BlockedOrUnavailable(
                "Sunucu adresi (KARSIMA_API_BASE_URL) yapılandırılmadığı için Play Store fişi doğrulanamıyor. İşlem bekletildi."
            )

        val response = runCatching {
            service.verifyPlayPurchase(
                idempotencyKey = PlayBillingResponsePolicy.idempotencyKey(tokenDigest),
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
        if (!response.isSuccessful) {
            val statusCode = response.code()
            return if (PlayBillingResponsePolicy.isRetryableHttpStatus(statusCode)) {
                PlayPurchaseOutcome.PendingVerification(
                    "Google Play fişi sunucuda geçici olarak doğrulanamadı (HTTP $statusCode). Bakiye eklenmedi; aynı fiş güvenli biçimde yeniden denenebilir."
                )
            } else {
                PlayPurchaseOutcome.BlockedOrUnavailable(
                    "Satın alma sunucu tarafından doğrulanamadı (HTTP $statusCode)."
                )
            }
        }
        if (body == null) {
            return PlayPurchaseOutcome.PendingVerification(
                "Sunucudan satın alma doğrulama yanıtı alınamadı. Bakiye eklenmedi; işlem yeniden denenebilir."
            )
        }
        if (!body.verified) {
            return PlayPurchaseOutcome.BlockedOrUnavailable(
                "Google Play fişi sunucu tarafından doğrulanmadı."
            )
        }

        if (priorClaim == null) {
            featureDao.insertClaimedNonce(
                ClaimedNonceEntity(
                    nonceKey = nonceKey,
                    userId = userId,
                    purpose = "PLAY_BILLING:$productId",
                    createdAtMillis = clock()
                )
            )
        }

        val vipStatus = body.vipTier?.let { tier ->
            VipMembershipStatus(
                tierCode = tier,
                labelTr = if (tier == "VIP_PLUS") "JOYO PLUS+" else "JOYO PLUS",
                isActive = true,
                expiresAtMillis = body.vipExpiresAtMillis,
                autoRenewing = body.vipAutoRenewing ?: false,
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
