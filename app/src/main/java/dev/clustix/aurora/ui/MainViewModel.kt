package dev.clustix.aurora.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.clustix.aurora.AuroraApp
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.Server
import dev.clustix.aurora.data.SubscriptionDownloadException
import dev.clustix.aurora.data.UsageStatistics
import dev.clustix.aurora.vpn.LatencyResult
import dev.clustix.aurora.vpn.ServerLatency
import dev.clustix.aurora.vpn.TunnelRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as AuroraApp).repository
    val subscriptions = repository.subscriptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val preferences = repository.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Preferences())
    val usage = repository.usage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UsageStatistics())
    val status = TunnelRuntime.status
    val traffic = TunnelRuntime.traffic
    val logs = TunnelRuntime.logs
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val importResult = MutableStateFlow<Boolean?>(null)
    val importError = MutableStateFlow<String?>(null)
    val latency = MutableStateFlow<Map<String, LatencyResult>>(emptyMap())
    fun ping(server: Server) = pingAll(listOf(server))
    fun pingAll(servers: List<Server>) {
        if (latency.value.values.any { it == LatencyResult.Measuring }) return
        val targets = servers.distinctBy { it.id }
        if (targets.isEmpty()) return
        latency.update { it + targets.associate { server -> server.id to LatencyResult.Measuring } }
        viewModelScope.launch {
            try {
                for (server in targets) {
                    val result = try { ServerLatency.measure(server) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { LatencyResult.Unavailable }
                    latency.update { it + (server.id to result) }
                }
            } finally { latency.update { values -> values.mapValues { if (it.value == LatencyResult.Measuring) LatencyResult.Unavailable else it.value } } }
        }
    }
    fun import(input: String) {
        if (busy.value) return
        importResult.value = null
        importError.value = null
        viewModelScope.launch {
            busy.value = true
            try {
                repository.import(input)
                importResult.value = true
                message.value = "Профили добавлены"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val detail = if (e is SubscriptionDownloadException) e.message.orEmpty() else dev.clustix.aurora.vpn.DiagnosticText.safe(e)
                importError.value = detail
                importResult.value = false
                TunnelRuntime.log("Импорт: $detail", true)
            } finally { busy.value = false }
        }
    }
    fun refresh() = task { check(repository.refreshAll()) { "Не все подписки обновлены" }; message.value = "Подписки обновлены" }
    fun refreshOne(id: String) = task { repository.refreshOne(id); message.value = "Подписка обновлена" }
    fun remove(id: String) = task { repository.remove(id) }
    fun select(id: String) { viewModelScope.launch {
        val current = status.value
        if (current == dev.clustix.aurora.data.TunnelStatus.Disconnecting || current == dev.clustix.aurora.data.TunnelStatus.Connecting) return@launch
        if (repository.subscriptions.first().none { sub -> sub.servers.any { it.id == id } }) return@launch
        if (repository.preferences.first().selected == id && (current != dev.clustix.aurora.data.TunnelStatus.Connected || TunnelRuntime.activeSession?.serverId == id)) return@launch
        repository.preferences { it.copy(selected = id) }
        if (current == dev.clustix.aurora.data.TunnelStatus.Connected) {
            val context = getApplication<Application>()
            runCatching { context.startService(android.content.Intent(context, dev.clustix.aurora.vpn.AuroraVpnService::class.java).setAction(dev.clustix.aurora.vpn.AuroraVpnService.ACTION_SWITCH).putExtra(dev.clustix.aurora.vpn.AuroraVpnService.EXTRA_SERVER, id)) }.onFailure { message.value = "Не удалось переключить сервер" }
        }
    } }
    fun accent(value: String) { viewModelScope.launch { repository.preferences { it.copy(accent = value) } } }
    val release = MutableStateFlow<dev.clustix.aurora.data.ReleaseInfo?>(null)
    val checkingRelease = MutableStateFlow(false)
    fun refreshHours(hours: Int) { if (hours in dev.clustix.aurora.data.refreshIntervals) viewModelScope.launch { repository.preferences { it.copy(refreshHours = hours) } } }
    fun checkUpdate() { if (checkingRelease.value) return; viewModelScope.launch {
        checkingRelease.value = true; release.value = null
        try { release.value = dev.clustix.aurora.data.GithubUpdates.check() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { message.value = "Не удалось проверить обновление: ${e.message?.take(100) ?: "ошибка сети"}" }
        finally { checkingRelease.value = false }
    } }
    fun exportBackup(uri: android.net.Uri, progress: Boolean) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try { val prefs = repository.preferences.first(); val raw = if (progress) dev.clustix.aurora.data.BackupCodec.progress(repository.usage.first(), prefs.costume) else dev.clustix.aurora.data.BackupCodec.settings(prefs)
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt").use { requireNotNull(it).write(raw.toByteArray(Charsets.UTF_8)) }; message.value = "Резервная копия сохранена" }
        catch (e: CancellationException) { throw e } catch (_: Exception) { message.value = "Не удалось сохранить копию" }
    } }
    fun importBackup(uri: android.net.Uri) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try { val raw = getApplication<Application>().contentResolver.openInputStream(uri).use { dev.clustix.aurora.data.ProfileFile.read(requireNotNull(it)) }; val backup = dev.clustix.aurora.data.BackupCodec.decode(raw)
            if (backup.kind == "settings" && status.value in listOf(dev.clustix.aurora.data.TunnelStatus.Connected, dev.clustix.aurora.data.TunnelStatus.Connecting, dev.clustix.aurora.data.TunnelStatus.Disconnecting)) { message.value = "Сначала отключите VPN"; return@launch }
            val previous = repository.preferences.first(); val restored = repository.restoreBackup(backup)
            if (restored.launcherIcon != previous.launcherIcon) dev.clustix.aurora.LauncherIcons.select(getApplication<Application>(), restored.launcherIcon)
            message.value = if (backup.kind == "progress") "Прогресс восстановлен" else "Настройки восстановлены" }
        catch (e: CancellationException) { throw e } catch (_: Exception) { message.value = "Не удалось импортировать копию. Проверьте формат файла Aurora VPN." }
    } }
    fun uiStyle(value: String) { viewModelScope.launch { repository.preferences { it.copy(uiStyle = value) } } }
    fun themeMode(value: String) { viewModelScope.launch { repository.preferences { it.copy(themeMode = value) } } }
    fun wallpaper(value: String?) { viewModelScope.launch { repository.preferences { it.copy(wallpaper = value) } } }
    fun launcherIcon(value: String) { viewModelScope.launch {
        try { dev.clustix.aurora.LauncherIcons.select(getApplication<Application>(), value); repository.preferences { it.copy(launcherIcon = value) } }
        catch (_: Exception) { message.value = "Не удалось сменить иконку" }
    } }
    fun costume(id: String) { viewModelScope.launch { repository.selectCostume(id) } }
    fun claimDaily(id: String) { viewModelScope.launch { repository.claimDailyMission(id) } }
    fun smartConnect(value: Boolean) { viewModelScope.launch { repository.preferences { it.copy(smartConnect = value) } } }
    fun splitMode(value: String) { viewModelScope.launch { repository.preferences { it.copy(splitMode = value) } } }
    fun splitApp(value: String) { viewModelScope.launch { repository.preferences { it.copy(splitApps = if (value in it.splitApps) it.splitApps - value else it.splitApps + value) } } }
    fun autoApp(value: String) { viewModelScope.launch { repository.preferences { it.copy(autoApps = if (value in it.autoApps) it.autoApps - value else it.autoApps + value) } } }
    fun autoDisconnectOnExit(value: Boolean) { viewModelScope.launch { repository.preferences { it.copy(autoDisconnectOnExit = value) } } }
    fun addSite(input: String) {
        val domain = dev.clustix.aurora.data.normalizeSite(input) ?: run { message.value = "Введите корректный HTTPS-домен"; return }
        viewModelScope.launch { repository.preferences { if (it.autoSites.size < 100) it.copy(autoSites = it.autoSites + domain) else it } }
    }
    fun removeSite(domain: String) { viewModelScope.launch { repository.preferences { it.copy(autoSites = it.autoSites - domain) } } }
    fun dismissAchievements(ids: Set<String>) { viewModelScope.launch {
        try { repository.markAchievementsSeen(ids) } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message.value = "Не удалось сохранить отметку о достижении" }
    } }
    fun greetMascot() { viewModelScope.launch {
        try { repository.recordMascotGreeting() } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message.value = "Не удалось сохранить приветствие" }
    } }
    private fun task(block: suspend () -> Unit) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is SubscriptionDownloadException) {
                    TunnelRuntime.log("Обновление подписки: ${e.message}", true)
                    message.value = e.message?.take(180) ?: "Провайдер отклонил подписку"
                } else message.value = e.message?.takeIf { !it.contains("://") }?.take(160) ?: "Не удалось обработать подписку"
            }
            finally { busy.value = false }
        }
    }
}
