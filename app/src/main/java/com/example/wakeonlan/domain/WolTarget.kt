package com.example.wakeonlan.domain

data class WolTarget(
    val name: String = DEFAULT_NAME,
    val macAddress: String = DEFAULT_MAC,
    val broadcastIp: String = DEFAULT_BROADCAST_IP,
    val port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_NAME = "Ubuntu Home Server"
        const val DEFAULT_MAC = "98:28:A6:4B:8E:FD"
        const val DEFAULT_BROADCAST_IP = "192.168.1.255"
        const val DEFAULT_PORT = 9
    }
}
