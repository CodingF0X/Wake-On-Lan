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
) : ServerProbeRepository {

    override suspend fun isPortOpen(
        ip: String,
        port: Int,
        connectTimeoutMs: Int,
    ): Boolean = withContext(ioDispatcher) {
        val ipBytes = WolValidator.parseIpv4Bytes(ip) ?: return@withContext false
        if (!WolValidator.isValidPort(port)) return@withContext false

        try {
            val address = InetAddress.getByAddress(ipBytes)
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
