package com.example.data.billing

import java.security.MessageDigest

object PlayBillingResponsePolicy {
    fun tokenDigest(purchaseToken: String): String {
        require(purchaseToken.length in 1..4096) { "Invalid purchase token" }
        return MessageDigest.getInstance("SHA-256")
            .digest(purchaseToken.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, "0") }
    }

    fun isRetryableHttpStatus(statusCode: Int): Boolean =
        statusCode == 408 ||
            statusCode == 425 ||
            statusCode == 429 ||
            statusCode in 500..599

    fun idempotencyKey(tokenDigest: String): String {
        require(tokenDigest.matches(Regex("^[0-9a-f]{64}$"))) {
            "Invalid purchase token digest"
        }
        return "play_$tokenDigest"
    }
}
