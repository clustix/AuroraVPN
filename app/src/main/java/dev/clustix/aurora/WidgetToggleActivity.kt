package dev.clustix.aurora

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dev.clustix.aurora.data.TunnelStatus
import dev.clustix.aurora.vpn.AuroraVpnService
import dev.clustix.aurora.vpn.TunnelRuntime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WidgetToggleActivity : ComponentActivity() {
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) connect() else finish()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        when (TunnelRuntime.status.value) {
            TunnelStatus.Connected -> { startService(Intent(this, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_STOP)); finish() }
            TunnelStatus.Connecting, TunnelStatus.Disconnecting -> finish()
            else -> lifecycleScope.launch {
                if ((application as AuroraApp).repository.subscriptions.first().none { it.servers.isNotEmpty() }) {
                    Toast.makeText(this@WidgetToggleActivity, "Сначала добавьте сервер", Toast.LENGTH_SHORT).show(); finish(); return@launch
                }
                val request = VpnService.prepare(this@WidgetToggleActivity)
                if (request == null) connect() else permission.launch(request)
            }
        }
    }
    private fun connect() {
        if (VpnService.prepare(this) == null && TunnelRuntime.status.value !in listOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Disconnecting)) {
            runCatching { ContextCompat.startForegroundService(this, Intent(this, AuroraVpnService::class.java)) }.onFailure { Toast.makeText(this, "Не удалось запустить VPN", Toast.LENGTH_SHORT).show() }
        }
        finish()
    }
}
