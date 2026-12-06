package dev.clustix.aurora.data

import dev.clustix.aurora.crypto.HappNative
import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.util.UUID
import java.util.Base64

object SubscriptionParser {
    private val json = Json { ignoreUnknownKeys = true }
    val schemes = setOf("vless", "vmess", "trojan", "ss", "shadowsocks", "hysteria", "hy", "hysteria2", "hy2", "tuic", "anytls", "socks", "socks5", "socks4", "socks4a", "http", "https")
    fun parse(input: String): List<Server> {
        require(input.length <= 8 * 1024 * 1024) { "Конфигурация слишком большая" }
        var text = input.trim().removePrefix("\uFEFF")
        if (text.startsWith("[Interface]", true)) return listOf(server(WireGuardParser.parse(text)))
        if (!text.contains("://") && !text.startsWith('{') && !text.startsWith('[')) text = ProxyUri.base64(text).trim()
        var value = if (text.startsWith('{') || text.startsWith('[')) json.parseToJsonElement(text) else null
        if (value is JsonArray && value.isNotEmpty() && value.all { it is JsonPrimitive && it.isString }) {
            require(value.size <= 5000) { "Слишком много серверов" }
            val links = value.map { it.jsonPrimitive.content.trim() }
            require(links.all { it.substringBefore("://").lowercase() in schemes && "://" in it && '\n' !in it && '\r' !in it }) { "JSON должен содержать ссылки поддерживаемых протоколов" }
            return links.mapIndexed { index, link ->
                runCatching { server(uri(link)) }.getOrElse { throw profileFormatError("JSON-список", index + 1, link, links.size) }
            }.distinctBy { it.id }
        }
        fun xray(e: JsonElement): Boolean = when (e) {
            is JsonArray -> e.any(::xray)
            is JsonObject -> e.containsKey("protocol") || e["outbounds"]?.let(::xray) == true
            else -> false
        }
        if (value != null && xray(value)) {
            require(!Regex("\\\"network\\\"\\s*:\\s*\\\"(xhttp|splithttp|kcp)\\\"").containsMatchIn(text)) { "XHTTP, SplitHTTP и mKCP требуют отдельного Xray-core; текущая сборка использует sing-box" }
            HappNative.requireAvailable()
            text = HappNative.convert(text)
            require(text.isNotBlank()) { "Xray-конфигурация не поддержана ядром" }
            value = json.parseToJsonElement(text)
        }
        fun extract(e: JsonElement): List<JsonObject> = when (e) {
            is JsonArray -> e.flatMap(::extract)
            is JsonObject -> if (e.containsKey("outbounds") || e.containsKey("endpoints")) (e["outbounds"]?.jsonArray.orEmpty() + e["endpoints"]?.jsonArray.orEmpty()).map { it.jsonObject } else listOf(e)
            else -> emptyList()
        }
        val objects = if (value != null) extract(value).filter { it["type"]?.jsonPrimitive?.content !in listOf(null, "direct", "block", "dns", "selector", "urltest") }
        else {
            val lines = text.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith('#') }.take(5001).toList()
            require(lines.size <= 5000) { "Слишком много серверов" }
            val parsed = lines.map { runCatching { uri(it) } }
            val valid = parsed.mapNotNull { it.getOrNull() }
            if (valid.isEmpty() && parsed.isNotEmpty()) throw profileFormatError("текстовый список", 1, lines.first(), lines.size)
            valid
        }
        require(objects.isNotEmpty()) { "Нет поддерживаемых серверов" }
        require(objects.size <= 5000) { "Слишком много серверов" }
        objects.forEach { require(it["detour"] == null) { "Цепочки detour требуют импорта полного профиля" } }
        return objects.map(::server).distinctBy { it.id }
    }
    private fun profileFormatError(format: String, index: Int, input: String, total: Int): IllegalArgumentException {
        val prefix = input.substringBefore("://", "").lowercase(java.util.Locale.ROOT)
        val protocol = prefix.takeIf { it in schemes } ?: "не распознан"
        return IllegalArgumentException("Некорректный формат профиля: $format; запись $index из $total; протокол: $protocol. Проверьте формат экспортированного профиля.")
    }
    private fun server(outbound: JsonObject): Server {
        val id = MessageDigest.getInstance("SHA-256").digest(outbound.toString().toByteArray()).joinToString("") { "%02x".format(it) }
        return Server(id, outbound["tag"]?.jsonPrimitive?.content ?: outbound["server"]?.jsonPrimitive?.content ?: "WireGuard", outbound)
    }
    private fun uuid(value: String): String = try { UUID.fromString(value).toString() } catch (_: Exception) { error("Некорректный UUID сервера") }
    private fun uri(raw: String): JsonObject {
        if (raw.startsWith("vmess://", true)) return vmess(raw)
        var link = raw
        if ((raw.startsWith("ss://", true) || raw.startsWith("shadowsocks://", true)) && !raw.substringAfter("://").substringBefore('?').substringBefore('#').contains('@')) {
            val payload = raw.substringAfter("://").substringBefore('?').substringBefore('#')
            val suffix = raw.substringAfter("://").removePrefix(payload)
            link = "ss://" + ProxyUri.base64(payload) + suffix
        }
        val u = ProxyUri.parse(link)
        require(u.scheme in schemes) { "Протокол не поддержан" }
        val type = when (u.scheme) {
            "hy2", "hysteria2" -> "hysteria2"
            "hy", "hysteria" -> "hysteria"
            "ss", "shadowsocks" -> "shadowsocks"
            "socks", "socks4", "socks4a", "socks5" -> "socks"
            "https" -> "http"
            else -> u.scheme
        }
        val transport = (u.q("type", "network") ?: "tcp").lowercase().let { if (it == "raw") "tcp" else it }
        if (type in listOf("vless", "trojan")) require(transport in listOf("tcp", "ws", "grpc", "http", "h2", "httpupgrade", "quic")) { "Этот транспорт требует отдельного Xray-core" }
        require(u.q("pinSHA256") == null) { "pinSHA256 не поддержан этой версией ядра" }
        val port = u.port ?: when (type) { "socks" -> 1080; "http" -> if (u.scheme == "https") 443 else 80; "shadowsocks" -> error("Укажите порт Shadowsocks"); else -> 443 }
        return buildJsonObject {
            put("type", type); put("tag", u.name ?: u.host); put("server", u.host); put("server_port", port)
            when (type) {
                "vless" -> {
                    put("uuid", uuid(u.user)); require(u.q("encryption") in listOf(null, "none")) { "VLESS Encryption требует отдельного Xray-core" }
                    u.q("flow")?.let { require(it == "xtls-rprx-vision") { "Неизвестный VLESS flow" }; put("flow", it) }
                }
                "trojan", "hysteria2", "anytls" -> { require(u.user.isNotEmpty()) { "Нет пароля сервера" }; put("password", u.user) }
                "hysteria" -> {
                    require(u.q("protocol") in listOf(null, "udp")) { "Hysteria FakeTCP/WeChat не поддержаны" }
                    put("auth_str", u.q("auth", "auth_str") ?: u.user)
                    put("up_mbps", bandwidth(u.q("upmbps", "up"), 100)); put("down_mbps", bandwidth(u.q("downmbps", "down"), 100))
                    u.q("obfsParam", "obfs-param")?.let { put("obfs", it) }
                    if (u.q("obfsParam", "obfs-param") == null) u.q("obfs")?.takeIf { it != "xplus" }?.let { put("obfs", it) }
                }
                "tuic" -> {
                    put("uuid", uuid(u.user.substringBefore(':'))); put("password", u.user.substringAfter(':', ""))
                    val congestion = u.q("congestion_control") ?: "cubic"
                    require(congestion in listOf("cubic", "new_reno", "bbr")) { "Неизвестный congestion control" }; put("congestion_control", congestion)
                    u.q("udp_relay_mode")?.let { require(it in listOf("native", "quic")); put("udp_relay_mode", it) }
                    if (u.flag("zero_rtt_handshake")) put("zero_rtt_handshake", true)
                    if (u.flag("udp_over_stream")) put("udp_over_stream", true)
                }
                "shadowsocks" -> {
                    val credentials = if (u.user.contains(':')) u.user else ProxyUri.base64(u.user)
                    require(credentials.contains(':')) { "Некорректный Shadowsocks" }
                    put("method", credentials.substringBefore(':')); put("password", credentials.substringAfter(':'))
                    u.q("plugin")?.let {
                        val name = it.substringBefore(';')
                        require(name in listOf("obfs-local", "simple-obfs", "v2ray-plugin")) { "Плагин Shadowsocks не поддержан" }
                        put("plugin", if (name == "simple-obfs") "obfs-local" else name)
                        put("plugin_opts", it.substringAfter(';', ""))
                    }
                }
                "socks", "http" -> {
                    if (type == "socks") put("version", when (u.scheme) { "socks4" -> "4"; "socks4a" -> "4a"; else -> "5" })
                    if (u.user.isNotEmpty()) { put("username", u.user.substringBefore(':')); put("password", u.user.substringAfter(':', "")) }
                }
            }
            val security = u.q("security")?.lowercase() ?: if (type in listOf("trojan", "hysteria", "hysteria2", "tuic", "anytls") || u.scheme == "https") "tls" else "none"
            require(security in listOf("none", "tls", "reality")) { "Неизвестный режим TLS" }
            if (security != "none") put("tls", tls(u, security))
            if (type in listOf("vless", "trojan")) transport(u, transport)?.let { put("transport", it) }
            if (type == "hysteria2") {
                u.q("obfs")?.let { obfs ->
                    require(obfs == "salamander") { "Неизвестная обфускация Hysteria2" }
                    put("obfs", buildJsonObject { put("type", obfs); put("password", requireNotNull(u.q("obfs-password")) { "Нет пароля обфускации" }) })
                }
                u.q("upmbps", "up")?.let { put("up_mbps", bandwidth(it, 100)) }
                u.q("downmbps", "down")?.let { put("down_mbps", bandwidth(it, 100)) }
            }
            if (type in listOf("hysteria", "hysteria2")) {
                u.q("mport", "ports")?.let { ports -> put("server_ports", JsonArray(ports.split(',').map { JsonPrimitive(it.replace('-', ':')) })) }
                u.q("hopInterval", "hop_interval")?.let { put("hop_interval", if (it.toIntOrNull() != null) "${it}s" else it) }
            }
        }
    }
    private fun bandwidth(value: String?, default: Int): Int = value?.removeSuffix("Mbps")?.trim()?.toIntOrNull()?.also { require(it > 0) { "Некорректная скорость" } } ?: default
    private fun tls(u: ProxyUri, security: String): JsonObject = buildJsonObject {
        put("enabled", true); put("server_name", u.q("sni", "serverName", "server_name", "peer") ?: u.host)
        if (u.flag("insecure", "allowInsecure", "allow_insecure")) put("insecure", true)
        if (u.flag("disable_sni")) put("disable_sni", true)
        u.q("alpn")?.let { put("alpn", JsonArray(it.split(',').map(::JsonPrimitive))) }
        val fingerprint = u.q("fp", "fingerprint")?.lowercase() ?: if (security == "reality") "chrome" else null
        fingerprint?.let { put("utls", buildJsonObject { put("enabled", true); put("fingerprint", it) }) }
        if (security == "reality") {
            require(!u.flag("insecure", "allowInsecure", "allow_insecure")) { "Reality несовместим с insecure" }
            require(!u.flag("disable_sni")) { "Reality требует SNI" }
            require(u.q("pqv", "mldsa65Verify") == null) { "Эта версия ядра не поддерживает дополнительную проверку ML-DSA-65" }
            val key = requireNotNull(u.q("pbk", "publickey", "publicKey", "public_key")) { "Нет Reality public key" }
            val decoded = try { Base64.getUrlDecoder().decode(key) } catch (_: IllegalArgumentException) { error("Некорректный Reality public key") }
            require(decoded.size == 32) { "Некорректная длина Reality public key" }
            val shortId = u.q("sid", "shortid", "shortId", "short_id") ?: ""
            require(shortId.length <= 16 && shortId.length % 2 == 0 && shortId.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) { "Некорректный Reality short ID" }
            put("reality", buildJsonObject { put("enabled", true); put("public_key", Base64.getUrlEncoder().withoutPadding().encodeToString(decoded)); put("short_id", shortId) })
        }
    }
    private fun transport(u: ProxyUri, rawType: String): JsonObject? {
        if (rawType == "tcp") { require(u.q("headerType") in listOf(null, "none")) { "TCP HTTP-header требует отдельного Xray-core" }; return null }
        val type = if (rawType == "h2") "http" else rawType
        return buildJsonObject {
            put("type", type)
            when (type) {
                "ws" -> {
                    val originalPath = u.q("path") ?: "/"
                    val early = Regex("[?&]ed=(\\d+)").find(originalPath)
                    val remainingQuery = originalPath.substringAfter('?', "").split('&').filter { it.isNotEmpty() && it.substringBefore('=') != "ed" }.joinToString("&")
                    put("path", if (early == null) originalPath else originalPath.substringBefore('?').ifBlank { "/" } + if (remainingQuery.isNotEmpty()) "?$remainingQuery" else "")
                    val earlyData = u.q("ed")?.toIntOrNull() ?: early?.groupValues?.get(1)?.toIntOrNull()
                    if (earlyData != null) { require(earlyData >= 0); put("max_early_data", earlyData); put("early_data_header_name", u.q("eh") ?: "Sec-WebSocket-Protocol") }
                    u.q("host")?.let { put("headers", buildJsonObject { put("Host", it) }) }
                }
                "grpc" -> { put("service_name", u.q("serviceName", "service_name") ?: ""); require(!u.flag("multiMode")) { "gRPC multiMode не поддержан" } }
                "http" -> { put("path", u.q("path") ?: "/"); u.q("host")?.let { put("host", JsonArray(it.split(',').map(::JsonPrimitive))) } }
                "httpupgrade" -> { put("path", u.q("path") ?: "/"); u.q("host")?.let { put("host", it) } }
                "quic" -> require(u.q("quicSecurity") in listOf(null, "none") && u.q("key") == null) { "QUIC security/key не поддержаны" }
            }
        }
    }
    private fun vmess(raw: String): JsonObject {
        val v = json.parseToJsonElement(ProxyUri.base64(raw.substringAfter("://"))).jsonObject
        fun value(k: String, fallback: String = "") = v[k]?.jsonPrimitive?.content ?: fallback
        val net = value("net", "tcp")
        require(net in listOf("tcp", "ws", "grpc", "http", "h2", "httpupgrade", "quic")) { "Транспорт VMess не поддержан" }
        val host = value("add"); require(host.isNotBlank()) { "Нет адреса сервера" }
        val port = value("port").toIntOrNull(); require(port != null && port in 1..65535) { "Некорректный порт" }
        val params = mutableMapOf("path" to value("path"), "host" to value("host"), "sni" to value("sni", host), "alpn" to value("alpn"), "fp" to value("fp"), "allowInsecure" to value("allowInsecure"))
        if (net == "grpc") params["serviceName"] = value("path")
        if (net == "tcp") params["headerType"] = value("type", "none")
        val u = ProxyUri("vmess", host, port, "", value("ps", host), params)
        return buildJsonObject {
            put("type", "vmess"); put("tag", u.name); put("server", host); put("server_port", port)
            put("uuid", uuid(value("id"))); put("security", value("scy", "auto")); put("alter_id", value("aid", "0").toInt())
            if (value("tls") == "tls") put("tls", tls(u, "tls"))
            transport(u, net)?.let { put("transport", it) }
        }
    }
}
