package com.example.wakeonlan.domain

enum class TargetLogAction {
    ADDED,
    EDITED,
    DELETED,
    REORDERED,
    RESET,
}

sealed interface ActivityLogEvent {
    data class MagicPacketSent(
        val targetName: String,
        val macAddress: String,
        val broadcastIp: String,
        val port: Int,
    ) : ActivityLogEvent

    data class MagicPacketFailed(
        val targetName: String,
        val macAddress: String,
        val broadcastIp: String,
        val error: WakeError,
        val detail: String = "",
    ) : ActivityLogEvent

    data class BootVerificationStarted(
        val targetName: String,
        val serverIp: String,
        val probePort: Int,
        val timeoutSeconds: Int,
    ) : ActivityLogEvent

    data class HealthCheckAttempt(
        val targetName: String,
        val serverIp: String,
        val probePort: Int,
        val attemptNumber: Int,
        val isOpen: Boolean,
    ) : ActivityLogEvent

    data class ServerOnline(
        val targetName: String,
        val serverIp: String,
        val probePort: Int,
        val elapsedMs: Long,
    ) : ActivityLogEvent

    data class BootVerificationTimedOut(
        val targetName: String,
        val serverIp: String,
        val probePort: Int,
        val elapsedMs: Long,
    ) : ActivityLogEvent

    data class TargetSelected(
        val targetName: String,
        val macAddress: String,
    ) : ActivityLogEvent

    data class TargetUpdated(
        val targetName: String,
        val macAddress: String,
        val action: TargetLogAction,
    ) : ActivityLogEvent

    data object EnteredSleepMode : ActivityLogEvent
}

data class ActivityLogEntry(
    val id: String,
    val timestamp: String,
    val event: ActivityLogEvent,
)
