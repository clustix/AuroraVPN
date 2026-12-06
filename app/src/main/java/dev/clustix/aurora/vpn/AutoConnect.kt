package dev.clustix.aurora.vpn

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.TunnelStatus

internal fun hasUsageAccess(context: Context): Boolean {
    val ops = context.getSystemService(AppOpsManager::class.java)
    return runCatching {
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}

internal object AutoConnectConsent {
    private fun store(context: Context) = context.getSharedPreferences("auto_connect_consent", Context.MODE_PRIVATE)
    fun requested(context: Context) = store(context).getBoolean("enabled", false)
    fun set(context: Context, enabled: Boolean) { store(context).edit().putBoolean("enabled", enabled).apply() }
}

internal fun Preferences.shouldAutoConnect(pkg: String): Boolean = pkg in autoApps && when (splitMode) {
    "only" -> pkg in splitApps
    "except" -> pkg !in splitApps
    else -> true
}

internal enum class AutoConnectionAction { None, Start, Stop }

internal class AutoConnectionPolicy(private val graceMs: Long = 3000L) {
    private var wasEligible = false
    private var pendingStart = false
    private var outsideSince: Long? = null

    fun evaluate(now: Long, eligible: Boolean, foregroundChanged: Boolean, status: TunnelStatus, autoOwned: Boolean, disconnectOnExit: Boolean, hasServers: Boolean): AutoConnectionAction {
        val entered = eligible && (foregroundChanged || !wasEligible)
        wasEligible = eligible
        if (eligible) {
            outsideSince = null
            if (entered) pendingStart = true
            if (pendingStart && status in listOf(TunnelStatus.Disconnected, TunnelStatus.Error)) {
                pendingStart = false
                return if (hasServers) AutoConnectionAction.Start else AutoConnectionAction.None
            }
            if (status != TunnelStatus.Disconnecting) pendingStart = false
        } else {
            pendingStart = false
            if (autoOwned && disconnectOnExit && status in listOf(TunnelStatus.Connected, TunnelStatus.Connecting)) {
                val since = outsideSince ?: now.also { outsideSince = it }
                if (now - since >= graceMs) { outsideSince = null; return AutoConnectionAction.Stop }
            } else outsideSince = null
        }
        return AutoConnectionAction.None
    }
}

internal data class ForegroundChange(val packageName: String?)

internal class ForegroundAppMonitor(context: Context) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)
    private var cursor = System.currentTimeMillis()
    private var earliest = cursor
    private var lastEventTime = cursor - 1
    private val eventsAtLastTime = mutableSetOf<Triple<Int, String?, String?>>()
    private var previous: String? = null
    private var activityClass: String? = null

    fun next(): ForegroundChange? {
        val now = System.currentTimeMillis()
        if (now < cursor) { cursor = now; earliest = now; lastEventTime = now - 1; eventsAtLastTime.clear(); return null }
        val result = stats.queryEvents(maxOf(earliest, cursor - 1500L, now - 10_000L), now) ?: return null
        cursor = now
        val event = UsageEvents.Event()
        var latest = previous
        while (result.hasNextEvent()) {
            result.getNextEvent(event)
            @Suppress("DEPRECATION")
            val resumed = if (Build.VERSION.SDK_INT >= 29) UsageEvents.Event.ACTIVITY_RESUMED else UsageEvents.Event.MOVE_TO_FOREGROUND
            @Suppress("DEPRECATION")
            val paused = if (Build.VERSION.SDK_INT >= 29) UsageEvents.Event.ACTIVITY_PAUSED else UsageEvents.Event.MOVE_TO_BACKGROUND
            if (event.eventType != resumed && event.eventType != paused || event.timeStamp < lastEventTime) continue
            if (event.timeStamp > lastEventTime) { lastEventTime = event.timeStamp; eventsAtLastTime.clear() }
            if (!eventsAtLastTime.add(Triple(event.eventType, event.packageName, event.className))) continue
            if (event.eventType == resumed) { latest = event.packageName; activityClass = event.className }
            else if (event.eventType == paused && latest == event.packageName && (event.className == null || event.className == activityClass)) { latest = null; activityClass = null }
        }
        if (latest == previous) return null
        previous = latest
        return ForegroundChange(latest)
    }
}
