package dev.clustix.aurora

import android.Manifest
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import dev.clustix.aurora.data.TunnelStatus
import dev.clustix.aurora.data.ProfileFile
import dev.clustix.aurora.ui.*
import dev.clustix.aurora.vpn.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private var pendingSite: String? = null
    private var siteJob: kotlinx.coroutines.Job? = null
    private val sitePermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val domain = pendingSite; pendingSite = null
        if (it.resultCode == RESULT_OK && domain != null) launchSite(domain)
        else model.message.value = "Для открытия сайта нужно разрешение VPN"
    }
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) startTunnel() }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { togglePrepared() }
    private val qr = registerForActivityResult(ScanContract()) { result ->
        result.contents?.takeIf { it.isNotBlank() }?.let { incoming.value = IncomingProfile(it, "QR-код") }
    }
    private val profileFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val content = contentResolver.openInputStream(uri).use { ProfileFile.read(requireNotNull(it)) }
                incoming.value = IncomingProfile(content, "Файл конфигурации")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { model.importError.value = "Не удалось прочитать файл. Выберите текстовый профиль, JSON или список ссылок (до 8 МБ)." }
        }
    }
    private val backgroundFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            model.wallpaper(uri.toString())
        } catch (_: Exception) { model.message.value = "Не удалось сохранить доступ к изображению" }
    }
    private val settingsExport = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.exportBackup(it, false) } }
    private val progressExport = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.exportBackup(it, true) } }
    private val backupImport = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::importBackup) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AuroraScreen(model, ::toggle, ::scanQr, { profileFile.launch(arrayOf("*/*")) }, { backgroundFile.launch(arrayOf("image/*")) }, { settingsExport.launch("aurora-settings.json") }, { progressExport.launch("aurora-progress.json") }, { backupImport.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, ::openSite) }
        if (savedInstanceState == null) accept(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); accept(intent) }
    override fun onResume() {
        super.onResume()
        if (AutoConnectConsent.requested(this) && !TunnelRuntime.autoMonitoring.value && hasUsageAccess(this) && VpnService.prepare(this) == null &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)) {
            runCatching { ContextCompat.startForegroundService(this, Intent(this, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_MONITOR)) }
        }
    }
    private fun accept(intent: Intent?) {
        if (intent?.action == ACTION_TILE_CONNECT) { if (TunnelRuntime.status.value !in listOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Disconnecting)) toggle(); return }
        if (intent?.action == ACTION_LAUNCH_APP) {
            val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: return
            lifecycleScope.launch {
                val prefs = (application as AuroraApp).repository.preferences.first()
                if (pkg !in prefs.autoApps || pkg == packageName) return@launch
                if ((prefs.splitMode == "only" && pkg !in prefs.splitApps) || (prefs.splitMode == "except" && pkg in prefs.splitApps)) { model.message.value = "Приложение исключено из VPN в Split Tunneling"; return@launch }
                val launchIntent = packageManager.getLaunchIntentForPackage(pkg) ?: return@launch
                if (TunnelRuntime.status.value !in listOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Disconnecting)) toggle()
                val connected = withTimeoutOrNull(90_000L) { TunnelRuntime.status.first { it == TunnelStatus.Connected } }
                if (connected != null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) startActivity(launchIntent)
                else model.message.value = "Не удалось подключить VPN для приложения"
            }
            return
        }
        intent?.dataString?.takeIf { link -> link.substringBefore("://").lowercase() in dev.clustix.aurora.data.SubscriptionParser.schemes + setOf("happ", "v2raytun") }?.let { incoming.value = IncomingProfile(it, "Внешняя ссылка") }
    }
    private fun toggle() {
        if (TunnelRuntime.status.value == TunnelStatus.Disconnecting) return
        if (TunnelRuntime.status.value in listOf(TunnelStatus.Connected, TunnelStatus.Connecting)) { startService(Intent(this, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_STOP)); return }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else togglePrepared()
    }
    private fun togglePrepared() {
        val request = VpnService.prepare(this)
        if (request != null) permission.launch(request) else startTunnel()
    }
    private fun startTunnel() { ContextCompat.startForegroundService(this, Intent(this, AuroraVpnService::class.java)) }
    private fun openSite(domain: String) {
        if (siteJob?.isActive == true || pendingSite != null) return
        val request = VpnService.prepare(this)
        if (request != null) { pendingSite = domain; sitePermission.launch(request) } else launchSite(domain)
    }
    private fun launchSite(domain: String) {
        siteJob = lifecycleScope.launch {
            val repo = (application as AuroraApp).repository
            val prefs = repo.preferences.first()
            if (domain !in prefs.autoSites || dev.clustix.aurora.data.normalizeSite(domain) != domain) return@launch
            if (prefs.splitMode != "all") { model.message.value = "Для запуска сайта выберите «Все приложения» в Split Tunneling"; return@launch }
            if (repo.subscriptions.first().none { it.servers.isNotEmpty() }) { model.message.value = "Сначала добавьте сервер"; return@launch }
            if (TunnelRuntime.status.value == TunnelStatus.Disconnecting) { model.message.value = "Дождитесь завершения переключения VPN"; return@launch }
            try {
                val needsStart = TunnelRuntime.status.value in listOf(TunnelStatus.Disconnected, TunnelStatus.Error)
                if (needsStart) startTunnel() else startService(Intent(this@MainActivity, AuroraVpnService::class.java))
                model.message.value = "Подключаем VPN для сайта"
                val ready = withTimeoutOrNull(90_000L) {
                    if (needsStart && withTimeoutOrNull(10_000L) { TunnelRuntime.status.first { it == TunnelStatus.Connecting || it == TunnelStatus.Connected } } == null) return@withTimeoutOrNull null
                    TunnelRuntime.status.first { it != TunnelStatus.Connecting }
                }
                if (ready == TunnelStatus.Connected && TunnelRuntime.status.value == TunnelStatus.Connected && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://$domain/")).addCategory(Intent.CATEGORY_BROWSABLE))
                } else model.message.value = "Сайт не открыт: VPN не подключён"
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { model.message.value = "Не удалось открыть сайт через VPN" }
        }
    }
    private fun scanQr() {
        qr.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Наведите камеру на QR-код подписки")
            setBeepEnabled(false)
            setOrientationLocked(true)
        })
    }
    data class IncomingProfile(val content: String, val source: String)
    companion object {
        const val ACTION_TILE_CONNECT = "dev.clustix.aurora.TILE_CONNECT"
        const val ACTION_LAUNCH_APP = "dev.clustix.aurora.LAUNCH_APP"
        const val EXTRA_PACKAGE = "package_name"
        val incoming = kotlinx.coroutines.flow.MutableStateFlow<IncomingProfile?>(null)
    }
}
