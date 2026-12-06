package com.example.wakeonlan.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap

data class LocalSocketEndpoint(
    val label: String,
    val localIpv4: InetAddress? = null,
    val isLanTransport: Boolean = false,
    val bindUdpSocket: ((DatagramSocket) -> Unit)? = null,
    val bindTcpSocket: ((Socket) -> Unit)? = null,
)

interface LocalNetworkProvider : AutoCloseable {
    fun resolveUdpEndpoints(destinationIpv4Bytes: ByteArray): List<LocalSocketEndpoint> = emptyList()

    fun resolveTcpEndpoint(destinationIpv4Bytes: ByteArray): LocalSocketEndpoint? = null

    fun hasLanOrVpnNetwork(): Boolean = true

    fun hasLocalNetworkPermission(): Boolean = true

    override fun close() = Unit
}

object NoOpLocalNetworkProvider : LocalNetworkProvider

internal object Ipv4SubnetMatcher {
    fun matches(
        localIpv4Bytes: ByteArray,
        prefixLength: Int,
        destinationIpv4Bytes: ByteArray,
    ): Boolean {
        if ((localIpv4Bytes.size != 4) || (destinationIpv4Bytes.size != 4)) return false
        if (prefixLength !in 1..32) return false
        val mask = if (prefixLength == 32) -1 else (-1 shl (32 - prefixLength))
        return (localIpv4Bytes.toIpv4Int() and mask) == (destinationIpv4Bytes.toIpv4Int() and mask)
    }

    fun isLocalOrBroadcast(ipv4Bytes: ByteArray): Boolean {
        if (ipv4Bytes.size != 4) return false
        val b0 = ipv4Bytes[0].toInt() and 0xFF
        val b1 = ipv4Bytes[1].toInt() and 0xFF
        val isPrivate = (b0 == 10) ||
            ((b0 == 172) && (b1 in 16..31)) ||
            ((b0 == 192) && (b1 == 168)) ||
            ((b0 == 169) && (b1 == 254))
        val isGlobalBroadcast = ipv4Bytes.all { (it.toInt() and 0xFF) == 0xFF }
        val isDirectedBroadcast = (ipv4Bytes[3].toInt() and 0xFF) == 0xFF
        return isPrivate || isGlobalBroadcast || isDirectedBroadcast
    }

    private fun ByteArray.toIpv4Int(): Int =
        ((this[0].toInt() and 0xFF) shl 24) or
            ((this[1].toInt() and 0xFF) shl 16) or
            ((this[2].toInt() and 0xFF) shl 8) or
            (this[3].toInt() and 0xFF)
}

