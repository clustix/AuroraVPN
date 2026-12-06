package dev.clustix.aurora.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Base64

internal object SubscriptionTitle {
    fun resolve(header: String?, url: String, previous: String): String {
        val value = header?.takeIf { it.length <= 2048 }?.let {
            if (it.startsWith("base64:", true)) runCatching { Base64.getDecoder().decode(it.substringAfter(':')).toString(Charsets.UTF_8) }.getOrNull()
            else it
        }?.trim()?.takeIf { it.isNotBlank() && it.length <= 120 && it.none(Char::isISOControl) && !it.contains('\uFFFD') && !it.contains("://") }
        return value ?: previous.takeIf { it.isNotBlank() && it != "Моя подписка" } ?: url.toHttpUrlOrNull()?.host ?: "Подписка"
    }
}
