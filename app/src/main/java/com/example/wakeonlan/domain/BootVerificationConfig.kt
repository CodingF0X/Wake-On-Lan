package com.example.wakeonlan.domain

data class BootVerificationConfig(
    val serverIp: String = DEFAULT_SERVER_IP,
    val probePort: Int = DEFAULT_PROBE_PORT,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
) {
    companion object {
        const val DEFAULT_SERVER_IP = "192.168.1.100"
        const val DEFAULT_PROBE_PORT = 22
        const val DEFAULT_TIMEOUT_SECONDS = 60
        const val MIN_TIMEOUT_SECONDS = 5
        const val MAX_TIMEOUT_SECONDS = 600
        const val POLL_INTERVAL_SECONDS = 3
    }
}
