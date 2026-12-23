package com.example.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayBillingResponsePolicyTest {
    @Test fun computesKnownSha256TokenDigest() {
        assertEquals("0eb44391e3db2044eedd39f3edbbc5598d2741bcaaecc37824986d9124ecde16", PlayBillingResponsePolicy.tokenDigest("sample-token-123"))
    }

    @Test fun tokenDigestIsStableAcrossRetries() {
        assertEquals(PlayBillingResponsePolicy.tokenDigest("sample-token-123"), PlayBillingResponsePolicy.tokenDigest("sample-token-123"))
    }

    @Test fun rejectsEmptyPurchaseTokenForDigest() {
        assertThrows(IllegalArgumentException::class.java) { PlayBillingResponsePolicy.tokenDigest("") }
    }

    @Test fun rejectsOverlongPurchaseTokenForDigest() {
        assertThrows(IllegalArgumentException::class.java) { PlayBillingResponsePolicy.tokenDigest("a".repeat(4097)) }
    }

    @Test fun retriesRequestTimeout() {
        assertTrue(PlayBillingResponsePolicy.isRetryableHttpStatus(408))
    }

    @Test fun retriesTooEarlyResponse() {
        assertTrue(PlayBillingResponsePolicy.isRetryableHttpStatus(425))
    }

    @Test fun retriesRateLimitResponse() {
        assertTrue(PlayBillingResponsePolicy.isRetryableHttpStatus(429))
    }

    @Test fun retriesServerErrors() {
        assertTrue((500..599).all(PlayBillingResponsePolicy::isRetryableHttpStatus))
    }

    @Test fun doesNotRetryBadRequest() {
        assertFalse(PlayBillingResponsePolicy.isRetryableHttpStatus(400))
    }

    @Test fun doesNotRetryUnauthorizedResponse() {
        assertFalse(PlayBillingResponsePolicy.isRetryableHttpStatus(401))
    }

    @Test fun doesNotRetryConflictResponse() {
        assertFalse(PlayBillingResponsePolicy.isRetryableHttpStatus(409))
    }

    @Test fun doesNotRetryNotFoundResponse() {
        assertFalse(PlayBillingResponsePolicy.isRetryableHttpStatus(404))
    }

    @Test fun buildsStableIdempotencyKeyFromTokenDigest() {
        val digest = "a".repeat(64)
        assertEquals("play_$digest", PlayBillingResponsePolicy.idempotencyKey(digest))
        assertEquals(
            PlayBillingResponsePolicy.idempotencyKey(digest),
            PlayBillingResponsePolicy.idempotencyKey(digest)
        )
    }

    @Test fun rejectsMalformedTokenDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            PlayBillingResponsePolicy.idempotencyKey("not-a-digest")
        }
    }
}
