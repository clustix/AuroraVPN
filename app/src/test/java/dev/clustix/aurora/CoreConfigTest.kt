package dev.clustix.aurora

import dev.clustix.aurora.data.Server
import dev.clustix.aurora.vpn.CoreConfig
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CoreConfigTest {
    private val outbound = buildJsonObject {
        put("type", "trojan"); put("tag", "Provider name"); put("server", "vpn.example.org"); put("server_port", 443); put("password", "test-password")
        put("tls", buildJsonObject { put("enabled", true); put("server_name", "vpn.example.org") })
    }
    private fun config() = Json.parseToJsonElement(CoreConfig.create(Server("test", "Test", outbound), "session-secret", 49021)).jsonObject
    @Test fun outboundPreservesCredentialsAndUsesStableTag() {
        val proxy = config()["outbounds"]!!.jsonArray.first().jsonObject
        assertEquals("proxy", proxy["tag"]!!.jsonPrimitive.content)
        assertEquals("test-password", proxy["password"]!!.jsonPrimitive.content)
        assertEquals(outbound["tls"], proxy["tls"])
        assertEquals("Provider name", outbound["tag"]!!.jsonPrimitive.content)
    }
    @Test fun bootstrapDoesNotDependOnProxyDns() {
        val value = config()
        val dns = value["dns"]!!.jsonObject
        val servers = dns["servers"]!!.jsonArray.map { it.jsonObject }
        assertNull(servers.first { it["tag"]!!.jsonPrimitive.content == "bootstrap" }["detour"])
        assertEquals("proxy", servers.first { it["tag"]!!.jsonPrimitive.content == "remote" }["detour"]!!.jsonPrimitive.content)
        assertEquals("remote", dns["final"]!!.jsonPrimitive.content)
        assertEquals("bootstrap", value["route"]!!.jsonObject["default_domain_resolver"]!!.jsonPrimitive.content)
    }
    @Test fun localApiRequiresSessionSecretAndBothIpFamiliesEnterTun() {
        val value = config()
        val api = value["experimental"]!!.jsonObject["clash_api"]!!.jsonObject
        assertEquals("127.0.0.1:49021", api["external_controller"]!!.jsonPrimitive.content)
        assertEquals("session-secret", api["secret"]!!.jsonPrimitive.content)
        val tun = value["inbounds"]!!.jsonArray.first().jsonObject
        assertEquals(2, tun["address"]!!.jsonArray.size)
        File("build").mkdirs()
        File("build/core-config-test.json").writeText(value.toString())
    }
    @Test fun wireguardUsesEndpointInsteadOfDeprecatedOutbound() {
        val profile = buildJsonObject {
            put("type", "wireguard"); put("private_key", "test"); put("local_address", buildJsonArray { add("10.0.0.2/32") })
            put("server", "example.org"); put("server_port", 51820); put("peer_public_key", "public-test")
        }
        val result = Json.parseToJsonElement(CoreConfig.create(Server("wg", "WG", profile), "secret", 49021)).jsonObject
        assertEquals("wireguard", result["endpoints"]!!.jsonArray.single().jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("proxy", result["endpoints"]!!.jsonArray.single().jsonObject["tag"]!!.jsonPrimitive.content)
        assertEquals(1, result["outbounds"]!!.jsonArray.size)
        assertEquals("public-test", result["endpoints"]!!.jsonArray.single().jsonObject["peers"]!!.jsonArray.single().jsonObject["public_key"]!!.jsonPrimitive.content)
    }

}