class AndroidLocalNetworkProvider(context: Context) : LocalNetworkProvider {
    private val appContext = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)

    private val lanNetworks = ConcurrentHashMap.newKeySet<Network>()
    private val lanLinkProperties = ConcurrentHashMap<Network, LinkProperties>()
    private var registeredCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerLanCallback()
    }

    override fun resolveUdpEndpoints(destinationIpv4Bytes: ByteArray): List<LocalSocketEndpoint> {
        val candidates = mutableListOf<LocalSocketEndpoint>()
        val seenIpBindings = HashSet<String>()

        val cm = connectivityManager
        val active = cm?.activeNetwork
        val activeCaps = active?.let {
            try {
                cm.getNetworkCapabilities(it)
            } catch (_: RuntimeException) {
                null
            }
        }
        val activeIsVpn = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val prioritizedLan = prioritizedLanNetworks(destinationIpv4Bytes)
        val matchingLan = prioritizedLan.filter { it.matchesSubnet }
        val nonMatchingLan = prioritizedLan.filterNot { it.matchesSubnet }

        fun addLanCandidate(entry: LanNetworkCandidate) {
            val network = entry.network
            val orderedAddresses = entry.ipv4Addresses
                .sortedByDescending { addr ->
                    Ipv4SubnetMatcher.matches(
                        addr.address.address,
                        addr.prefixLength,
                        destinationIpv4Bytes,
                    )
                }

            for (addr in orderedAddresses) {
                val hostKey = "${network.networkHandle}:${addr.address.hostAddress}"
                if (seenIpBindings.add(hostKey)) {
                    candidates += LocalSocketEndpoint(
                        label = "lan-ip:${addr.address.hostAddress}",
                        localIpv4 = addr.address,
                        isLanTransport = true,
                        bindUdpSocket = { socket -> network.bindSocket(socket) },
                        bindTcpSocket = { socket -> network.bindSocket(socket) },
                    )
                }
            }

            candidates += LocalSocketEndpoint(
                label = "lan-net:${network.networkHandle}",
                localIpv4 = null,
                isLanTransport = true,
                bindUdpSocket = { socket -> network.bindSocket(socket) },
                bindTcpSocket = { socket -> network.bindSocket(socket) },
            )
        }

        // 1. Subnet-matching LAN networks always take top priority (even if Cellular or a local VPN is active).
        for (entry in matchingLan) {
            addLanCandidate(entry)
        }

        // 2. If activeNetwork is a VPN and no LAN matched the target subnet (e.g., Cellular/remote Wi-Fi + OpenVPN),
        //    use the default unbound socket first so Android routes through the VPN naturally without explicit bindSocket.
        if (activeIsVpn) {
            candidates += LocalSocketEndpoint(
                label = "default-vpn",
                localIpv4 = null,
                isLanTransport = true,
            )
        }

        // 3. Remaining LAN networks (e.g., 255.255.255.255 or routed VLANs).
        for (entry in nonMatchingLan) {
            addLanCandidate(entry)
        }

        // 4. Explicit LAN interfaces (wlan/eth/etc.) as fallback before cellular/default.
        val interfaceAddresses = enumerateLocalIpv4Interfaces(destinationIpv4Bytes)
        for (addr in interfaceAddresses) {
            val host = addr.hostAddress ?: continue
            if (seenIpBindings.add("iface:$host")) {
                candidates += LocalSocketEndpoint(
                    label = "iface:$host",
                    localIpv4 = addr,
                    isLanTransport = true,
                )
            }
        }

        return candidates
    }

    override fun resolveTcpEndpoint(destinationIpv4Bytes: ByteArray): LocalSocketEndpoint? {
        val cm = connectivityManager
        val activeCaps = cm?.activeNetwork?.let {
            try {
                cm.getNetworkCapabilities(it)
            } catch (_: RuntimeException) {
                null
            }
        }
        val activeIsVpn = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val prioritizedLan = prioritizedLanNetworks(destinationIpv4Bytes)
        val lan = (
            prioritizedLan.firstOrNull { it.matchesSubnet }
                ?: if (activeIsVpn) null else prioritizedLan.firstOrNull()
            ) ?: return null

        return LocalSocketEndpoint(
            label = "lan-tcp:${lan.network.networkHandle}",
            isLanTransport = true,
            bindTcpSocket = { socket -> lan.network.bindSocket(socket) },
        )
    }

    override fun hasLanOrVpnNetwork(): Boolean {
        val cm = connectivityManager
        if (lanNetworks.isNotEmpty()) return true
        val active = cm?.activeNetwork
        if (active != null) {
            val caps = cm.getNetworkCapabilities(active)
            if ((caps != null) && (
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    )
            ) {
                return true
            }
        }
        return enumerateLocalIpv4Interfaces(byteArrayOf(0, 0, 0, 0)).isNotEmpty()
    }

    override fun hasLocalNetworkPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_LOCAL_NETWORK,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    override fun close() {
        val callback = registeredCallback ?: return
        registeredCallback = null
        try {
            connectivityManager?.unregisterNetworkCallback(callback)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        } catch (_: RuntimeException) {
            // Safe shutdown
        }
        lanNetworks.clear()
        lanLinkProperties.clear()
    }

    private fun registerLanCallback() {
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lanNetworks.add(network)
                safeLinkProperties(cm, network)?.let { props ->
                    lanLinkProperties[network] = props
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                lanNetworks.add(network)
                lanLinkProperties[network] = linkProperties
            }

            override fun onLost(network: Network) {
                lanNetworks.remove(network)
                lanLinkProperties.remove(network)
            }
        }

        try {
            cm.registerNetworkCallback(request, callback)
            registeredCallback = callback
        } catch (_: SecurityException) {
            // Fallback gracefully to activeNetwork + NetworkInterface enumeration
        } catch (_: RuntimeException) {
            // Guard against TooManyRequestsException or platform restrictions
        }
    }

    private fun safeLinkProperties(cm: ConnectivityManager, network: Network): LinkProperties? =
        try {
            cm.getLinkProperties(network)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }

    private fun prioritizedLanNetworks(destinationIpv4Bytes: ByteArray): List<LanNetworkCandidate> {
        val cm = connectivityManager ?: return emptyList()
        val seenNetworks = LinkedHashSet<Network>()
        seenNetworks.addAll(lanNetworks)
        cm.activeNetwork?.let(seenNetworks::add)

        return seenNetworks.mapNotNull { network ->
            val caps = try {
                cm.getNetworkCapabilities(network)
            } catch (_: RuntimeException) {
                null
            } ?: return@mapNotNull null

            val isLan = (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                ) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (!isLan) return@mapNotNull null

            val linkProps = lanLinkProperties[network] ?: safeLinkProperties(cm, network)
            val ipv4Addresses = linkProps?.linkAddresses
                ?.mapNotNull { linkAddr ->
                    val inet = linkAddr.address as? Inet4Address ?: return@mapNotNull null
                    if (inet.isLoopbackAddress || inet.isAnyLocalAddress) return@mapNotNull null
                    Ipv4Link(address = inet, prefixLength = linkAddr.prefixLength)
                }
                .orEmpty()

            val subnetMatch = ipv4Addresses.any { addr ->
                Ipv4SubnetMatcher.matches(
                    addr.address.address,
                    addr.prefixLength,
                    destinationIpv4Bytes,
                )
            }
            val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            LanNetworkCandidate(
                network = network,
                ipv4Addresses = ipv4Addresses,
                matchesSubnet = subnetMatch,
                isEthernet = isEthernet,
            )
        }.sortedWith(
            compareByDescending<LanNetworkCandidate> { it.matchesSubnet }
                .thenByDescending { it.isEthernet }
                .thenByDescending { it.ipv4Addresses.isNotEmpty() },
        )
    }

    private fun enumerateLocalIpv4Interfaces(destinationIpv4Bytes: ByteArray): List<Inet4Address> {
        val result = mutableListOf<Pair<Boolean, Inet4Address>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isPointToPoint) continue
                val name = iface.name.orEmpty().lowercase()
                if (LAN_IFACE_PREFIXES.none { name.startsWith(it) }) continue

                for (ifaceAddr in iface.interfaceAddresses) {
                    val inet = ifaceAddr.address as? Inet4Address ?: continue
                    if (inet.isLoopbackAddress || inet.isAnyLocalAddress) continue
                    val matchesSubnet = Ipv4SubnetMatcher.matches(
                        inet.address,
                        ifaceAddr.networkPrefixLength.toInt(),
                        destinationIpv4Bytes,
                    )
                    result += matchesSubnet to inet
                }
            }
        } catch (_: SocketException) {
            return emptyList()
        }
        return result
            .sortedByDescending { it.first }
            .map { it.second }
    }

    private data class Ipv4Link(
        val address: Inet4Address,
        val prefixLength: Int,
    )

    private data class LanNetworkCandidate(
        val network: Network,
        val ipv4Addresses: List<Ipv4Link>,
        val matchesSubnet: Boolean,
        val isEthernet: Boolean,
    )

    private companion object {
        val LAN_IFACE_PREFIXES = listOf("wlan", "eth", "en", "swlan", "ap", "rndis", "usb")
    }
}
