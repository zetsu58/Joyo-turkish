package com.example.data.billing

object PlayBillingResponsePolicy {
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
