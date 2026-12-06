package com.example.wakeonlan.domain

object WolValidator {
    private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$")
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$",
    )

    fun isValidMac(mac: String): Boolean = MAC_REGEX.matches(mac.trim())

    fun normalizeMac(mac: String): String =
        mac.trim().replace("-", ":").uppercase()

    fun parseMacBytes(mac: String): ByteArray? {
        if (!isValidMac(mac)) return null
        val trimmed = mac.trim()
        val bytes = ByteArray(6)
        var byteIndex = 0
        var i = 0
        while (i < trimmed.length && byteIndex < 6) {
            val c = trimmed[i]
            if (c == ':' || c == '-') {
                i++
                continue
            }
            val high = Character.digit(c, 16)
            val low = Character.digit(trimmed[i + 1], 16)
            bytes[byteIndex++] = ((high shl 4) or low).toByte()
            i += 2
        }
        return bytes
    }

    fun isValidIpv4(ip: String): Boolean {
        val trimmed = ip.trim()
        return IPV4_REGEX.matches(trimmed) && (trimmed != "0.0.0.0")
    }

    fun parseIpv4Bytes(ip: String): ByteArray? {
        val trimmed = ip.trim()
        if (!isValidIpv4(trimmed)) return null
        val bytes = ByteArray(4)
        var octetIndex = 0
        var current = 0
        for (i in 0 until trimmed.length) {
            val c = trimmed[i]
            if (c == '.') {
                bytes[octetIndex++] = current.toByte()
                current = 0
            } else {
                current = (current * 10) + (c - '0')
            }
        }
        bytes[octetIndex] = current.toByte()
        return bytes
    }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun parseValidPort(portInput: String): Int? =
        portInput.trim().toIntOrNull()?.takeIf(::isValidPort)

    fun isValidTimeoutSeconds(seconds: Int): Boolean =
        seconds in BootVerificationConfig.MIN_TIMEOUT_SECONDS..BootVerificationConfig.MAX_TIMEOUT_SECONDS

    fun parseValidTimeoutSeconds(timeoutInput: String): Int? =
        timeoutInput.trim().toIntOrNull()?.takeIf(::isValidTimeoutSeconds)
}
