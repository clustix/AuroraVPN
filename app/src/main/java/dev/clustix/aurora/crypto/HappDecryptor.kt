package dev.clustix.aurora.crypto

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl

object HappNative {
    private val loaded = runCatching { System.loadLibrary("aurora_happ") }
    fun requireAvailable() { check(loaded.isSuccess) { "Модуль Happ JNI не собран" } }
    external fun resolve(input: String): String
    external fun decodeBody(url: String, body: ByteArray, tag: String): ByteArray
    external fun convert(input: String): String
}

class HappDecryptor {
    suspend fun resolve(input: String): String = withContext(Dispatchers.Default) {
        require(input.length <= 262144) { "Ссылка слишком длинная" }
        val raw = input.trim()
        val result = if (raw.startsWith("happ://", true) || raw.startsWith("v2raytun://", true)) {
            HappNative.requireAvailable()
            val normalized = raw.substringBefore("://").lowercase() + "://" + raw.substringAfter("://")
            HappNative.resolve(normalized).trim()
        } else raw
        authorizedSubscriptionUrl(result)
    }
    suspend fun body(url: String, bytes: ByteArray, tag: String?): String = withContext(Dispatchers.Default) {
        require(bytes.size <= 8 * 1024 * 1024) { "Подписка слишком большая" }
        val plain = if (tag.isNullOrBlank()) bytes else {
            HappNative.requireAvailable()
            HappNative.decodeBody(url, bytes, tag)
        }
        plain.toString(Charsets.UTF_8)
    }
}

internal fun authorizedSubscriptionUrl(value: String): String {
    val url = value.toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) { "Нужна HTTPS-ссылка без логина и пароля" }
    val restricted = setOf("hwid", "installid")
    val queryNames = url.queryParameterNames.map { it.lowercase() }
    val fragmentNames = url.fragment.orEmpty().removePrefix("?").split('&').map { it.substringBefore('=').lowercase() }
    require((queryNames + fragmentNames).none { it in restricted }) {
        "Подписка привязана к устройству или установке. Получите у провайдера профиль, разрешённый для Aurora."
    }
    return url.toString()
}
