package com.example

import com.example.data.remote.NetworkClient
import com.example.domain.model.AgencyTierGrade
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.ExtendedGiftCatalog
import com.example.domain.model.GiftCategory
import com.example.domain.model.GiftType
import com.example.domain.model.PlayBillingCatalog
import com.example.domain.model.TransactionCategory
import com.example.domain.model.TransactionStatus
import com.example.domain.model.WeeklyHostBonusState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductionContractsUnitTest {

    @Test
    fun sevenLanguagesAndThemeModesResolveSafely() {
        assertEquals(7, AppLanguage.entries.size)
        val expectedCodes = setOf("tr", "en", "de", "it", "ru", "hi", "az")
        assertEquals(expectedCodes, AppLanguage.entries.map { it.code }.toSet())
        assertEquals(AppLanguage.AZ, AppLanguage.fromCodeOrDefault("AZ"))
        assertEquals(AppLanguage.TR, AppLanguage.fromCodeOrDefault("unknown"))

        assertEquals(AppThemeMode.DARK, AppThemeMode.fromNameOrDefault("DARK"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromNameOrDefault(null))
    }

    @Test
    fun transactionCategoriesAndStatusesMapCorrectly() {
        assertEquals(TransactionCategory.RECHARGE, TransactionCategory.fromTxType("COIN_PACK_PURCHASE"))
        assertEquals(TransactionCategory.GIFT_INCOME, TransactionCategory.fromTxType("GIFT_RECEIVED_DIAMONDS"))
        assertEquals(TransactionCategory.GIFT_EXPENSE, TransactionCategory.fromTxType("GIFT_SENT_ROOM"))
        assertEquals(TransactionCategory.WEEKLY_BONUS, TransactionCategory.fromTxType("WEEKLY_BONUS_CLAIM"))
        assertEquals(TransactionCategory.VIP, TransactionCategory.fromTxType("VIP_UPGRADE"))
        assertEquals(TransactionCategory.WITHDRAWAL, TransactionCategory.fromTxType("DIAMOND_PAYOUT"))

        assertEquals(TransactionStatus.PENDING, TransactionStatus.fromNameOrDefault("PENDING"))
        assertEquals(TransactionStatus.COMPLETED, TransactionStatus.fromNameOrDefault("UNKNOWN"))
    }

    @Test
    fun extendedGiftCatalogCoversAllGifts() {
        GiftType.entries.forEach { gift ->
            val spec = ExtendedGiftCatalog.specFor(gift)
            assertEquals(gift, spec.giftType)
            assertTrue(spec.descriptionTr.isNotBlank())
        }
        assertTrue(ExtendedGiftCatalog.specs.any { it.category == GiftCategory.VIP })
    }

    @Test
    fun playBillingCatalogMatchesThePublishedServerContract() {
        val products = PlayBillingCatalog.products
        val expectedIds = setOf(
            "joyo_coins_100",
            "joyo_coins_300",
            "joyo_coins_750",
            "joyo_vip_monthly",
            "joyo_vip_plus_monthly"
        )
        assertEquals(expectedIds, products.map { it.productId }.toSet())
        assertEquals(products.size, products.map { it.productId }.toSet().size)
        assertEquals(
            mapOf("joyo_coins_100" to 100L, "joyo_coins_300" to 300L, "joyo_coins_750" to 750L),
            products.filterNot { it.isVipSubscription }.associate { it.productId to it.coinAmount!! }
        )
        assertEquals(
            setOf("joyo_vip_monthly", "joyo_vip_plus_monthly"),
            products.filter { it.isVipSubscription }.map { it.productId }.toSet()
        )
        assertTrue(products.single { it.productId == "joyo_vip_plus_monthly" }.isVipPlus)
        assertFalse(products.single { it.productId == "joyo_vip_monthly" }.isVipPlus)
    }

    @Test
    fun playBillingAndWeeklyBonusAreHonestWhenBackendUnconfigured() {
        val defaultBonus = WeeklyHostBonusState()
        assertFalse(defaultBonus.isServerConfigured)
        assertEquals(18, defaultBonus.expectedThresholdsCount)
        assertEquals(80, defaultBonus.maxBonusPercent)
        assertTrue(defaultBonus.thresholds.isEmpty())

        assertEquals(5, AgencyTierGrade.entries.size)
        assertTrue(PlayBillingCatalog.products.any { it.isVipSubscription && it.isVipPlus })
        assertNull(NetworkClient.resolveBaseUrl("MY_KARSIMA_API_BASE_URL"))
        assertNull(NetworkClient.resolveBaseUrl("http://insecure.example.com"))
        assertEquals("https://api.joyo.app/", NetworkClient.resolveBaseUrl("https://api.joyo.app"))
    }
}
