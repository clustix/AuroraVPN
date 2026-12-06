package dev.clustix.aurora.data

import kotlinx.serialization.json.*
import java.util.Base64

internal object WireGuardParser {
    fun parse(input: String): JsonObject {
        var section = ""
        val interfaceFields = mutableMapOf<String, String>()
        val peers = mutableListOf<MutableMap<String, String>>()
        input.lineSequence().forEach { raw ->
            val line = raw.substringBefore('#').trim()
            if (line.startsWith('[') && line.endsWith(']')) {
                section = line.lowercase()
                require(section in listOf("[interface]", "[peer]")) { "Неизвестный раздел WireGuard" }
                if (section == "[peer]") peers.add(mutableMapOf())
            } else if (line.isNotEmpty()) {
                require(line.contains('=')) { "Некорректная строка WireGuard" }
                val key = line.substringBefore('=').trim().lowercase()
                require(key !in listOf("preup", "postup", "predown", "postdown", "table")) { "Команды и системная маршрутизация wg-quick не поддержаны" }
                val fields = if (section == "[interface]") interfaceFields else peers.lastOrNull() ?: error("Нет раздела WireGuard")
                fields[key] = line.substringAfter('=').trim()
            }
        }
        require(peers.size == 1) { "WireGuard-профиль должен содержать одного peer" }
        val peer = peers.single()
        val allowed = peer["allowedips"]?.split(',')?.map(String::trim).orEmpty()
        require(allowed.isEmpty() || allowed.toSet() == setOf("0.0.0.0/0", "::/0") || allowed == listOf("0.0.0.0/0")) { "Split-tunnel AllowedIPs требует отдельной настройки маршрутов" }
        val endpoint = ProxyUri.parse("wg://" + requireNotNull(peer["endpoint"]) { "Нет Endpoint WireGuard" })
        fun key(value: String?): String {
            require(value != null && runCatching { Base64.getDecoder().decode(value).size == 32 }.getOrDefault(false)) { "Некорректный ключ WireGuard" }
            return value
        }
        val addresses = requireNotNull(interfaceFields["address"]) { "Нет Address WireGuard" }.split(',').map(String::trim)
        require(addresses.all { it.contains('/') }) { "Address WireGuard должен содержать префикс" }
        return buildJsonObject {
            put("type", "wireguard"); put("tag", "WireGuard · ${endpoint.host}")
            put("private_key", key(interfaceFields["privatekey"]))
            put("address", JsonArray(addresses.map(::JsonPrimitive)))
            put("mtu", interfaceFields["mtu"]?.toIntOrNull() ?: 1408)
            put("peers", buildJsonArray { add(buildJsonObject {
                put("address", endpoint.host); put("port", requireNotNull(endpoint.port) { "Нет порта WireGuard" })
                put("public_key", key(peer["publickey"]))
                put("allowed_ips", JsonArray((allowed.ifEmpty { listOf("0.0.0.0/0", "::/0") }).map(::JsonPrimitive)))
                peer["presharedkey"]?.let { put("pre_shared_key", key(it)) }
                peer["persistentkeepalive"]?.let { raw ->
                    val interval = raw.toIntOrNull(); require(interval != null && interval in 0..65535) { "Некорректный PersistentKeepalive" }
                    put("persistent_keepalive_interval", interval)
                }
            }) })
        }
    }
}
