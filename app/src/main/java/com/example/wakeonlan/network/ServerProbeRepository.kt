package com.example.wakeonlan.network

interface ServerProbeRepository {
    suspend fun isPortOpen(
        ip: String,
        port: Int,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    ): Boolean

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 1_500
    }
}
