package dev.clustix.aurora.data

import java.net.URI
import java.net.URLDecoder
import java.util.Base64

internal data class ProxyUri(val scheme: String, val host: String, val port: Int?, val user: String, val name: String?, val query: Map<String, String>) {
    fun q(vararg keys: String): String? = keys.firstNotNullOfOrNull { query[it]?.takeIf(String::isNotEmpty) }
    fun flag(vararg keys: String) = q(*keys)?.lowercase() in listOf("1", "true", "yes")
    companion object {
        fun decode(value: String): String = try { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") } catch (_: Exception) { error("Некорректное URL-кодирование") }
        fun base64(value: String): String = try {
            Base64.getDecoder().decode(value.filterNot(Char::isWhitespace).replace('-', '+').replace('_', '/')).toString(Charsets.UTF_8)
        } catch (_: Exception) { error("Некорректный Base64") }
        fun parse(raw: String): ProxyUri {
            val uri = try { URI(raw) } catch (_: Exception) { error("Некорректный формат ссылки") }
            val scheme = requireNotNull(uri.scheme).lowercase()
            val authority = requireNotNull(uri.rawAuthority) { "Нет адреса сервера" }
            val hostPort = authority.substringAfterLast('@')
            val host: String
            val portText: String?
            if (hostPort.startsWith('[')) {
                require(hostPort.contains(']')) { "Некорректный IPv6" }
                host = hostPort.substringAfter('[').substringBefore(']')
                val tail = hostPort.substringAfter(']')
                require(tail.isEmpty() || tail.startsWith(':')) { "Некорректный порт" }
                portText = tail.takeIf { it.isNotEmpty() }?.drop(1)
            } else {
                require(hostPort.count { it == ':' } <= 1) { "IPv6 должен быть в квадратных скобках" }
                host = hostPort.substringBefore(':')
                portText = hostPort.substringAfter(':', "").takeIf { hostPort.contains(':') }
            }
            require(host.isNotBlank()) { "Нет адреса сервера" }
            val hopping = portText?.takeIf { value -> scheme in listOf("hy2", "hysteria2", "hy", "hysteria") && (value.contains(',') || value.contains('-')) }
            if (hopping != null) hopping.split(',').forEach { range ->
                val bounds = range.split('-').map { requireNotNull(it.toIntOrNull()) { "Некорректный диапазон портов" } }
                require(bounds.size in 1..2 && bounds.all { it in 1..65535 } && bounds.first() <= bounds.last()) { "Некорректный диапазон портов" }
            }
            val port = (hopping?.substringBefore(',')?.substringBefore('-') ?: portText)?.let { requireNotNull(it.toIntOrNull()) { "Некорректный порт" }.also { p -> require(p in 1..65535) { "Некорректный порт" } } }
            val query = uri.rawQuery?.split('&')?.filter(String::isNotBlank)?.associate {
                decode(it.substringBefore('=')) to decode(it.substringAfter('=', ""))
            }.orEmpty().toMutableMap()
            if (hopping != null) query.putIfAbsent("mport", hopping)
            return ProxyUri(scheme, host, port, if (authority.contains('@')) decode(authority.substringBeforeLast('@')) else "", uri.rawFragment?.let(::decode), query)
        }
    }
}
