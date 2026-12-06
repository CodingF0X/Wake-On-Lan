package com.example.wakeonlan.domain

sealed interface WakeStatus {
    data object Idle : WakeStatus
    data object Sending : WakeStatus
    data class Success(val macAddress: String, val formattedTime: String) : WakeStatus
    data class ServerOnline(val serverIp: String, val port: Int) : WakeStatus
    data class Error(val error: WakeError) : WakeStatus
}
