package com.example.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayAccountObfuscatorTest {
    private val first = "123e4567-e89b-12d3-a456-426614174000"
    private val second = "123e4567-e89b-12d3-a456-426614174001"

    @Test fun outputIsStableForSameAccount() {
        assertEquals(PlayAccountObfuscator.forUser(first), PlayAccountObfuscator.forUser(first))
    }

    @Test fun differentAccountsHaveDifferentReferences() {
        assertNotEquals(PlayAccountObfuscator.forUser(first), PlayAccountObfuscator.forUser(second))
    }

    @Test fun outputMatchesBackendSha256ContractVector() {
        assertEquals("274df669e841283de5892709c4522b6d244870af963bfc3fbcc104617816654b", PlayAccountObfuscator.forUser(first))
    }

    @Test fun outputIsSha256HexLength() {
        val value = PlayAccountObfuscator.forUser(first)
        assertEquals(64, value.length)
        assertTrue(value.matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test fun outputDoesNotContainRawAccountId() {
        assertTrue(!PlayAccountObfuscator.forUser(first).contains(first))
    }

    @Test fun rejectsEmptyAccountId() {
        assertThrows(IllegalArgumentException::class.java) { PlayAccountObfuscator.forUser("") }
    }

    @Test fun rejectsNonUuidAccountId() {
        assertThrows(IllegalArgumentException::class.java) { PlayAccountObfuscator.forUser("user-123") }
    }

    @Test fun rejectsUppercaseUuidVersionInvalidity() {
        assertThrows(IllegalArgumentException::class.java) { PlayAccountObfuscator.forUser("123e4567-e89b-02d3-a456-426614174000") }
    }

    @Test fun preservesCaseInsensitiveUuidInputContract() {
        assertEquals(
            PlayAccountObfuscator.forUser(first),
            PlayAccountObfuscator.forUser(first.uppercase())
        )
    }
}
