package dev.clustix.aurora

import dev.clustix.aurora.data.SubscriptionParser
import dev.clustix.aurora.vpn.CoreConfig
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Base64

class SubscriptionParserTest {
    @Test fun subscriptionWithUnsupportedProfileKeepsUsableProfiles() {
        val input = "vless://11111111-2222-4333-8444-555555555555@example.org:443?type=xhttp\n" +
            "trojan://test-password@example.org:443"
        val profiles = SubscriptionParser.parse(input)
        assertEquals(1, profiles.size)
        assertEquals("trojan", profiles.single().outbound["type"]!!.jsonPrimitive.content)
    }
    private val id = "11111111-2222-4333-8444-555555555555"
    private fun b64(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())
    private fun parse(value: String) = SubscriptionParser.parse(value).single().outbound
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.child(key: String) = getValue(key).jsonObject
    private fun rejection(value: String) { assertTrue(runCatching { SubscriptionParser.parse(value) }.isFailure) }
    @Test fun vlessRealityPreservesVisionAndTls() {
        val p = parse("vless://$id@example.org:443?security=reality&sni=www.example.org&pbk=5qxVJmCymBQe2-JM8JZ6JmW0LgVyI4zA2PGMkdNDVQk&sid=0123&flow=xtls-rprx-vision#Test")
        assertEquals("vless", p.text("type")); assertEquals("xtls-rprx-vision", p.text("flow"))
        assertEquals("chrome", p.child("tls").child("utls").text("fingerprint"))
        assertEquals("www.example.org", p.child("tls").text("server_name"))
        assertEquals("0123", p.child("tls").child("reality").text("short_id"))
    }
    @Test fun vlessRealityAcceptsModernRawTransportAndParameterAliases() {
        val p = parse("vless://$id@example.org:443?security=REALITY&type=raw&serverName=www.example.org&publicKey=5qxVJmCymBQe2-JM8JZ6JmW0LgVyI4zA2PGMkdNDVQk%3D&shortId=0123&fingerprint=chrome")
        val tls = p.child("tls")
        assertNull(p["transport"])
        assertEquals("www.example.org", tls.text("server_name"))
        assertEquals("5qxVJmCymBQe2-JM8JZ6JmW0LgVyI4zA2PGMkdNDVQk", tls.child("reality").text("public_key"))
        assertEquals("0123", tls.child("reality").text("short_id"))
    }
    @Test fun realityInvalidCredentialsAndUnsupportedVerificationFailClearly() {
        val prefix = "vless://$id@example.org:443?security=reality"
        assertTrue(runCatching { parse("$prefix&pbk=invalid") }.isFailure)
        val correct = "$prefix&pbk=5qxVJmCymBQe2-JM8JZ6JmW0LgVyI4zA2PGMkdNDVQk"
        assertTrue(runCatching { parse("$correct&sid=123") }.isFailure)
        assertTrue(runCatching { parse("$correct&pqv=test") }.isFailure)
        assertTrue(runCatching { parse("$correct&allow_insecure=true") }.isFailure)
    }
    @Test fun vmessWebSocketBase64() {
        val p = parse("vmess://" + b64("""{"v":"2","ps":"VMess","add":"example.org","port":"443","id":"$id","aid":"0","scy":"auto","net":"ws","path":"/ws","host":"cdn.example.org","tls":"tls","sni":"example.org"}"""))
        assertEquals("vmess", p.text("type")); assertEquals("ws", p.child("transport").text("type"))
        assertEquals("cdn.example.org", p.child("transport").child("headers").text("Host"))
    }
    @Test fun hysteriaOneMapsAuthBandwidthObfs() {
        val p = parse("hysteria://example.org:443?auth=hello%3Aworld&upmbps=20&downmbps=100&obfs=xplus&obfsParam=secret&peer=cdn.example.org&alpn=h3")
        assertEquals("hysteria", p.text("type")); assertEquals("hello:world", p.text("auth_str"))
        assertEquals("20", p.text("up_mbps")); assertEquals("secret", p.text("obfs"))
        assertEquals("cdn.example.org", p.child("tls").text("server_name"))
    }
    @Test fun hysteriaTwoPasswordObfsAndHopping() {
        val p = parse("hy2://user%3Apass%2Bword@example.org:443?obfs=salamander&obfs-password=secret&mport=443,2000-3000&hopInterval=15&sni=example.org")
        assertEquals("hysteria2", p.text("type")); assertEquals("user:pass+word", p.text("password"))
        assertEquals("secret", p.child("obfs").text("password"))
        assertEquals("2000:3000", p["server_ports"]!!.jsonArray[1].jsonPrimitive.content)
        assertEquals("15s", p.text("hop_interval"))
    }
    @Test fun shadowsocksSip002PreservesPasswordColons() {
        val p = parse("ss://${b64("aes-128-gcm:pa:ss")}@example.org:8388#SS")
        assertEquals("shadowsocks", p.text("type")); assertEquals("pa:ss", p.text("password"))
    }
    @Test fun shadowsocksLegacyAnd2022Plugin() {
        val legacy = parse("ss://${b64("chacha20-ietf-poly1305:secret@example.org:8388")}#Legacy")
        assertEquals("example.org", legacy.text("server"))
        val p = parse("ss://2022-blake3-aes-128-gcm:MTExMTExMTExMTExMTExMQ%3D%3D@example.org:8388?plugin=v2ray-plugin%3Bmode%3Dwebsocket%3Bhost%3Dexample.org")
        assertEquals("2022-blake3-aes-128-gcm", p.text("method")); assertEquals("v2ray-plugin", p.text("plugin"))
        assertTrue(p.text("plugin_opts").contains("mode=websocket"))
    }
    @Test fun trojanHttpUpgrade() {
        val p = parse("trojan://pa%40ss@example.org:443?type=httpupgrade&host=cdn.example.org&path=%2Fupgrade")
        assertEquals("pa@ss", p.text("password")); assertEquals("httpupgrade", p.child("transport").text("type"))
        assertEquals("cdn.example.org", p.child("transport").text("host")); assertEquals("true", p.child("tls").text("enabled"))
    }
    @Test fun tuicOptions() {
        val p = parse("tuic://$id:pass@example.org:443?congestion_control=bbr&udp_relay_mode=native&zero_rtt_handshake=1&alpn=h3")
        assertEquals("tuic", p.text("type")); assertEquals("bbr", p.text("congestion_control")); assertEquals("true", p.text("zero_rtt_handshake"))
    }
    @Test fun anyTlsAndHttpProxy() {
        assertEquals("anytls", parse("anytls://secret@example.org:443?sni=example.org").text("type"))
        val p = parse("https://alice:pa%3Ass@example.org:8443")
        assertEquals("http", p.text("type")); assertEquals("pa:ss", p.text("password")); assertEquals("true", p.child("tls").text("enabled"))
    }
    @Test fun socksIpv6AndDefaultPort() {
        val p = parse("socks5://alice:secret@[2001:db8::1]#IPv6")
        assertEquals("2001:db8::1", p.text("server")); assertEquals("1080", p.text("server_port")); assertEquals("5", p.text("version"))
    }
    @Test fun wsEarlyDataSeparatesPath() {
        val p = parse("vless://$id@example.org:443?security=tls&type=ws&path=%2Fws%3Fed%3D2048")
        assertEquals("/ws", p.child("transport").text("path")); assertEquals("2048", p.child("transport").text("max_early_data"))
    }
    @Test fun wireguardConfiguration() {
        val key = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
        val p = parse("""[Interface]
PrivateKey = $key
Address = 10.0.0.2/32, fd00::2/128
[Peer]
PublicKey = $key
Endpoint = example.org:51820
AllowedIPs = 0.0.0.0/0, ::/0
""")
        assertEquals("wireguard", p.text("type")); assertEquals(2, p["address"]!!.jsonArray.size)
        assertEquals("51820", p["peers"]!!.jsonArray.first().jsonObject.text("port"))
    }
    @Test fun base64SubscriptionAndDeduplication() {
        val link = "trojan://secret@example.org:443"
        assertEquals(1, SubscriptionParser.parse(b64("$link\n$link")).size)
    }
    @Test fun jsonAndNativeTypesArePreserved() {
        val p = parse("""{"outbounds":[{"type":"direct","tag":"direct"},{"type":"anytls","server":"example.org","server_port":443,"password":"secret","tls":{"enabled":true}}]}""")
        assertEquals("anytls", p.text("type"))
    }
    @Test fun unsupportedVariantsFailExplicitly() {
        rejection("vless://$id@example.org:443?type=xhttp")
        rejection("vless://$id@example.org:443?encryption=mlkem768x25519plus")
        rejection("hysteria://example.org:443?protocol=faketcp")
        rejection("ss://aes-128-gcm:secret@example.org:8388?plugin=unknown")
        rejection("vless://broken@example.org:443")
        rejection("trojan://secret@example.org:99999")
        rejection("""{"outbounds":[{"protocol":"vless","streamSettings":{"network":"xhttp"}}]}""")
    }
    @Test fun generateConfigurationsForNativeValidation() {
        val key = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
        val profiles = listOf(
            "vless://$id@example.org:443?security=tls",
            "vless://$id@example.org:443?security=reality&sni=example.org&pbk=5qxVJmCymBQe2-JM8JZ6JmW0LgVyI4zA2PGMkdNDVQk&sid=0123&flow=xtls-rprx-vision",
            "trojan://secret@example.org:443",
            "ss://${b64("aes-128-gcm:secret")}@example.org:8388",
            "ss://2022-blake3-aes-128-gcm:MTExMTExMTExMTExMTExMQ%3D%3D@example.org:8388",
            "hysteria://example.org:443?auth=secret&upmbps=20&downmbps=100",
            "hy2://secret@example.org:443?obfs=salamander&obfs-password=secret",
            "tuic://$id:secret@example.org:443?alpn=h3",
            "anytls://secret@example.org:443",
            "socks5://alice:secret@example.org:1080",
            "https://alice:secret@example.org:443",
            "vmess://" + b64("""{"add":"example.org","port":443,"id":"$id","net":"ws","tls":"tls","path":"/ws"}"""),
            """[Interface]
PrivateKey=$key
Address=10.0.0.2/32
[Peer]
PublicKey=$key
Endpoint=example.org:51820
AllowedIPs=0.0.0.0/0
"""
        )
        val dir = File("build/protocol-configs").apply { mkdirs() }
        profiles.forEachIndexed { index, raw ->
            val server = SubscriptionParser.parse(raw).single()
            File(dir, "%02d-%s.json".format(index, server.outbound.text("type"))).writeText(CoreConfig.create(server, "test-secret", 49021))
        }
        assertEquals(13, profiles.size)
    }
    @Test fun canonicalHysteriaPortHoppingUri() {
        val p = parse("hy2://secret@example.org:443,2000-3000/?sni=example.org")
        assertEquals("443", p.text("server_port"))
        assertEquals("2000:3000", p["server_ports"]!!.jsonArray[1].jsonPrimitive.content)
    }
    @Test fun wsEarlyDataPreservesOtherQueryParameters() {
        val p = parse("vless://$id@example.org:443?security=tls&type=ws&path=%2Fws%3Fed%3D2048%26token%3Dtest")
        assertEquals("/ws?token=test", p.child("transport").text("path"))
    }

}
