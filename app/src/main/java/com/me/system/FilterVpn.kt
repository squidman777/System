package com.me.system

import android.app.*
import android.content.*
import android.net.*
import android.os.ParcelFileDescriptor
import java.io.*
import java.net.*
import java.util.concurrent.*
import javax.net.ssl.*

private fun Context.notice(body: String, persistent: Boolean): Notification {
    val channel = if (persistent) "resolver" else "protection"
    getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(channel, channel, if (persistent) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH))
    return Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_system)
        .setContentTitle("System  /  Absolute Lock").setContentText(body)
        .setStyle(Notification.BigTextStyle().bigText(body)).setOnlyAlertOnce(true)
        .setOngoing(persistent).setAutoCancel(!persistent)
        .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE)).build()
}

@Suppress("MissingPermission")
fun Context.alert(body: String, id: Int = 45) {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.areNotificationsEnabled()) runCatching { manager.notify(id, notice(body,false)) }
}

class FilterVpn : VpnService() {
    companion object {
        @Volatile private var current: FilterVpn? = null
        internal fun running() = current != null
        fun status(c: Context): String {
            val g = Guard(c)
            if (!g.local) return "Inactive"
            if (g.vpnInterrupted) return "Interrupted · restore permission and authorize reconnect"
            if (prepare(c) != null) return "Permission required · VPN disconnected"
            val service = current?.takeIf { it.tun != null } ?: return "Degraded · reconnect VPN"
            val cm = c.getSystemService(ConnectivityManager::class.java)
            val link = cm.getLinkProperties(cm.activeNetwork)
            if (link?.privateDnsServerName != null && link.privateDnsServerName != g.provider)
                return "Degraded · conflicting Private DNS"
            if (link?.dnsServers?.none { it.hostAddress == DnsWire.V4 } != false ||
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true)
                return "Unverified · check VPN route"
            return service.health
        }
        fun ensure(c: Context, verify: Boolean = false) {
            val g = Guard(c)
            val intent = Intent(c,FilterVpn::class.java)
            if (!g.local) {
                // Android also binds an established VPN. Release the interface before
                // waiting for the binding and started service to go away.
                current?.closeTunnel()
                c.stopService(intent)
                return
            }
            if (g.vpnInterrupted) return
            if (prepare(c) != null) { c.alert("Restore VPN permission in Protection center."); return }
            if (verify || current == null || current?.host != g.provider)
                runCatching { c.startForegroundService(intent) }.onFailure { c.alert("Open System to reconnect filtering.") }
        }
    }
    private val cm by lazy { getSystemService(ConnectivityManager::class.java) }
    private val pool = ThreadPoolExecutor(5,5,10,TimeUnit.SECONDS,ArrayBlockingQueue(64),ThreadPoolExecutor.DiscardPolicy())
    @Volatile private var host = ""
    @Volatile private var health = "Unverified · checking resolver"
    @Volatile private var path: Network? = null
    @Volatile private var tun: ParcelFileDescriptor? = null
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
    }
    @Synchronized private fun refresh(force: Boolean = false) {
        if (current !== this) return
        @Suppress("DEPRECATION")
        val net = cm.allNetworks.mapNotNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) ||
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            n to ((if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 2 else 0) +
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) 1 else 0)
        }.maxByOrNull { it.second }?.first
        if (!force && path == net) return
        path = net
        health = "Unverified · checking connection"
        if (net == null) { failed(); return }
        setUnderlyingNetworks(arrayOf(net))
        pool.execute { resolve(DnsWire.probe) }
    }
    // Bind HTTPS to the physical network. Only the fixed resolver name is bootstrapped
    // there. The requested name is carried inside the TLS-protected DNS message.
    private fun https(net: Network, provider: String, query: ByteArray): ByteArray {
        val connection = net.openConnection(URL(DnsWire.https(provider)),java.net.Proxy.NO_PROXY) as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 4500
            connection.readTimeout = 5000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type","application/dns-message")
            connection.setRequestProperty("Accept","application/dns-message")
            connection.setFixedLengthStreamingMode(query.size)
            connection.outputStream.use { it.write(query) }
            check(connection.responseCode == 200 && connection.contentType?.substringBefore(';') == "application/dns-message")
            return connection.inputStream.use { stream ->
                val data = ByteArray(4041)
                var size = 0
                while (size < data.size) {
                    val n = stream.read(data,size,data.size-size)
                    if (n < 0) break
                    size += n
                }
                require(size in 12..4040)
                data.copyOf(size)
            }
        } catch (e: Exception) { connection.disconnect(); throw e }
    }

    private fun failed(reason: String = "network") {
        if (!health.startsWith("Degraded")) alert("Resolver unavailable. Check network and TCP 443/853.",46)
        health = "Degraded · resolver unavailable ($reason)"
    }
    private fun resolve(q: ByteArray): ByteArray? {
        Domains.refusal(this, q)?.let { return it }
        val net = path ?: return null
        val provider = host
        val v4 = cm.getLinkProperties(net)?.linkAddresses?.any { it.address is Inet4Address } == true
        val direct = DnsWire.endpoints(provider).sortedBy { (':' in it) == v4 }
        val failures = mutableSetOf<String>()
        for (ip in direct.take(2) + "" + direct.drop(2)) {
            if (net != path || provider != host || current !== this) break
            try {
                val reply = if (ip.isEmpty()) https(net,provider,q) else net.socketFactory.createSocket().use { raw ->
                    // The Network factory binds an initialized fd to the underlying
                    // transport. Provider IPs are outside the two virtual DNS routes.
                    raw.soTimeout = 4500
                    raw.connect(InetSocketAddress(InetAddress.getByName(ip),853),3000)
                    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    (factory.createSocket(raw,provider,853,true) as SSLSocket).use { tls ->
                        tls.sslParameters = tls.sslParameters.apply {
                            endpointIdentificationAlgorithm = "HTTPS"
                            serverNames = listOf(SNIHostName(provider))
                        }
                        tls.startHandshake()
                        DataOutputStream(tls.outputStream).apply { writeShort(q.size); write(q); flush() }
                        val input = DataInputStream(tls.inputStream)
                        val size = input.readUnsignedShort()
                        require(size in 12..4040)
                        ByteArray(size).also { input.readFully(it) }
                    }
                }
                if (net != path || provider != host || current !== this) break
                if (DnsWire.valid(q,reply) && reply[3].toInt() and 15 != 2) {
                    health = "VPN connected · " + (if (ip.isEmpty()) "DoH" else "DoT") + " answered · filtering unverified"
                    getSystemService(NotificationManager::class.java).cancel(46)
                    return reply
                }
                failures.add("DNS error")
            } catch (error: Exception) {
                // Never include the query, URL, IP or exception text in diagnostics.
                failures.add((if (ip.isEmpty()) "HTTPS " else "TLS ") + error.javaClass.simpleName + "@" + error.stackTrace.firstOrNull { it.className == FilterVpn::class.java.name }?.lineNumber)
            }
        }
        if (net == path && provider == host && current === this) failed(failures.joinToString())
        return null
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val guard = Guard(this)
        if (!guard.local || guard.vpnInterrupted || prepare(this) != null) { stopSelf(); return START_NOT_STICKY }
        startForeground(41,notice("DNS-only VPN · tap to check protection",true))
        host = guard.provider
        try {
            if (tun == null) {
                val fd = requireNotNull(Builder().setSession("System DNS").setMtu(4096).setBlocking(true)
                    .addAddress("10.111.222.1",32).addAddress("fd77:5a11::1",128)
                    .addDnsServer(DnsWire.V4).addRoute(DnsWire.V4,32)
                    .addDnsServer(DnsWire.V6).addRoute(DnsWire.V6,128).establish())
                tun = fd
                current = this
                getSystemService(NotificationManager::class.java).cancel(52)
                cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),callback)
                kotlin.concurrent.thread { readPackets(fd) }
            }
            refresh(true)
        } catch (_: Exception) { alert("VPN setup failed. Recheck permission and other VPNs."); stopSelf() }
        return START_STICKY
    }
    private fun readPackets(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(4096)
        runCatching {
            while (tun === fd) {
                val n = input.read(buffer)
                if (n < 0) break
                val packet = buffer.copyOf(n)
                val q = DnsWire.query(packet) ?: continue
                pool.execute {
                    val response = DnsWire.response(packet,resolve(q))
                    if (tun === fd) synchronized(output) { runCatching { output.write(response) } }
                }
            }
        }
        if (tun === fd) { alert("DNS tunnel disconnected. Open System."); stopSelf() }
    }
    @Synchronized private fun closeTunnel() {
        val old = tun
        tun = null
        runCatching { old?.close() }
    }

    override fun onRevoke() {
        val guard = Guard(this)
        if (guard.local) {
            if (!guard.managedMode)
                getSharedPreferences("guard",0).edit().putBoolean("vpnInterrupted",true).apply()
            alert("Protection interrupted · VPN access revoked. Check Protection center.",52)
        }
        closeTunnel()
        super.onRevoke()
    }
    override fun onDestroy() {
        if (current === this) {
            current = null
            val guard = Guard(this)
            if (guard.local && !guard.vpnInterrupted)
                alert("Protection interrupted · DNS VPN stopped. Check Protection center.",52)
        }
        path = null
        closeTunnel()
        runCatching { cm.unregisterNetworkCallback(callback) }
        pool.shutdownNow()
        super.onDestroy()
    }
}
