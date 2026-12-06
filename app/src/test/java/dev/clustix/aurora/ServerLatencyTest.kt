package dev.clustix.aurora

import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.Server
import dev.clustix.aurora.vpn.ServerLatency
import dev.clustix.aurora.vpn.LatencyResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class ServerLatencyTest {
    private fun server(type: String, transport: String? = null, network: String? = null): Server = Server("test", "Test", buildJsonObject {
        put("type", type)
        if (transport != null) put("transport", buildJsonObject { put("type", transport) })
        if (network != null) put("network", network)
    })

    @Test fun tcpProtocolsSupportOfflineLatency() {
        assertTrue(ServerLatency.supportsTcp(server("vless", "ws")))
        assertTrue(ServerLatency.supportsTcp(server("trojan")))
        assertTrue(ServerLatency.supportsTcp(server("shadowsocks")))
    }

    @Test fun udpProtocolsNeverPretendTcpProbeIsValid() {
        assertFalse(ServerLatency.supportsTcp(server("hysteria2")))
        assertFalse(ServerLatency.supportsTcp(server("tuic")))
        assertFalse(ServerLatency.supportsTcp(server("wireguard")))
        assertFalse(ServerLatency.supportsTcp(server("vless", "quic")))
        assertFalse(ServerLatency.supportsTcp(server("shadowsocks", network = "udp")))
    }

    @Test fun existingSettingsGetDefaultAccentWithoutLosingSelection() {
        val saved = Json { ignoreUnknownKeys = true }.decodeFromString<Preferences>("""{"glass":true,"selected":"server-1"}""")
        assertEquals("mint", saved.accent)
        assertEquals("server-1", saved.selected)
    }

    @Test fun oldSettingsKeepChosenAccentRegardlessOfOldStyle() {
        val saved = Json { ignoreUnknownKeys = true }.decodeFromString<Preferences>("""{"glass":false,"accent":"rose","selected":"server-1","picture":"file:///example"}""")
        assertEquals("rose", saved.accent)
        assertEquals("server-1", saved.selected)
    }

    @Test fun tcpLatencyMeasuresARealLocalConnection() = runBlocking {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { listener ->
            val outbound = buildJsonObject {
                put("type", "vless")
                put("server", "127.0.0.1")
                put("server_port", listener.localPort)
            }
            val result = ServerLatency.measure(Server("test-loopback", "Local server", outbound))
            assertTrue(result is LatencyResult.Measured)
            result as LatencyResult.Measured
            assertFalse(result.viaTunnel)
            assertTrue(result.milliseconds >= 1)
        }
    }
}
