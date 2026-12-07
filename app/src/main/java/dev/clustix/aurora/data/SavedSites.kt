package dev.clustix.aurora.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun normalizeSite(input: String): String? {
    val raw = input.trim()
    if (raw.isBlank() || raw.length > 2048 || raw.any { it.isWhitespace() }) return null
    val url = (if (raw.contains("://")) raw else "https://$raw").toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() || url.port != 443) return null
    return url.host.takeIf { it.contains('.') && it.length <= 253 && !it.endsWith('.') }
}
