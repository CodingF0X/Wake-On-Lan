package com.example.wakeonlan.network

import com.example.wakeonlan.domain.WolFailure
import com.example.wakeonlan.domain.WolTarget
import com.example.wakeonlan.domain.WolValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.SocketException

class UdpWolRepository(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val networkProvider: LocalNetworkProvider = NoOpLocalNetworkProvider,
    private val socketFactory: () -> DatagramSocket = { DatagramSocket() },
    private val boundSocketFactory: (InetAddress) -> DatagramSocket = { localAddr ->
        DatagramSocket(0, localAddr)
    },
) : WolRepository {

    override suspend fun sendMagicPacket(target: WolTarget): Result<Unit> =
        withContext(ioDispatcher) {
            try {
                val ipBytes = WolValidator.parseIpv4Bytes(target.broadcastIp)
                    ?: throw WolFailure.InvalidTarget("Invalid IPv4 broadcast address.")

                if (!WolValidator.isValidPort(target.port)) {
                    throw WolFailure.InvalidTarget("UDP port must be between 1 and 65535.")
                }

                val payload = try {
                    MagicPacketBuilder.build(target.macAddress)
                } catch (e: IllegalArgumentException) {
                    throw WolFailure.InvalidTarget(e.message ?: "Invalid MAC address.")
                }

                val destination = InetAddress.getByAddress(ipBytes)
                val resolved = networkProvider.resolveUdpEndpoints(ipBytes)
                val candidates = if (resolved.any { (it.localIpv4 == null) && (it.bindUdpSocket == null) }) {
                    resolved
                } else {
                    resolved + LocalSocketEndpoint(label = "default")
                }

                var lastError: Throwable? = null
                for (endpoint in candidates) {
                    try {
                        val socket = if (endpoint.localIpv4 != null) {
                            boundSocketFactory(endpoint.localIpv4)
                        } else {
                            socketFactory()
                        }
                        socket.use { s ->
                            s.broadcast = true
                            endpoint.bindUdpSocket?.invoke(s)
                            val packet = DatagramPacket(payload, payload.size, destination, target.port)
                            s.send(packet)
                        }
                        return@withContext Result.success(Unit)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: SecurityException) {
                        lastError = e
                    } catch (e: IOException) {
                        lastError = e
                    }
                }

                Result.failure(mapSendFailure(lastError, ipBytes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: WolFailure) {
                Result.failure(e)
            }
        }

    private fun mapSendFailure(error: Throwable?, destinationIpBytes: ByteArray): WolFailure {
        if (error == null) {
            return WolFailure.NetworkError("Failed to send UDP packet.")
        }
        return when (error) {
            is SecurityException -> WolFailure.PermissionDenied("Network permission denied.", error)
            is NoRouteToHostException -> WolFailure.NoNetwork("Network is unreachable.")
            is SocketException -> {
                val msg = error.message.orEmpty()
                val isPermissionBlocked = !networkProvider.hasLocalNetworkPermission() &&
                    Ipv4SubnetMatcher.isLocalOrBroadcast(destinationIpBytes) &&
                    (
                        msg.contains("EPERM", ignoreCase = true) ||
                            msg.contains("EACCES", ignoreCase = true) ||
                            msg.contains("Operation not permitted", ignoreCase = true)
                        )
                val isUnreachable = msg.contains("ENETUNREACH", ignoreCase = true) ||
                    msg.contains("EHOSTUNREACH", ignoreCase = true) ||
                    msg.contains("ENETDOWN", ignoreCase = true) ||
                    msg.contains("unreachable", ignoreCase = true)
                val isBlockedWithoutLocalNetwork = !networkProvider.hasLanOrVpnNetwork() &&
                    Ipv4SubnetMatcher.isLocalOrBroadcast(destinationIpBytes) &&
                    (
                        msg.contains("EPERM", ignoreCase = true) ||
                            msg.contains("EACCES", ignoreCase = true) ||
                            msg.contains("EINVAL", ignoreCase = true)
                        )
                when {
                    isPermissionBlocked -> WolFailure.PermissionDenied(
                        "Local network permission denied.",
                        error,
                    )
                    isUnreachable || isBlockedWithoutLocalNetwork ->
                        WolFailure.NoNetwork("Network is unreachable.")
                    else -> WolFailure.NetworkError("Failed to send UDP packet.", error)
                }
            }
            is IOException -> WolFailure.NetworkError("Failed to send UDP packet.", error)
            else -> WolFailure.NetworkError("Failed to send UDP packet.", error)
        }
    }
}
