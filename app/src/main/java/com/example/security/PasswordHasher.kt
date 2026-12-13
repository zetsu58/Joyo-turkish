package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PasswordHashResult(
    val hashBase64: String,
    val saltBase64: String
)

internal object PureBase64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, c -> this[c.code] = idx }
        this['-'.code] = 62
        this['_'.code] = 63
    }

    fun encode(input: ByteArray, urlSafe: Boolean = false, pad: Boolean = true): String {
        val sb = StringBuilder((input.size * 4 + 2) / 3)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(charAt((triple ushr 18) and 0x3F, urlSafe))
            sb.append(charAt((triple ushr 12) and 0x3F, urlSafe))
            if (hasB1) sb.append(charAt((triple ushr 6) and 0x3F, urlSafe)) else if (pad) sb.append('=')
            if (hasB2) sb.append(charAt(triple and 0x3F, urlSafe)) else if (pad) sb.append('=')
        }
        return sb.toString()
    }

    fun decode(input: String): ByteArray {
        val clean = input.trimEnd('=')
        val out = ArrayList<Byte>(clean.length * 3 / 4)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            val code = ch.code
            val value = if (code < 128) DECODE_TABLE[code] else -1
            if (value < 0) throw IllegalArgumentException("Invalid Base64 character: $ch")
            buffer = (buffer shl 6) or value
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.add(((buffer ushr bitsCollected) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private fun charAt(index: Int, urlSafe: Boolean): Char {
        val c = ALPHABET[index]
        return if (!urlSafe) c else when (c) {
            '+' -> '-'
            '/' -> '_'
            else -> c
        }
    }
}

class PasswordHasher(
    private val iterations: Int = DEFAULT_ITERATIONS
) {
    private val random = SecureRandom()

    fun hashPassword(password: String): PasswordHashResult {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val derived = deriveKey(password, salt, iterations)
        return PasswordHashResult(
            hashBase64 = PureBase64.encode(derived),
            saltBase64 = PureBase64.encode(salt)
        )
    }

    fun verifyPassword(password: String, expectedHashBase64: String, saltBase64: String): Boolean {
        val salt = try {
            PureBase64.decode(saltBase64)
        } catch (_: IllegalArgumentException) {
            return false
        }
        val expectedHash = try {
            PureBase64.decode(expectedHashBase64)
        } catch (_: IllegalArgumentException) {
            return false
        }
        val actualHash = deriveKey(password, salt, iterations)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun deriveKey(password: String, salt: ByteArray, iterCount: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterCount, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val SALT_BYTES = 16
        private const val KEY_LENGTH_BITS = 256
        private const val DEFAULT_ITERATIONS = 50_000
    }
}
