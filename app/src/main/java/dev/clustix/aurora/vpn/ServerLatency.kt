package dev.clustix.aurora.vpn

import dev.clustix.aurora.data.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

sealed interface LatencyResult {
    data object Measuring : LatencyResult
    data class Measured(val milliseconds: Long, val viaTunnel: Boolean) : LatencyResult
    data object Unavailable : LatencyResult
    data object ConnectFirst : LatencyResult
}

object ServerLatency {
    fun supportsTcp(server: Server): Boolean {
        val outbound = server.outbound
        val type = (outbound["type"] as? JsonPrimitive)?.contentOrNull
        val transport = ((outbound["transport"] as? JsonObject)?.get("type") as? JsonPrimitive)?.contentOrNull
        return type in setOf("vless", "vmess", "trojan", "shadowsocks", "anytls", "socks", "http", "ssh", "shadowtls") &&
            transport != "quic" && (outbound["network"] as? JsonPrimitive)?.contentOrNull != "udp"
    }

    suspend fun measure(server: Server): LatencyResult {
        val session = TunnelRuntime.activeSession
        if (session?.serverId == server.id && TunnelRuntime.status.value == dev.clustix.aurora.data.TunnelStatus.Connected) {
            val delay = session.stats.measureDelay()
            return if (delay != null && TunnelRuntime.activeSession === session) LatencyResult.Measured(delay, true) else LatencyResult.Unavailable
        }
        if (!supportsTcp(server)) return LatencyResult.ConnectFirst
        return withContext(Dispatchers.IO) {
            val host = (server.outbound["server"] as? JsonPrimitive)?.contentOrNull
            val port = (server.outbound["server_port"] as? JsonPrimitive)?.intOrNull
            if (host.isNullOrBlank() || port == null || port !in 1..65535) return@withContext LatencyResult.Unavailable
            try {
                val destination = InetSocketAddress(host, port)
                if (destination.isUnresolved) return@withContext LatencyResult.Unavailable
                Socket().use { socket ->
                    val start = System.nanoTime()
                    socket.connect(destination, 3500)
                    LatencyResult.Measured(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start).coerceAtLeast(1), false)
                }
            } catch (_: java.io.IOException) { LatencyResult.Unavailable }
        }
    }
}
