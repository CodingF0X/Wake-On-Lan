package com.example.wakeonlan.network

import com.example.wakeonlan.domain.WolValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class TcpServerProbeRepository(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val networkProvider: LocalNetworkProvider = NoOpLocalNetworkProvider,
) : ServerProbeRepository {

    override suspend fun isPortOpen(
        ip: String,
        port: Int,
        connectTimeoutMs: Int,
    ): Boolean = withContext(ioDispatcher) {
        val ipBytes = WolValidator.parseIpv4Bytes(ip) ?: return@withContext false
        if (!WolValidator.isValidPort(port)) return@withContext false

        val address = InetAddress.getByAddress(ipBytes)
        val lanEndpoint = networkProvider.resolveTcpEndpoint(ipBytes)

        if (lanEndpoint != null) {
            try {
                Socket().use { socket ->
                    val bound = try {
                        lanEndpoint.bindTcpSocket?.invoke(socket)
                        true
                    } catch (_: IOException) {
                        false
                    }
                    if (!bound) {
                        return@use
                    }
                    socket.connect(InetSocketAddress(address, port), connectTimeoutMs)
                    return@withContext true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                if (Ipv4SubnetMatcher.isLocalOrBroadcast(ipBytes)) {
                    return@withContext false
                }
            } catch (_: SecurityException) {
                return@withContext false
            } catch (_: IllegalArgumentException) {
                return@withContext false
            }
        }

        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), connectTimeoutMs)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
