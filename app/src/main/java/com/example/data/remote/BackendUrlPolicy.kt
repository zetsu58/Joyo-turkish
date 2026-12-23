package com.example.data.remote

import java.net.URI

object BackendUrlPolicy {
    private val placeholder = "MY_KARSIMA_API_BASE_URL"

    fun resolve(rawUrl: String, isDebug: Boolean): String? {
        val value = rawUrl.trim()
        if (value.isEmpty() || value == placeholder) return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (uri.port !in -1..65535 || uri.port == 0) return null
        val secure = scheme == "https"
        val localDebug = isDebug && scheme == "http" &&
            (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2" || host == "::1")
        if (!secure && !localDebug) return null
        val normalizedPath = if (uri.rawPath.isNullOrEmpty()) "/" else
            if (uri.rawPath.endsWith("/")) uri.rawPath else "${uri.rawPath}/"
        return URI(scheme, null, host, uri.port, normalizedPath, null, null).toASCIIString()
    }
}
