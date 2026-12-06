package com.example.wakeonlan.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WolValidatorTest {

    @Test
    fun `isValidMac accepts colon and hyphen separated hex pairs`() {
        assertTrue(WolValidator.isValidMac("02:4A:9F:3C:7E:11"))
        assertTrue(WolValidator.isValidMac("02-4a-9f-3c-7e-11"))
        assertTrue(WolValidator.isValidMac(" 00:11:22:33:44:55 "))
    }

    @Test
    fun `isValidMac rejects malformed addresses`() {
        assertFalse(WolValidator.isValidMac(""))
        assertFalse(WolValidator.isValidMac("02:4A:9F:3C:7E"))
        assertFalse(WolValidator.isValidMac("02:4A:9F:3C:7E:11:00"))
        assertFalse(WolValidator.isValidMac("02:4A:G6:3C:7E:11"))
    }

    @Test
    fun `normalizeMac trims, converts hyphens to colons, and uppercases`() {
        assertEquals("AA:BB:CC:DD:EE:FF", WolValidator.normalizeMac(" aa-bb-cc-dd-ee-ff "))
    }

    @Test
    fun `parseMacBytes parses colon and hyphen MACs without error`() {
        assertArrayEquals(
            byteArrayOf(
                0x02.toByte(),
                0x4A.toByte(),
                0x9F.toByte(),
                0x3C.toByte(),
                0x7E.toByte(),
                0x11.toByte(),
            ),
            WolValidator.parseMacBytes(" 02-4a-9f-3c-7e-11 "),
        )
        assertNull(WolValidator.parseMacBytes("invalid"))
    }

    @Test
    fun `isValidIpv4 accepts valid IPv4 and rejects 0_0_0_0 or out-of-range octets`() {
        assertTrue(WolValidator.isValidIpv4("192.168.10.255"))
        assertTrue(WolValidator.isValidIpv4("255.255.255.255"))
        assertTrue(WolValidator.isValidIpv4(" 10.0.0.1 "))

        assertFalse(WolValidator.isValidIpv4("0.0.0.0"))
        assertFalse(WolValidator.isValidIpv4("256.168.1.1"))
        assertFalse(WolValidator.isValidIpv4("192.168.1"))
        assertFalse(WolValidator.isValidIpv4("example.com"))
    }

    @Test
    fun `parseIpv4Bytes returns 4 unsigned octets for valid IPv4`() {
        val bytes = WolValidator.parseIpv4Bytes("192.168.10.255")
        assertArrayEquals(
            byteArrayOf(192.toByte(), 168.toByte(), 10.toByte(), 255.toByte()),
            bytes,
        )
        assertNull(WolValidator.parseIpv4Bytes("0.0.0.0"))
    }

    @Test
    fun `isValidPort and parseValidPort enforce 1 to 65535`() {
        assertTrue(WolValidator.isValidPort(1))
        assertTrue(WolValidator.isValidPort(9))
        assertTrue(WolValidator.isValidPort(65535))
        assertEquals(9, WolValidator.parseValidPort(" 9 "))

        assertFalse(WolValidator.isValidPort(0))
        assertFalse(WolValidator.isValidPort(-1))
        assertFalse(WolValidator.isValidPort(65536))
        assertNull(WolValidator.parseValidPort(""))
        assertNull(WolValidator.parseValidPort("abc"))
        assertNull(WolValidator.parseValidPort("70000"))
    }

    @Test
    fun `isValidTimeoutSeconds and parseValidTimeoutSeconds enforce 5 to 600`() {
        assertTrue(WolValidator.isValidTimeoutSeconds(5))
        assertTrue(WolValidator.isValidTimeoutSeconds(60))
        assertTrue(WolValidator.isValidTimeoutSeconds(600))
        assertEquals(90, WolValidator.parseValidTimeoutSeconds(" 90 "))

        assertFalse(WolValidator.isValidTimeoutSeconds(4))
        assertFalse(WolValidator.isValidTimeoutSeconds(601))
        assertNull(WolValidator.parseValidTimeoutSeconds(""))
        assertNull(WolValidator.parseValidTimeoutSeconds("abc"))
    }
}
