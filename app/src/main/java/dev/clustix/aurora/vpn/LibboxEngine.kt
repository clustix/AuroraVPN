package dev.clustix.aurora.vpn

import android.net.*
import android.os.ParcelFileDescriptor
import io.nekohasekai.libbox.*
import java.net.NetworkInterface as JavaInterface

interface TunnelEngine : AutoCloseable {
    fun start(config: String)
}

class LibboxEngine(private val service: AuroraVpnService, private val preferences: dev.clustix.aurora.data.Preferences = dev.clustix.aurora.data.Preferences()) : TunnelEngine, PlatformInterface {
    private var box: BoxService? = null
    private var tun: ParcelFileDescriptor? = null
    private val tunLock = Any()
    @Volatile private var stopping = false
    private val connectivity = service.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null
    override fun start(config: String) {
        check(box == null)
        check(!stopping)
        go.Seq.setContext(service.applicationContext)
        TunnelRuntime.log("Инициализация sing-box")
        Libbox.setup(SetupOptions().apply {
            basePath = service.filesDir.absolutePath
            workingPath = service.filesDir.absolutePath
            tempPath = service.cacheDir.absolutePath
            fixAndroidStack = true
        })
        val created = Libbox.newService(config, this)
        box = created
        TunnelRuntime.log("Конфигурация ядра принята")
        check(!stopping)
        created.start()
    }
    fun requestStop() = synchronized(tunLock) {
        stopping = true
        runCatching { tun?.close() }; tun = null
    }
    override fun close() {
        requestStop()
        callback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }; callback = null
        runCatching { box?.close() }.onFailure { TunnelRuntime.log("Остановка sing-box: " + DiagnosticText.safe(it), true) }; box = null
    }
    override fun openTun(options: TunOptions): Int = synchronized(tunLock) {
        check(!stopping) { "VPN stopping" }
        check(tun == null)
        val builder = service.Builder().setSession("Aurora VPN").setMtu(options.mtu)
        val packages = preferences.splitApps.filter { it != service.packageName }
        if (preferences.splitMode == "only") {
            var added = 0
            for (name in packages) try { builder.addAllowedApplication(name); added++ } catch (_: android.content.pm.PackageManager.NameNotFoundException) { }
            check(added > 0) { "Выберите хотя бы одно установленное приложение для VPN" }
        } else {
            builder.addDisallowedApplication(service.packageName)
            if (preferences.splitMode == "except") for (name in packages) try { builder.addDisallowedApplication(name) } catch (_: android.content.pm.PackageManager.NameNotFoundException) { }
        }
        fun addresses(iterator: RoutePrefixIterator) { while (iterator.hasNext()) { val prefix = iterator.next(); builder.addAddress(prefix.address(), prefix.prefix()) } }
        addresses(options.inet4Address); addresses(options.inet6Address)
        builder.addRoute("0.0.0.0", 0).addRoute("::", 0).addDnsServer("172.19.0.2")
        if (android.os.Build.VERSION.SDK_INT >= 29) builder.setMetered(false)
        requireNotNull(builder.establish()) { "Android не создал TUN-интерфейс" }.also { tun = it; TunnelRuntime.log("TUN-интерфейс создан") }.fd
    }
    override fun usePlatformAutoDetectInterfaceControl() = true
    override fun autoDetectInterfaceControl(fd: Int) { check(service.protect(fd)) { "Socket protection failed" } }
    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        fun update() {
            if (stopping) return
            val network = (listOfNotNull(connectivity.activeNetwork) + connectivity.allNetworks).distinct().firstOrNull { n ->
                connectivity.getNetworkCapabilities(n)?.let { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) } == true
            }
            val name = network?.let { connectivity.getLinkProperties(it)?.interfaceName }
            val index = name?.let { runCatching { JavaInterface.getByName(it)?.index }.getOrNull() } ?: -1
            val expensive = network?.let { connectivity.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false } ?: false
            if (!stopping) {
                listener.updateDefaultInterface(name ?: "", index, expensive, false)
                service.setUnderlyingNetworks(network?.let { arrayOf(it) })
            }
        }
        callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update()
            override fun onLost(network: Network) = update()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = update()
            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) = update()
        }.also { connectivity.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), it) }
        update()
    }
    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        callback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }; callback = null
    }
    override fun getInterfaces(): NetworkInterfaceIterator {
        val all = connectivity.allNetworks.mapNotNull { network ->
            val properties = connectivity.getLinkProperties(network) ?: return@mapNotNull null
            val capabilities = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return@mapNotNull null
            val iface = properties.interfaceName ?: return@mapNotNull null
            val n = runCatching { JavaInterface.getByName(iface) }.getOrNull() ?: return@mapNotNull null
            io.nekohasekai.libbox.NetworkInterface().apply {
                name = n.name; index = n.index; mtu = runCatching { n.mtu }.getOrDefault(1500)
                flags = android.system.OsConstants.IFF_UP or android.system.OsConstants.IFF_RUNNING
                type = when {
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                addresses = strings(properties.linkAddresses.mapNotNull { addr ->
                    addr.address.hostAddress?.substringBefore('%')?.let { "$it/${addr.prefixLength}" }
                })
                dnsServer = strings(properties.dnsServers.mapNotNull { it.hostAddress?.substringBefore('%') })
                metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
        }.distinctBy { it.index }.iterator()
        return object : NetworkInterfaceIterator {
            override fun hasNext() = all.hasNext()
            override fun next() = all.next()
        }
    }
    private fun strings(values: List<String>): StringIterator {
        val iterator = values.iterator()
        return object : StringIterator { override fun hasNext() = iterator.hasNext(); override fun next() = iterator.next(); override fun len() = values.size }
    }
    override fun localDNSTransport(): LocalDNSTransport? = null
    override fun writeLog(message: String) {
        if (message.contains("reality verification failed", true)) TunnelRuntime.realityVerificationFailed = true
        TunnelRuntime.log(DiagnosticText.redact(message), message.contains("error", true))
    }
    override fun useProcFS() = false
    override fun findConnectionOwner(ipProtocol: Int, sourceAddress: String, sourcePort: Int, destinationAddress: String, destinationPort: Int): Int = throw UnsupportedOperationException("Per-app routing is disabled")
    override fun packageNameByUid(uid: Int) = service.packageManager.getPackagesForUid(uid)?.firstOrNull().orEmpty()
    override fun uidByPackageName(packageName: String) = service.packageManager.getApplicationInfo(packageName, 0).uid
    override fun underNetworkExtension() = false
    override fun includeAllNetworks() = false
    override fun readWIFIState(): WIFIState? = null
    override fun systemCertificates(): StringIterator {
        val store = java.security.KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val certificates = java.util.Collections.list(store.aliases()).mapNotNull { alias ->
            store.getCertificate(alias)?.encoded?.let { bytes ->
                "-----BEGIN CERTIFICATE-----\n" + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP) + "\n-----END CERTIFICATE-----"
            }
        }
        return strings(certificates)
    }
    override fun clearDNSCache() = Unit
    override fun sendNotification(notification: io.nekohasekai.libbox.Notification) = Unit
}
