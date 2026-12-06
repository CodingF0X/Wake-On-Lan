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
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val packet = DatagramPacket(payload, payload.size, destination, target.port)
                    socket.send(packet)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: WolFailure) {
                Result.failure(e)
            } catch (e: SecurityException) {
                Result.failure(WolFailure.PermissionDenied("Network permission denied.", e))
            } catch (_: NoRouteToHostException) {
                Result.failure(WolFailure.NoNetwork("Network is unreachable."))
            } catch (e: SocketException) {
                val msg = e.message.orEmpty()
                if (msg.contains("ENETUNREACH", ignoreCase = true) ||
                    msg.contains("EHOSTUNREACH", ignoreCase = true) ||
                    msg.contains("unreachable", ignoreCase = true)
                ) {
                    Result.failure(WolFailure.NoNetwork("Network is unreachable."))
                } else {
                    Result.failure(WolFailure.NetworkError("Failed to send UDP packet.", e))
                }
            } catch (e: IOException) {
                Result.failure(WolFailure.NetworkError("Failed to send UDP packet.", e))
            }
        }
}
