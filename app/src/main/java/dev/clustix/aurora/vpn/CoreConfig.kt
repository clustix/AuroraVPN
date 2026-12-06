package dev.clustix.aurora.vpn

import dev.clustix.aurora.data.Server
import kotlinx.serialization.json.*

object CoreConfig {
    fun create(server: Server, secret: String, port: Int): String = buildJsonObject {
        put("log", buildJsonObject { put("level", "warn"); put("timestamp", true) })
        put("dns", buildJsonObject {
            put("servers", buildJsonArray {
                add(buildJsonObject { put("type", "https"); put("tag", "bootstrap"); put("server", "1.1.1.1") })
                add(buildJsonObject { put("type", "https"); put("tag", "remote"); put("server", "1.1.1.1"); put("detour", "proxy") })
            })
            put("final", "remote")
            put("strategy", "ipv4_only")
        })
        put("inbounds", buildJsonArray { add(buildJsonObject {
            put("type", "tun"); put("tag", "tun-in"); put("address", buildJsonArray { add("172.19.0.1/30"); add("fdfe:dcba:9876::1/126") })
            put("mtu", 1500); put("auto_route", true); put("strict_route", true); put("stack", "mixed")
        }) })
        put("outbounds", buildJsonArray {
            if (server.outbound["type"]?.jsonPrimitive?.content != "wireguard") add(JsonObject(server.outbound.toMutableMap().apply { put("tag", JsonPrimitive("proxy")) }))
            add(buildJsonObject { put("type", "direct"); put("tag", "direct") })
        })
        if (server.outbound["type"]?.jsonPrimitive?.content == "wireguard") put("endpoints", buildJsonArray { add(wireGuardEndpoint(server.outbound)) })
        put("route", buildJsonObject {
            put("rules", buildJsonArray { add(buildJsonObject { put("port", 53); put("action", "hijack-dns") }) })
            put("auto_detect_interface", true); put("final", "proxy"); put("default_domain_resolver", "bootstrap")
        })
        put("experimental", buildJsonObject { put("clash_api", buildJsonObject {
            put("external_controller", "127.0.0.1:$port"); put("secret", secret)
        }) })
    }.toString()
    private fun wireGuardEndpoint(profile: JsonObject): JsonObject {
        if (profile.containsKey("address")) return JsonObject(profile.toMutableMap().apply { put("tag", JsonPrimitive("proxy")) })
        return buildJsonObject {
            put("type", "wireguard"); put("tag", "proxy")
            put("address", requireNotNull(profile["local_address"]) { "Нет адреса WireGuard" })
            put("private_key", requireNotNull(profile["private_key"]) { "Нет private_key WireGuard" })
            profile["mtu"]?.let { put("mtu", it) }
            put("peers", buildJsonArray {
                val peers = profile["peers"]?.jsonArray ?: JsonArray(listOf(profile))
                peers.forEach { raw ->
                    val peer = raw.jsonObject
                    add(buildJsonObject {
                        put("address", requireNotNull(peer["server"]) { "Нет сервера WireGuard" })
                        put("port", requireNotNull(peer["server_port"]) { "Нет порта WireGuard" })
                        put("public_key", requireNotNull(peer["public_key"] ?: peer["peer_public_key"]) { "Нет public key WireGuard" })
                        put("allowed_ips", peer["allowed_ips"] ?: buildJsonArray { add("0.0.0.0/0"); add("::/0") })
                        peer["pre_shared_key"]?.let { put("pre_shared_key", it) }
                        peer["reserved"]?.let { put("reserved", it) }
                    })
                }
            })
        }
    }
}
