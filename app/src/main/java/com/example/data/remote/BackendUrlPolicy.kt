package com.example.data.remote

import java.net.URI

object BackendUrlPolicy {
    private const val placeholder = "MY_KARSIMA_API_BASE_URL"

    fun resolve(rawUrl: String, isDebug: Boolean): String? {
        val value = rawUrl.trim()
        if (value.isEmpty() || value == placeholder) return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.isOpaque || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (uri.port !in -1..65535 || uri.port == 0) return null

        val localHost = host.removePrefix("[").removeSuffix("]")
        val secure = scheme == "https"
        val localDebug = isDebug && scheme == "http" &&
            (localHost == "localhost" || localHost == "127.0.0.1" || localHost == "10.0.2.2" || localHost == "::1")
        if (!secure && !localDebug) return null

        // Keep the original escaped path; rebuilding with URI(path=...) would turn %20 into %2520.
        val normalized = uri.toASCIIString()
        return when {
            uri.rawPath.isNullOrEmpty() -> "$normalized/"
            uri.rawPath.endsWith("/") -> normalized
            else -> "$normalized/"
        }
    }
}
