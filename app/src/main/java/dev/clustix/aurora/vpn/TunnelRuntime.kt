package dev.clustix.aurora.vpn

import dev.clustix.aurora.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object TunnelRuntime {
    @Volatile var realityVerificationFailed = false
    data class ActiveSession(val serverId: String, val stats: CoreStats)
    @Volatile var activeSession: ActiveSession? = null
    private val mutableStatus = MutableStateFlow(TunnelStatus.Disconnected)
    private val mutableTraffic = MutableStateFlow(Traffic())
    private val mutableLogs = MutableStateFlow<List<LogEntry>>(emptyList())
    val status = mutableStatus.asStateFlow()
    val traffic = mutableTraffic.asStateFlow()
    val logs = mutableLogs.asStateFlow()
    val autoMonitoring = MutableStateFlow(false)
    fun status(value: TunnelStatus) { mutableStatus.value = value }
    fun transition(from: TunnelStatus, to: TunnelStatus) = mutableStatus.compareAndSet(from, to)
    fun traffic(value: Traffic) { mutableTraffic.value = value }
    @Synchronized fun log(text: String, error: Boolean = false) {
        mutableLogs.value = (listOf(LogEntry(text = text, error = error)) + mutableLogs.value).take(150)
    }
}
