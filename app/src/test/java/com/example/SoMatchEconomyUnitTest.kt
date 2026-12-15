package com.example

import com.example.domain.model.LevelCatalog
import com.example.domain.model.MiniGameType
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.SoMatchStoreCatalog
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoMatchEconomyUnitTest {
    @Test
    fun richClubProgressionCoversR1ThroughR10AndSuperRich() {
        assertEquals(10, LevelCatalog.richClubTiers.size)
        assertNull(LevelCatalog.richClubTier(50L))

        val r1 = LevelCatalog.richClubTier(100L)
        assertNotNull(r1)
        assertEquals(1, r1!!.level)
        assertFalse(r1.isSuperRich)

        val r7 = LevelCatalog.richClubTier(6_500L)
        assertNotNull(r7)
        assertEquals(7, r7!!.level)
        assertTrue(r7.isSuperRich)

        val r10 = LevelCatalog.richClubTier(30_000L)
        assertNotNull(r10)
        assertEquals("SR4", r10!!.code)

        assertFalse(LevelCatalog.hasPermanentUsernameChange(699L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(700L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(1_400L))
        assertTrue(LevelCatalog.unlockedRichClubFeatures(1_400L).any {
            it.contains("renk geçişli isim", ignoreCase = true)
        })
        assertFalse(LevelCatalog.hasSuperRichGhostMode(6_499L))
        assertTrue(LevelCatalog.hasSuperRichGhostMode(6_500L))
        assertFalse(LevelCatalog.hasDynamicNameEffect(9_999L))
        assertTrue(LevelCatalog.hasDynamicNameEffect(10_000L))
        assertTrue(LevelCatalog.hasGifProfilePhoto(10_000L))
    }

    @Test
    fun roomSeatModesUnlockProgressiveCapacitiesUpTo48() {
        val capacities = RoomSeatMode.entries.map { it.seatCount }
        assertEquals(listOf(8, 10, 12, 14, 16, 17, 20, 24, 30, 48), capacities)
        assertEquals(1, RoomSeatMode.SEAT_8.requiredRoomLevel)
        assertEquals(6, RoomSeatMode.SEAT_48.requiredRoomLevel)
        assertEquals(RoomSeatMode.SEAT_24, RoomSeatMode.fromSeatCount(24))
    }

    @Test
    fun dualStoreAndMiniGamesStayPlayCompliantAndUnique() {
        val ids = SoMatchStoreCatalog.items.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SoMatchStoreCatalog.items.any { it.currency == StoreCurrency.ALTIN })
        assertTrue(SoMatchStoreCatalog.items.any { it.currency == StoreCurrency.PUAN })
        assertTrue(SoMatchStoreCatalog.items.any { it.category == StoreCategory.SANSLI_ID && it.luckyIdValue == "000077" })
        assertEquals(10, MiniGameType.entries.size)
        assertTrue(MiniGameType.entries.all { it.entryPoints > 0L })
    }
}
