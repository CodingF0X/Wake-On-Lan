package com.example.wakeonlan.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MagicPacketBuilderTest {

    @Test
    fun `build produces 102-byte magic packet with 6 FF bytes and 16 MAC repetitions`() {
        val packet = MagicPacketBuilder.build("02:4A:9F:3C:7E:11")

        assertEquals(MagicPacketBuilder.PACKET_SIZE, packet.size)
        assertEquals(102, packet.size)

        val expectedHeader = ByteArray(6) { 0xFF.toByte() }
        assertArrayEquals(expectedHeader, packet.copyOfRange(0, 6))

        val expectedMac = byteArrayOf(
            0x02.toByte(),
            0x4A.toByte(),
            0x9F.toByte(),
            0x3C.toByte(),
            0x7E.toByte(),
            0x11.toByte(),
        )
        for (rep in 0 until 16) {
            val offset = 6 + (rep * 6)
            assertArrayEquals(
                "Mismatch at repetition $rep",
                expectedMac,
                packet.copyOfRange(offset, offset + 6),
            )
        }
    }

    @Test
    fun `build normalizes lowercase and hyphen-separated MAC addresses`() {
        val colonPacket = MagicPacketBuilder.build("aa:bb:cc:dd:ee:ff")
        val hyphenPacket = MagicPacketBuilder.build("  aa-bb-cc-dd-ee-ff  ")

        assertArrayEquals(colonPacket, hyphenPacket)
    }

    @Test
    fun `build throws IllegalArgumentException for invalid MAC`() {
        assertThrows(IllegalArgumentException::class.java) {
            MagicPacketBuilder.build("02:4A:9F:3C:7E")
        }
        assertThrows(IllegalArgumentException::class.java) {
            MagicPacketBuilder.build("ZZ:4A:9F:3C:7E:11")
        }
    }
}
