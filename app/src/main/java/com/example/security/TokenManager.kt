package com.example.security

import com.example.domain.model.SessionTokens
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@JsonClass(generateAdapter = true)
data class TokenClaims(
    val sub: String,
    val did: String,
    val typ: String,
    val iat: Long,
    val exp: Long,
    val jti: String
)

class TokenManager(
    private val accessTtlMillis: Long = ACCESS_TTL_MILLIS,
    private val refreshTtlMillis: Long = REFRESH_TTL_MILLIS
) {
    private val random = SecureRandom()
    private val localSigningKey: ByteArray = ByteArray(32).also { random.nextBytes(it) }
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val claimsAdapter = moshi.adapter(TokenClaims::class.java)

    fun issueTokens(
        userId: String,
        deviceId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): SessionTokens {
        val accessExp = nowMillis + accessTtlMillis
        val refreshExp = nowMillis + refreshTtlMillis

        val accessToken = createJwtLikeToken(
            userId = userId,
            deviceId = deviceId,
            tokenType = "access",
            issuedAtMillis = nowMillis,
            expiresAtMillis = accessExp
        )
        val refreshToken = createJwtLikeToken(
            userId = userId,
            deviceId = deviceId,
            tokenType = "refresh",
            issuedAtMillis = nowMillis,
            expiresAtMillis = refreshExp
        )

        return SessionTokens(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            accessExpiresAtMillis = accessExp,
            deviceId = deviceId
        )
    }

    fun isAccessTokenExpired(expiresAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return nowMillis >= expiresAtMillis
    }

    fun parseClaims(token: String): TokenClaims? {
        val parts = token.split(".")
        if (parts.size != 3) return null
        return try {
            val payloadJson = String(PureBase64.decode(parts[1]), Charsets.UTF_8)
            claimsAdapter.fromJson(payloadJson)
        } catch (_: Exception) {
            null
        }
    }

    private fun createJwtLikeToken(
        userId: String,
        deviceId: String,
        tokenType: String,
        issuedAtMillis: Long,
        expiresAtMillis: Long
    ): String {
        val header = PureBase64.encode("""{"alg":"HS256","typ":"JWT"}""".toByteArray(), urlSafe = true, pad = false)
        val jtiBytes = ByteArray(12).also { random.nextBytes(it) }
        val jti = PureBase64.encode(jtiBytes, urlSafe = true, pad = false)
        val claims = TokenClaims(
            sub = userId,
            did = deviceId,
            typ = tokenType,
            iat = issuedAtMillis / 1000L,
            exp = expiresAtMillis / 1000L,
            jti = jti
        )
        val payload = PureBase64.encode(claimsAdapter.toJson(claims).toByteArray(Charsets.UTF_8), urlSafe = true, pad = false)
        val signingInput = "$header.$payload"
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(localSigningKey, "HmacSHA256"))
        }
        val signature = PureBase64.encode(mac.doFinal(signingInput.toByteArray(Charsets.UTF_8)), urlSafe = true, pad = false)
        return "$signingInput.$signature"
    }

    companion object {
        const val ACCESS_TTL_MILLIS = 15L * 60L * 1000L
        const val REFRESH_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L
    }
}
