package com.example.wakeonlan.domain

sealed interface ServerProbeStatus {
    data object Idle : ServerProbeStatus
    data class Probing(val serverIp: String, val port: Int) : ServerProbeStatus
    data class Online(val serverIp: String, val port: Int) : ServerProbeStatus
    data class TimedOut(val serverIp: String, val port: Int) : ServerProbeStatus
}
