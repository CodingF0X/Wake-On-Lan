package com.example.wakeonlan.ui.wol

import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.ServerProbeStatus
import com.example.wakeonlan.domain.TargetStore
import com.example.wakeonlan.domain.WakeStatus

data class WolUiState(
    val targets: List<SavedTarget> = listOf(SavedTarget()),
    val selectedTargetId: String = SavedTarget.DEFAULT_ID,
    val probeStatuses: Map<String, ServerProbeStatus> = emptyMap(),
    val status: WakeStatus = WakeStatus.Idle,
    val editorState: TargetEditorState? = null,
    val pendingDeleteTargetId: String? = null,
    val logs: List<ActivityLogEntry> = emptyList(),
    val isLogsScreenOpen: Boolean = false,
) {
    val selectedTarget: SavedTarget?
        get() = targets.firstOrNull { it.id == selectedTargetId }
            ?: targets.firstOrNull()

    val pendingDeleteTarget: SavedTarget?
        get() = pendingDeleteTargetId?.let { id -> targets.firstOrNull { it.id == id } }

    fun probeStatusFor(targetId: String): ServerProbeStatus =
        probeStatuses[targetId] ?: ServerProbeStatus.Idle
}

fun TargetStore.toUiState(
    probeStatuses: Map<String, ServerProbeStatus> = emptyMap(),
    status: WakeStatus = WakeStatus.Idle,
    editorState: TargetEditorState? = null,
    pendingDeleteTargetId: String? = null,
    logs: List<ActivityLogEntry> = emptyList(),
    isLogsScreenOpen: Boolean = false,
): WolUiState = WolUiState(
    targets = targets,
    selectedTargetId = selectedTarget?.id.orEmpty(),
    probeStatuses = probeStatuses,
    status = status,
    editorState = editorState,
    pendingDeleteTargetId = pendingDeleteTargetId,
    logs = logs,
    isLogsScreenOpen = isLogsScreenOpen,
)
