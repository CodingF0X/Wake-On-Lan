package com.example.wakeonlan.domain

data class WolTarget(
    val name: String = DEFAULT_NAME,
    val macAddress: String = DEFAULT_MAC,
    val broadcastIp: String = DEFAULT_BROADCAST_IP,
    val port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_NAME = "My Server"
        const val DEFAULT_MAC = ""
        const val DEFAULT_BROADCAST_IP = "192.168.1.255"
        const val DEFAULT_PORT = 9
    }
}
