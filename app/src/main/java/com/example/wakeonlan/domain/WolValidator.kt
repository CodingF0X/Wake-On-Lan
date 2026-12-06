package com.example.wakeonlan.domain

object WolValidator {
    private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$")
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$",
    )

    fun isValidMac(mac: String): Boolean = MAC_REGEX.matches(mac.trim())

    fun normalizeMac(mac: String): String =
        mac.trim().replace("-", ":").uppercase()

    data class FormattedMacEdit(
        val text: String,
        val selectionEnd: Int,
    )

    fun formatMacEdit(
        previousText: String,
        newText: String,
        newCursorOffset: Int,
    ): FormattedMacEdit {
        val clampedCursor = newCursorOffset.coerceIn(0, newText.length)

        // If Backspace deleted an auto-inserted ':', remove the preceding hex char too so cursor isn't trapped
        var effectiveText = newText
        var effectiveCursor = clampedCursor
        if (previousText.isNotEmpty() &&
            (newText.length == (previousText.length - 1)) &&
            (clampedCursor in previousText.indices) &&
            (previousText[clampedCursor] == ':') &&
            (previousText.removeRange(clampedCursor, clampedCursor + 1) == newText) &&
            (clampedCursor > 0)
        ) {
            effectiveText = newText.removeRange(clampedCursor - 1, clampedCursor)
            effectiveCursor = clampedCursor - 1
        }

        val prevHexCount = previousText.count(::isHexDigit)
        val hexBuilder = StringBuilder(12)
        var hexBeforeCursor = 0
        for (i in effectiveText.indices) {
            val ch = effectiveText[i]
            if (isHexDigit(ch) && (hexBuilder.length < 12)) {
                hexBuilder.append(ch.uppercaseChar())
                if (i < effectiveCursor) {
                    hexBeforeCursor++
                }
            }
        }

        val hex = hexBuilder.toString()
        val formattedBuilder = StringBuilder(17)
        for (i in hex.indices) {
            if ((i > 0) && ((i % 2) == 0)) {
                formattedBuilder.append(':')
            }
            formattedBuilder.append(hex[i])
        }

        val shouldAppendTrailingColon = (hex.length % 2 == 0) &&
            (hex.length in 2..10) &&
            (hexBeforeCursor == hex.length) &&
            (
                (hex.length > prevHexCount) ||
                    (newText.length >= previousText.length && previousText.endsWith(':')) ||
                    (newText.endsWith(':') && clampedCursor == newText.length && hex.length == prevHexCount)
            )
        if (shouldAppendTrailingColon) {
            formattedBuilder.append(':')
        }

        val formatted = formattedBuilder.toString()
        val nextCursor = if (shouldAppendTrailingColon) {
            formatted.length
        } else if (hexBeforeCursor == 0) {
            0
        } else {
            var seenHex = 0
            var pos = formatted.length
            for (i in formatted.indices) {
                if (isHexDigit(formatted[i])) {
                    seenHex++
                    if (seenHex == hexBeforeCursor) {
                        pos = i + 1
                        break
                    }
                }
            }
            pos
        }

        return FormattedMacEdit(text = formatted, selectionEnd = nextCursor)
    }

    private fun isHexDigit(ch: Char): Boolean =
        (ch in '0'..'9') || (ch in 'a'..'f') || (ch in 'A'..'F')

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
