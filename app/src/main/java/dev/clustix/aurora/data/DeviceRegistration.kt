package dev.clustix.aurora.data

import dev.clustix.aurora.crypto.authorizedSubscriptionUrl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Headers
import java.security.MessageDigest
import java.util.Locale

internal data class RegistrationOrigin(val scheme: String, val host: String, val port: Int) {
    companion object { fun of(url: HttpUrl) = RegistrationOrigin(url.scheme, url.host, url.port) }
}

internal object DeviceRegistration {
    private val metadataNames = setOf("x-device-os", "x-ver-os", "x-device-model")
    private val registrationNames = metadataNames + "x-hwid"

    fun permittedDirectUrl(input: String): Boolean = input.trim().let { raw ->
        raw.startsWith("https://", true) && '\n' !in raw && '\r' !in raw && runCatching { authorizedSubscriptionUrl(raw) }.isSuccess
    }

    fun automaticFor(url: String, directHttps: Boolean): Boolean = directHttps && permittedDirectUrl(url)

    fun identifier(androidId: String?, url: String): String {
        require(!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") { "Android не предоставил стабильный идентификатор устройства" }
        val origin = RegistrationOrigin.of(authorizedSubscriptionUrl(url).toHttpUrl())
        return MessageDigest.getInstance("SHA-256").digest("AuroraVPN-device-v1\u0000${origin.scheme}://${origin.host}:${origin.port}\u0000$androidId".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
    }

    fun headers(hwid: String?, androidRelease: String?, model: String?): Map<String, String> {
        if (hwid == null) return emptyMap()
        require(hwid.matches(Regex("[a-f0-9]{64}"))) { "Неверный идентификатор Aurora" }
        fun safe(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 128 && it.all { c -> c in ' '..'~' } }
        return buildMap {
            put("x-hwid", hwid)
            put("x-device-os", "Android")
            safe(androidRelease)?.let { put("x-ver-os", it) }
            safe(model)?.let { put("x-device-model", it) }
        }
    }

    fun carriesRegistration(headers: Headers): Boolean = registrationNames.any { headers[it] != null }

    fun rejection(headers: Headers, hwidSent: Boolean = false, sentMetadata: Set<String> = emptySet()): String? {
        val names = listOf("x-hwid-active", "x-hwid-not-supported", "x-hwid-max-devices-reached", "x-hwid-limit")
        val flags = names.associateWith { name -> headers.values(name).mapNotNull { value ->
            when (value.trim().lowercase(Locale.ROOT)) { "true" -> true; "false" -> false; else -> null }
        }.toSet() }
        fun yes(name: String) = true in flags.getValue(name)
        fun no(name: String) = false in flags.getValue(name)
        val missing = yes("x-hwid-not-supported")
        val modernLimit = yes("x-hwid-max-devices-reached")
        val legacyLimit = yes("x-hwid-limit")
        val limit = modernLimit || legacyLimit
        val contradictory = flags.values.any { it.size > 1 } ||
            (missing && limit) || ((missing || limit) && no("x-hwid-active")) ||
            (modernLimit && no("x-hwid-limit")) || (legacyLimit && no("x-hwid-max-devices-reached"))
        if (!missing && !limit && !contradictory) return null
        val summary = names.mapNotNull { name -> flags.getValue(name).takeIf { it.isNotEmpty() }?.let { "$name=${it.joinToString("/")}" } }.joinToString(", ")
        val sent = if (hwidSent) "Собственный HWID Aurora отправлен." else "HWID не отправлялся."
        val reason = when {
            contradictory -> "Провайдер вернул противоречивые флаги HWID; точная причина отказа не подтверждена."
            limit -> "Провайдер сообщил о лимите устройств. Aurora не может проверить фактический список устройств; уточните его у провайдера."
            else -> "Провайдер требует регистрацию устройства (HWID) или не принял идентификатор. Нужна поддержка Aurora со стороны провайдера."
        }
        val metadata = metadataNames.filter { it in sentMetadata }.joinToString(", ")
        val details = if (metadata.isEmpty()) "" else " Поля устройства отправлены: $metadata."
        return "$reason $sent$details ($summary)"
    }
}
