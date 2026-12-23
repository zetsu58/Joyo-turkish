package com.example.data.billing

import java.security.MessageDigest

object PlayAccountObfuscator {
    fun forUser(userId: String): String {
        require(userId.matches(Regex("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$"))) {
            "Invalid account identifier"
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("joyo-play-account:${userId.lowercase()}".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, "0") }
    }
}
