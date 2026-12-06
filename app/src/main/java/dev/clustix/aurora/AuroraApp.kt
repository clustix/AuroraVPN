package dev.clustix.aurora

import android.app.Application
import dev.clustix.aurora.data.Repository
import dev.clustix.aurora.data.SubscriptionWorker
import dev.clustix.aurora.vpn.TunnelRuntime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate

class AuroraApp : Application() {
    val repository by lazy { Repository(this) }
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    override fun onCreate() { super.onCreate()
        widgetScope.launch { repository.preferences.map { it.refreshHours }.distinctUntilChanged().collect { SubscriptionWorker.schedule(this@AuroraApp, it) } }
        val dates = flow { while (true) { emit(LocalDate.now()); delay(60_000) } }.distinctUntilChanged()
        widgetScope.launch { combine(repository.preferences, repository.usage, TunnelRuntime.status, dates) { prefs, stats, status, _ -> Triple(prefs, stats, status) }.collect { (prefs, stats, status) -> runCatching { AuroraWidgets.render(this@AuroraApp, prefs, stats, status) } } }
    }
    fun refreshWidgets(complete: () -> Unit) { widgetScope.launch { try { withTimeout(8_000) { AuroraWidgets.render(this@AuroraApp, repository.preferences.first(), repository.usage.first(), TunnelRuntime.status.value) } } catch (_: Exception) { } finally { complete() } } }
}
