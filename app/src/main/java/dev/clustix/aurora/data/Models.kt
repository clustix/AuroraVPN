package dev.clustix.aurora.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class Server(val id: String, val name: String, val outbound: JsonObject)
@Serializable
data class Subscription(val id: String, val title: String, val url: String, val servers: List<Server>, val updatedAt: Long,
    val quota: SubscriptionQuota? = null, val deviceRegistration: Boolean = false, val directHttps: Boolean = false)
@Serializable
data class Preferences(val selected: String? = null, val accent: String = "mint", val smartConnect: Boolean = false,
    val splitMode: String = "all", val splitApps: Set<String> = emptySet(), val autoApps: Set<String> = emptySet(), val costume: String = "default", val uiStyle: String = "material", val themeMode: String = "system", val wallpaper: String? = null, val launcherIcon: String = "classic", val refreshHours: Int = 6, val githubRepository: String = "", val autoDisconnectOnExit: Boolean = true, val autoSites: Set<String> = emptySet())
enum class TunnelStatus { Disconnected, Connecting, Connected, Disconnecting, Error }
data class Traffic(val down: Long = 0, val up: Long = 0, val received: Long = 0, val sent: Long = 0, val ping: Long? = null)
data class LogEntry(val time: Long = System.currentTimeMillis(), val text: String, val error: Boolean = false)
