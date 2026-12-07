package dev.clustix.aurora.vpn

import android.app.*
import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import dev.clustix.aurora.AuroraApp
import dev.clustix.aurora.MainActivity
import dev.clustix.aurora.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.net.ServerSocket
import java.util.UUID
import java.time.LocalDate

class AuroraVpnService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var engine: LibboxEngine? = null
    private var connection: Job? = null
    private var monitor: Job? = null
    private var monitorToken: Any? = null
    private var automaticConnection = false
    private var pendingServer: String? = null
    private val main = Handler(Looper.getMainLooper())
    private var destroyed = false
    companion object {
        const val ACTION_STOP = "dev.clustix.aurora.STOP"
        const val ACTION_MONITOR = "dev.clustix.aurora.MONITOR_APPS"
        const val ACTION_STOP_MONITOR = "dev.clustix.aurora.STOP_MONITOR"
        const val ACTION_SWITCH = "dev.clustix.aurora.SWITCH_SERVER"
        const val EXTRA_SERVER = "server_id"
    }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("vpn", "VPN-подключение", NotificationManager.IMPORTANCE_LOW))
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (AutoConnectConsent.requested(this)) enableMonitor() else stopSelf()
            return if (monitor != null) START_STICKY else START_NOT_STICKY
        }
        if (intent.action == ACTION_MONITOR) { enableMonitor(); return if (monitor != null) START_STICKY else START_NOT_STICKY }
        if (intent?.action == ACTION_STOP_MONITOR) { disableMonitor(); return START_NOT_STICKY }
        if (intent.action == ACTION_SWITCH) {
            val id = intent.getStringExtra(EXTRA_SERVER) ?: return START_NOT_STICKY
            if (connection != null) { automaticConnection = false; pendingServer = id; requestStop(clearSwitch = false) }
            return if (monitor != null) START_STICKY else START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP || intent?.action == "STOP") { requestStop(); return if (monitor != null) START_STICKY else START_NOT_STICKY }
        return startConnection()
    }
    private fun startConnection(automatic: Boolean = false, forcedServer: String? = null): Int {
        if (connection != null) { if (!automatic) automaticConnection = false; return if (monitor != null) START_STICKY else START_NOT_STICKY }
        try { startForeground(1, notification("Подключение…")) }
        catch (e: Exception) {
            TunnelRuntime.log("Foreground service: " + DiagnosticText.safe(e), true)
            TunnelRuntime.status(TunnelStatus.Error)
            stopSelf()
            return START_NOT_STICKY
        }
        automaticConnection = automatic
        TunnelRuntime.status(TunnelStatus.Connecting)
        var failed = false
        val job = scope.launch(start = CoroutineStart.LAZY) {
            TunnelRuntime.realityVerificationFailed = false
            TunnelRuntime.traffic(Traffic())
            var session: TunnelRuntime.ActiveSession? = null
            var usageStartedAt: Long? = null
            val usageId = UUID.randomUUID().toString()
            val repository = (application as AuroraApp).repository
            suspend fun persistUsage() {
                val started = usageStartedAt ?: return
                val traffic = TunnelRuntime.traffic.value
                repository.recordUsage(UsageCheckpoint(usageId, (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L), traffic.received, traffic.sent), LocalDate.now().toString())
            }
            var stage = "Разрешение VPN"
            try {
                check(prepare(this@AuroraVpnService) == null) { "Нет разрешения VPN" }
                val prefs = repository.preferences.first()
                val selected = prefs.selected
                val servers = repository.subscriptions.first().flatMap { it.servers }
                val fallback = if (forcedServer != null) servers.firstOrNull { it.id == forcedServer } ?: error("Сервер больше недоступен") else servers.firstOrNull { it.id == selected } ?: servers.firstOrNull() ?: error("Добавьте подписку")
                val server = if (prefs.smartConnect && forcedServer == null) {
                    stage = "Smart Connect"
                    var best: Server? = null
                    var fastest = Long.MAX_VALUE
                    withTimeoutOrNull(12_000L) {
                        for (candidate in (listOf(fallback) + servers).distinctBy { it.id }.filter(ServerLatency::supportsTcp)) {
                            ensureActive()
                            val result = ServerLatency.measure(candidate)
                            if (result is LatencyResult.Measured && result.milliseconds < fastest) { fastest = result.milliseconds; best = candidate }
                        }
                    }
                    (best ?: fallback).also { repository.preferences { p -> p.copy(selected = it.id) } }
                } else fallback
                val secret = UUID.randomUUID().toString()
                val port = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { it.localPort }
                stage = "Запуск sing-box"
                val current = LibboxEngine(this@AuroraVpnService, prefs)
                engine = current
                ensureActive()
                current.start(CoreConfig.create(server, secret, port))
                ensureActive()
                val stats = CoreStats(port, secret)
                stage = "Проверка соединения"
                val delay = stats.measureDelay()
                ensureActive()
                if (delay == null && TunnelRuntime.realityVerificationFailed) {
                    error("REALITY не подтвердил подлинность сервера. Проверьте актуальность профиля, дату устройства и совместимость сервера с sing-box.")
                }
                TunnelRuntime.traffic(Traffic(ping = delay))
                session = TunnelRuntime.ActiveSession(server.id, stats)
                TunnelRuntime.activeSession = session
                if (!TunnelRuntime.transition(TunnelStatus.Connecting, TunnelStatus.Connected)) throw CancellationException("VPN stopping")
                usageStartedAt = SystemClock.elapsedRealtime()
                TunnelRuntime.log(if (delay != null) "Туннель запущен, проверка сервера успешна (${delay} мс)" else "Туннель запущен, доступность внешнего сервера не подтверждена")
                main.post {
                    if (TunnelRuntime.status.value == TunnelStatus.Connected && !destroyed) getSystemService(NotificationManager::class.java).notify(1, notification("VPN подключён"))
                }
                coroutineScope {
                    val accounting = launch {
                        while (isActive) {
                            try { persistUsage() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                            delay(5000)
                        }
                    }
                    try { stats.observe() } finally { accounting.cancel() }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                if (isActive && TunnelRuntime.status.value != TunnelStatus.Disconnecting) {
                    failed = true
                    TunnelRuntime.log("$stage: " + DiagnosticText.safe(e), true)
                }
            } finally {
                if (usageStartedAt != null) withContext(NonCancellable) {
                    try { withTimeoutOrNull(2000L) { persistUsage() } } catch (_: Exception) { }
                }
                if (TunnelRuntime.activeSession === session) TunnelRuntime.activeSession = null
                engine?.close(); engine = null
            }
        }
        connection = job
        job.invokeOnCompletion {
            main.post {
                if (connection === job) {
                    connection = null
                    val nextServer = pendingServer
                    pendingServer = null
                    if (!destroyed && nextServer != null) {
                        TunnelRuntime.traffic(Traffic())
                        TunnelRuntime.log("Переключение сервера")
                        startConnection(automaticConnection, nextServer)
                        return@post
                    }
                    automaticConnection = false
                    if (failed && TunnelRuntime.status.value != TunnelStatus.Disconnecting) TunnelRuntime.status(TunnelStatus.Error)
                    else {
                        TunnelRuntime.status(TunnelStatus.Disconnected)
                        TunnelRuntime.log("VPN отключён")
                    }
                    TunnelRuntime.traffic(Traffic())
                    if (!destroyed) {
                        if (monitor != null) getSystemService(NotificationManager::class.java).notify(1, notification("Автоподключение ожидает приложение"))
                        else { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                    }
                }
            }
        }
        job.start()
        return if (monitor != null) START_STICKY else START_NOT_STICKY
    }
    private fun requestStop(clearSwitch: Boolean = true) {
        if (clearSwitch) pendingServer = null
        val job = connection
        if (job == null) { if (monitor == null) stopSelf(); return }
        if (TunnelRuntime.status.value != TunnelStatus.Disconnecting) {
            TunnelRuntime.status(TunnelStatus.Disconnecting)
            TunnelRuntime.log("Остановка VPN")
            getSystemService(NotificationManager::class.java).notify(1, notification("Отключение…"))
        }
        job.cancel()
        engine?.requestStop()
    }
    private fun enableMonitor() {
        if (monitor != null) return
        if (!hasUsageAccess(this) || prepare(this) != null) {
            AutoConnectConsent.set(this, false)
            TunnelRuntime.log("Автоподключение: необходим доступ к статистике приложений и разрешение VPN", true)
            if (connection == null) stopSelf()
            return
        }
        if (connection == null) {
            try { startForeground(1, notification("Автоподключение ожидает приложение", monitoring = true)) }
            catch (_: Exception) { TunnelRuntime.log("Не удалось запустить наблюдение за приложениями", true); stopSelf(); return }
        }
        TunnelRuntime.autoMonitoring.value = true
        AutoConnectConsent.set(this, true)
        val repo = (application as AuroraApp).repository
        val token = Any()
        monitorToken = token
        val policy = AutoConnectionPolicy()
        monitor = scope.launch {
            val events = ForegroundAppMonitor(this@AuroraVpnService)
            val prefsState = repo.preferences.stateIn(this)
            val serversState = repo.subscriptions.map { subscriptions -> subscriptions.any { it.servers.isNotEmpty() } }.stateIn(this)
            var foreground: String? = null
            while (isActive) {
                if (!hasUsageAccess(this@AuroraVpnService) || prepare(this@AuroraVpnService) != null) {
                    main.post { if (monitorToken === token) disableMonitor() }; break
                }
                val change = runCatching { events.next() }.getOrNull()
                if (change != null) foreground = change.packageName
                val pkg = foreground
                val prefs = prefsState.value
                val eligible = pkg != null && pkg != packageName && !getSystemService(KeyguardManager::class.java).isDeviceLocked && prefs.shouldAutoConnect(pkg)
                val hasServers = serversState.value
                main.post {
                    if (monitorToken !== token || destroyed) return@post
                    when (policy.evaluate(SystemClock.elapsedRealtime(), eligible, change != null, TunnelRuntime.status.value, automaticConnection, prefs.autoDisconnectOnExit, hasServers)) {
                        AutoConnectionAction.Start -> if (connection == null) startConnection(automatic = true)
                        AutoConnectionAction.Stop -> if (automaticConnection && connection != null) { TunnelRuntime.log("Автоподключение: выход из выбранных приложений"); requestStop() }
                        AutoConnectionAction.None -> Unit
                    }
                }
                delay(750)
            }
        }
        if (connection != null) getSystemService(NotificationManager::class.java).notify(1, notification(if (TunnelRuntime.status.value == TunnelStatus.Connected) "VPN подключён" else "Подключение…"))
    }
    private fun disableMonitor() {
        AutoConnectConsent.set(this, false)
        monitorToken = null; monitor?.cancel(); monitor = null; automaticConnection = false; TunnelRuntime.autoMonitoring.value = false
        if (connection == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        else getSystemService(NotificationManager::class.java).notify(1, notification(if (TunnelRuntime.status.value == TunnelStatus.Connected) "VPN подключён" else "Подключение…"))
    }
    override fun onRevoke() { main.post { disableMonitor(); requestStop() } }
    override fun onDestroy() {
        destroyed = true
        monitorToken = null
        TunnelRuntime.autoMonitoring.value = false
        if (connection != null && TunnelRuntime.status.value != TunnelStatus.Error) TunnelRuntime.status(TunnelStatus.Disconnecting)
        scope.cancel()
        engine?.requestStop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    private fun notification(text: String, monitoring: Boolean = monitor != null): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, AuroraVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val disable = PendingIntent.getService(this, 2, Intent(this, AuroraVpnService::class.java).setAction(ACTION_STOP_MONITOR), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, "vpn").setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("Aurora VPN").setContentText(text).setContentIntent(open).setOngoing(true)
        if (connection != null || !monitoring || !text.startsWith("Автоподключение")) builder.addAction(0, "Отключить VPN", stop)
        if (monitoring) builder.addAction(0, "Выключить авто", disable)
        return builder.build()
    }
}
