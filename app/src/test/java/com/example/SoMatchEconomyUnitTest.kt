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
    fun joyoProgressionCoversPariltiAndIhtisamWithoutBorrowedTierCodes() {
        assertEquals(15, LevelCatalog.richClubTiers.size)
        assertNull(LevelCatalog.richClubTier(50L))

        val p1 = LevelCatalog.richClubTier(100L)
        assertNotNull(p1)
        assertEquals(1, p1!!.level)
        assertEquals("P1", p1.code)
        assertEquals("Parıltı 1", p1.labelTr)
        assertFalse(p1.isApex)

        val p10 = LevelCatalog.richClubTier(25_000L)
        assertNotNull(p10)
        assertEquals("P10", p10!!.code)
        assertFalse(p10.isApex)

        val i1 = LevelCatalog.richClubTier(40_000L)
        assertNotNull(i1)
        assertEquals("I1", i1!!.code)
        assertEquals("İhtişam 1", i1.labelTr)
        assertTrue(i1.isApex)

        val i5 = LevelCatalog.richClubTier(180_000L)
        assertNotNull(i5)
        assertEquals("İhtişam 5", i5!!.labelTr)

        assertFalse(LevelCatalog.hasPermanentUsernameChange(699L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(700L))
        assertTrue(LevelCatalog.hasPermanentUsernameChange(1_400L))
        assertTrue(LevelCatalog.unlockedRichClubFeatures(1_400L).any {
            it.contains("renkli isim", ignoreCase = true)
        })
        assertFalse(LevelCatalog.hasHiddenIdentityMode(39_999L))
        assertTrue(LevelCatalog.hasHiddenIdentityMode(40_000L))
        assertFalse(LevelCatalog.hasDynamicNameEffect(129_999L))
        assertTrue(LevelCatalog.hasDynamicNameEffect(130_000L))
        assertTrue(LevelCatalog.hasGifProfilePhoto(130_000L))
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
