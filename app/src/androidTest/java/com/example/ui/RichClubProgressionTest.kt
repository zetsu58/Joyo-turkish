package com.example.ui

import com.example.domain.model.LevelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichClubProgressionTest {
    @Test
    fun permanentUsernameChangeUnlocksAtR3AndRemainsUnlockedAtHigherTiers() {
        assertFalse(LevelCatalog.hasPermanentUsernameChange(699L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(700L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(1_400L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(25_000L))
    }

    @Test
    fun eachRichClubTierUnlocksItsOwnFeatureSetCumulatively() {
        val r2Features = LevelCatalog.unlockedRichClubFeatures(300L)
        val r3Features = LevelCatalog.unlockedRichClubFeatures(700L)
        val r4Features = LevelCatalog.unlockedRichClubFeatures(1_400L)

        assertFalse(r2Features.any { it.contains("isim değiştirme", ignoreCase = true) })
        assertTrue(r3Features.any { it.contains("Kalıcı isim değiştirme", ignoreCase = true) })
        assertTrue(r4Features.any { it.contains("renk geçişli isim", ignoreCase = true) })
        assertTrue(r4Features.size > r3Features.size)
    }

    @Test
    fun superRichPerksStartAtSr1AndGifAndDynamicNameStartAtSr2() {
        assertFalse(LevelCatalog.hasSuperRichGhostMode(6_499L))
        assertTrue(LevelCatalog.hasSuperRichGhostMode(6_500L))
        assertFalse(LevelCatalog.hasDynamicNameEffect(9_999L))
        assertTrue(LevelCatalog.hasDynamicNameEffect(10_000L))
        assertFalse(LevelCatalog.hasGifProfilePhoto(9_999L))
        assertTrue(LevelCatalog.hasGifProfilePhoto(10_000L))
        assertTrue(LevelCatalog.richClubTiers.first { it.level == 5 }.unlockFeaturesTr.none {
            it.contains("Hayalet", ignoreCase = true)
        })
        assertTrue(LevelCatalog.richClubTiers.first { it.level == 8 }.code == "SR2")
    }

    @Test
    fun tierThresholdsAreStrictlyIncreasingAndThereAreTenTiers() {
        assertEquals(10, LevelCatalog.richClubTiers.size)
        LevelCatalog.richClubTiers.zipWithNext().forEach { (current, next) ->
            assertTrue(next.requiredWealthXp > current.requiredWealthXp)
        }
    }
}
