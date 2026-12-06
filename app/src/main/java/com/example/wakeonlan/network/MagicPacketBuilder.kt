package com.example.wakeonlan.network

import com.example.wakeonlan.domain.WolValidator

object MagicPacketBuilder {
    private const val HEADER_BYTES = 6
    private const val MAC_BYTES = 6
    private const val MAC_REPETITIONS = 16
    const val PACKET_SIZE = HEADER_BYTES + (MAC_BYTES * MAC_REPETITIONS) // 102 bytes

    fun build(macAddress: String): ByteArray {
        val macBytes = WolValidator.parseMacBytes(macAddress)
            ?: throw IllegalArgumentException(
                "Invalid MAC address format. Expected XX:XX:XX:XX:XX:XX",
            )

        return ByteArray(PACKET_SIZE).apply {
            for (i in 0 until HEADER_BYTES) {
                this[i] = 0xFF.toByte()
            }
            for (i in HEADER_BYTES until PACKET_SIZE step MAC_BYTES) {
                System.arraycopy(macBytes, 0, this, i, MAC_BYTES)
            }
        }
    }
}
