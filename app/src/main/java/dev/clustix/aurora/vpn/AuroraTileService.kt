package dev.clustix.aurora.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import dev.clustix.aurora.MainActivity
import dev.clustix.aurora.data.TunnelStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

class AuroraTileService : TileService() {
    private var observer: Job? = null
    override fun onStartListening() {
        observer?.cancel()
        observer = CoroutineScope(Dispatchers.Main.immediate).launch { TunnelRuntime.status.collect { status ->
            qsTile?.apply {
                state = when (status) { TunnelStatus.Connected -> Tile.STATE_ACTIVE; TunnelStatus.Connecting, TunnelStatus.Disconnecting -> Tile.STATE_UNAVAILABLE; else -> Tile.STATE_INACTIVE }
                label = "Aurora VPN"
                if (Build.VERSION.SDK_INT >= 29) subtitle = when (status) { TunnelStatus.Connected -> "Подключён"; TunnelStatus.Connecting -> "Подключение"; TunnelStatus.Disconnecting -> "Отключение"; else -> "Отключён" }
                updateTile()
            }
        } }
    }
    override fun onStopListening() { observer?.cancel(); observer = null }
    override fun onDestroy() { observer?.cancel(); super.onDestroy() }
    override fun onClick() {
        if (isLocked) { unlockAndRun { toggle() }; return }
        toggle()
    }
    private fun toggle() {
        when (TunnelRuntime.status.value) {
            TunnelStatus.Connected -> startService(Intent(this, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_STOP))
            TunnelStatus.Connecting, TunnelStatus.Disconnecting -> Unit
            else -> {
                if (VpnService.prepare(this) == null && runCatching { ContextCompat.startForegroundService(this, Intent(this, AuroraVpnService::class.java)) }.isSuccess) return
                val intent = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_TILE_CONNECT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
            }
        }
    }
}
