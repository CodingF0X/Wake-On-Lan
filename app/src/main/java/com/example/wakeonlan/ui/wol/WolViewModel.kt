package com.example.wakeonlan.ui.wol

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.wakeonlan.data.ActivityLogRepository
import com.example.wakeonlan.data.JsonActivityLogRepository
import com.example.wakeonlan.data.TargetPreferencesRepository
import com.example.wakeonlan.data.TargetRepository
import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.ActivityLogEvent
import com.example.wakeonlan.domain.BootVerificationConfig
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.ServerProbeStatus
import com.example.wakeonlan.domain.TargetLogAction
import com.example.wakeonlan.domain.TargetStore
import com.example.wakeonlan.domain.WakeError
import com.example.wakeonlan.domain.WakeStatus
import com.example.wakeonlan.domain.WolFailure
import com.example.wakeonlan.domain.WolTarget
import com.example.wakeonlan.domain.WolValidator
import com.example.wakeonlan.network.AndroidLocalNetworkProvider
import com.example.wakeonlan.network.LocalNetworkProvider
import com.example.wakeonlan.network.NoOpLocalNetworkProvider
import com.example.wakeonlan.network.ServerProbeRepository
import com.example.wakeonlan.network.TcpServerProbeRepository
import com.example.wakeonlan.network.UdpWolRepository
import com.example.wakeonlan.network.WolRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class WolViewModel(
    private val prefsRepo: TargetRepository,
    private val wolRepo: WolRepository,
    private val probeRepo: ServerProbeRepository,
    private val nowProvider: () -> LocalTime = { LocalTime.now() },
    private val idProvider: () -> String = { UUID.randomUUID().toString() },
    private val acknowledgementDuration: Duration = ACKNOWLEDGEMENT_DURATION,
    private val pollInterval: Duration = POLL_INTERVAL,
    private val elapsedMsProvider: () -> Long = { System.nanoTime() / 1_000_000L },
    private val logRepo: ActivityLogRepository = NoOpActivityLogRepository,
    private val logIdProvider: () -> String = { UUID.randomUUID().toString() },
    private val localNetworkProvider: LocalNetworkProvider = NoOpLocalNetworkProvider,
) : ViewModel() {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val _uiState = MutableStateFlow(WolUiState())
    val uiState: StateFlow<WolUiState> = _uiState.asStateFlow()

    private var hasUserMutatedStore = false
    private var hasUserClearedLogs = false
    private val lastWakeAttemptMsByTarget = mutableMapOf<String, Long>()
    private var statusTimeoutJob: Job? = null
    private val probeJobs = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            val savedStore = prefsRepo.loadStore()
            if (!hasUserMutatedStore) {
                _uiState.update { current ->
                    savedStore.toUiState(
                        probeStatuses = current.probeStatuses,
                        status = current.status,
                        editorState = current.editorState,
                        pendingDeleteTargetId = current.pendingDeleteTargetId,
                        logs = current.logs,
                        isLogsScreenOpen = current.isLogsScreenOpen,
                    )
                }
            }
        }
        viewModelScope.launch {
            val persistedLogs = logRepo.loadLogs()
            if (!hasUserClearedLogs) {
                var clearedOnOverflow = false
                _uiState.update { current ->
                    val persistedIds = persistedLogs.mapTo(HashSet(persistedLogs.size)) { it.id }
                    val inMemoryTail = current.logs.filterNot { it.id in persistedIds }
                    val merged = persistedLogs + inMemoryTail
                    clearedOnOverflow = merged.size >= MAX_LOG_ENTRIES
                    current.copy(logs = if (clearedOnOverflow) emptyList() else merged)
                }
                if (clearedOnOverflow) {
                    logRepo.clearLogs()
                }
            }
        }
    }

    fun openLogs() {
        _uiState.update { it.copy(isLogsScreenOpen = true) }
    }

    fun closeLogs() {
        _uiState.update { it.copy(isLogsScreenOpen = false) }
    }

    fun clearLogs() {
        hasUserClearedLogs = true
        _uiState.update { it.copy(logs = emptyList()) }
        viewModelScope.launch {
            logRepo.clearLogs()
        }
    }

    fun selectTarget(targetId: String) {
        val current = _uiState.value
        val selected = current.targets.firstOrNull { it.id == targetId } ?: return
        if (current.selectedTargetId == targetId) {
            return
        }
        hasUserMutatedStore = true
        statusTimeoutJob?.cancel()
        statusTimeoutJob = null
        val logEntry = createLogEntry(
            ActivityLogEvent.TargetSelected(
                targetName = selected.target.name,
                macAddress = selected.target.macAddress,
            ),
        )
        var autoCleared = false
        _uiState.update { state ->
            val nextLogs = state.logs + logEntry
            autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
            val clearedStatus = if ((state.status is WakeStatus.Success) ||
                (state.status is WakeStatus.ServerOnline) ||
                (state.status is WakeStatus.Error)
            ) {
                WakeStatus.Idle
            } else {
                state.status
            }
            state.copy(
                selectedTargetId = targetId,
                status = clearedStatus,
                logs = if (autoCleared) emptyList() else nextLogs,
            )
        }
        persistLogEntry(logEntry, autoCleared)
        val updated = _uiState.value
        viewModelScope.launch {
            prefsRepo.saveStore(TargetStore(updated.targets, updated.selectedTargetId))
        }
    }

    fun moveTarget(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        val currentTargets = _uiState.value.targets
        if ((fromIndex !in currentTargets.indices) || (toIndex !in currentTargets.indices)) {
            return
        }

        hasUserMutatedStore = true
        _uiState.update { state ->
            if ((fromIndex !in state.targets.indices) || (toIndex !in state.targets.indices)) {
                return@update state
            }
            val reordered = state.targets.toMutableList().apply {
                val moved = removeAt(fromIndex)
                add(toIndex, moved)
            }
            state.copy(targets = reordered)
        }
    }

    fun finishTargetReorder(movedTargetId: String? = null, didReorder: Boolean = true) {
        val state = _uiState.value
        if (didReorder && (movedTargetId != null)) {
            state.targets.firstOrNull { it.id == movedTargetId }?.let { movedTarget ->
                appendLog(
                    ActivityLogEvent.TargetUpdated(
                        targetName = movedTarget.target.name,
                        macAddress = movedTarget.target.macAddress,
                        action = TargetLogAction.REORDERED,
                    ),
                )
            }
        }
        val snapshot = _uiState.value
        viewModelScope.launch {
            prefsRepo.saveStore(TargetStore(snapshot.targets, snapshot.selectedTargetId))
        }
    }

    fun openAddTarget() {
        _uiState.update { state ->
            state.copy(
                editorState = TargetEditorState.forNewTarget().withSharedEndpointWarning(state.targets),
            )
        }
    }

    fun openEditTarget(targetId: String = _uiState.value.selectedTarget?.id.orEmpty()) {
        val state = _uiState.value
        val target = state.targets.firstOrNull { it.id == targetId } ?: return
        _uiState.update {
            it.copy(
                editorState = TargetEditorState.forExistingTarget(target)
                    .withSharedEndpointWarning(it.targets),
            )
        }
    }

    fun requestCloseEditor() {
        val editor = _uiState.value.editorState ?: return
        if (editor.hasUnsavedChanges) {
            _uiState.update { it.copy(editorState = editor.copy(showDiscardDialog = true)) }
        } else {
            _uiState.update { it.copy(editorState = null) }
        }
    }

    fun dismissDiscardDialog() {
        updateEditor { it.copy(showDiscardDialog = false) }
    }

    fun discardEditorChanges() {
        _uiState.update { it.copy(editorState = null) }
    }

    fun requestEditorDeleteConfirmation() {
        val editor = _uiState.value.editorState ?: return
        if (editor.mode is TargetEditorMode.Edit) {
            _uiState.update { it.copy(editorState = editor.copy(showDeleteDialog = true)) }
        }
    }

    fun dismissEditorDeleteDialog() {
        updateEditor { it.copy(showDeleteDialog = false) }
    }

    fun confirmEditorDelete() {
        val mode = (_uiState.value.editorState?.mode as? TargetEditorMode.Edit) ?: return
        deleteTarget(mode.targetId)
    }

    fun onEditorNameChanged(value: String) = updateEditor { it.copy(nameInput = value) }

    fun onEditorMacChanged(value: String) = updateEditor {
        val formatted = if (value == it.macInput) {
            value
        } else {
            WolValidator.formatMacEdit(
                previousText = it.macInput,
                newText = value,
                newCursorOffset = value.length,
            ).text
        }
        it.copy(
            macInput = formatted,
            isMacInvalid = !WolValidator.isValidMac(formatted),
            isDuplicateError = false,
        )
    }

    fun onEditorIpChanged(value: String) = updateEditor {
        it.copy(ipInput = value, isIpInvalid = !WolValidator.isValidIpv4(value))
    }

    fun onEditorServerIpChanged(value: String) = updateEditor {
        it.copy(serverIpInput = value, isServerIpInvalid = !WolValidator.isValidIpv4(value))
            .withSharedEndpointWarning()
    }

    fun onEditorProbePortChanged(value: String) = updateEditor {
        it.copy(
            probePortInput = value,
            isProbePortInvalid = WolValidator.parseValidPort(value) == null,
        ).withSharedEndpointWarning()
    }

    fun onEditorTimeoutSecondsChanged(value: String) = updateEditor {
        it.copy(
            timeoutSecondsInput = value,
            isTimeoutInvalid = WolValidator.parseValidTimeoutSeconds(value) == null,
        )
    }

    fun resetEditorDefaults() {
        _uiState.update { state ->
            val editor = state.editorState ?: return@update state
            state.copy(
                editorState = TargetEditorState.defaultsForMode(
                    mode = editor.mode,
                    existingPort = editor.port,
                    baseline = editor,
                ).withSharedEndpointWarning(state.targets),
            )
        }
    }

    fun saveTarget() {
        val editor = _uiState.value.editorState ?: return
        val validated = editor.validated(showAllErrors = true).copy(isDuplicateError = false)
        val probePort = WolValidator.parseValidPort(validated.probePortInput)
        val timeoutSeconds = WolValidator.parseValidTimeoutSeconds(validated.timeoutSecondsInput)
        if (!validated.isFormValid || (probePort == null) || (timeoutSeconds == null)) {
            _uiState.update { it.copy(editorState = validated) }
            return
        }

        val normalizedMac = WolValidator.normalizeMac(validated.macInput)
        val editingTargetId = (validated.mode as? TargetEditorMode.Edit)?.targetId
        val isDuplicate = _uiState.value.targets.any { existing ->
            (existing.id != editingTargetId) &&
                (WolValidator.normalizeMac(existing.target.macAddress) == normalizedMac)
        }
        if (isDuplicate) {
            _uiState.update {
                it.copy(editorState = validated.copy(isDuplicateError = true))
            }
            return
        }

        val targetId = editingTargetId ?: idProvider()
        val savedTarget = SavedTarget(
            id = targetId,
            target = WolTarget(
                name = validated.nameInput.trim().ifBlank { WolTarget.DEFAULT_NAME },
                macAddress = normalizedMac,
                broadcastIp = validated.ipInput.trim(),
                port = validated.port,
            ),
            bootConfig = BootVerificationConfig(
                serverIp = validated.serverIpInput.trim(),
                probePort = probePort,
                timeoutSeconds = timeoutSeconds,
            ),
        )

        hasUserMutatedStore = true
        if (validated.mode is TargetEditorMode.Edit) {
            probeJobs.remove(targetId)?.cancel()
        }

        val logAction = when (validated.mode) {
            TargetEditorMode.Add -> TargetLogAction.ADDED
            is TargetEditorMode.Edit -> TargetLogAction.EDITED
        }
        val logEntry = createLogEntry(
            ActivityLogEvent.TargetUpdated(
                targetName = savedTarget.target.name,
                macAddress = savedTarget.target.macAddress,
                action = logAction,
            ),
        )

        var storeToPersist: TargetStore? = null
        var autoCleared = false
        _uiState.update { state ->
            val updatedTargets = when (validated.mode) {
                TargetEditorMode.Add -> state.targets + savedTarget
                is TargetEditorMode.Edit -> state.targets.moveToTop(savedTarget)
            }
            val updatedProbeStatuses = if (validated.mode is TargetEditorMode.Edit) {
                state.probeStatuses - targetId
            } else {
                state.probeStatuses
            }
            val nextLogs = state.logs + logEntry
            autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
            storeToPersist = TargetStore(
                targets = updatedTargets,
                selectedTargetId = targetId,
            )
            state.copy(
                targets = updatedTargets,
                selectedTargetId = targetId,
                probeStatuses = updatedProbeStatuses,
                editorState = null,
                logs = if (autoCleared) emptyList() else nextLogs,
            )
        }

        persistLogEntry(logEntry, autoCleared)
        storeToPersist?.let { store ->
            viewModelScope.launch {
                prefsRepo.saveStore(store)
            }
        }
    }

    fun requestDeleteConfirmation(targetId: String) {
        _uiState.update { state ->
            if (state.targets.any { it.id == targetId }) {
                state.copy(pendingDeleteTargetId = targetId)
            } else {
                state
            }
        }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(pendingDeleteTargetId = null) }
    }

    fun confirmDeleteTarget() {
        val targetId = _uiState.value.pendingDeleteTargetId ?: return
        deleteTarget(targetId)
    }

    fun deleteTarget(targetId: String) {
        val targetToDelete = _uiState.value.targets.firstOrNull { it.id == targetId } ?: return

        hasUserMutatedStore = true
        lastWakeAttemptMsByTarget.remove(targetId)
        probeJobs.remove(targetId)?.cancel()

        val logEntry = createLogEntry(
            ActivityLogEvent.TargetUpdated(
                targetName = targetToDelete.target.name,
                macAddress = targetToDelete.target.macAddress,
                action = TargetLogAction.DELETED,
            ),
        )

        var storeToPersist: TargetStore? = null
        var autoCleared = false
        _uiState.update { state ->
            val remaining = state.targets.filterNot { it.id == targetId }
            val nextSelectedId = if (state.selectedTargetId == targetId) {
                remaining.firstOrNull()?.id.orEmpty()
            } else {
                state.selectedTargetId
            }
            val nextLogs = state.logs + logEntry
            autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
            storeToPersist = TargetStore(remaining, nextSelectedId)
            state.copy(
                targets = remaining,
                selectedTargetId = nextSelectedId,
                probeStatuses = state.probeStatuses - targetId,
                editorState = null,
                pendingDeleteTargetId = null,
                logs = if (autoCleared) emptyList() else nextLogs,
            )
        }

        persistLogEntry(logEntry, autoCleared)
        storeToPersist?.let { store ->
            viewModelScope.launch {
                prefsRepo.saveStore(store)
            }
        }
    }

    fun wakeServer() {
        val current = _uiState.value
        if (current.status is WakeStatus.Sending) return

        val selected = current.selectedTarget ?: return
        val wolTarget = selected.target
        val bootConfig = selected.bootConfig
        if (!WolValidator.isValidMac(wolTarget.macAddress) ||
            !WolValidator.isValidIpv4(wolTarget.broadcastIp) ||
            !WolValidator.isValidPort(wolTarget.port) ||
            !WolValidator.isValidIpv4(bootConfig.serverIp) ||
            !WolValidator.isValidPort(bootConfig.probePort) ||
            !WolValidator.isValidTimeoutSeconds(bootConfig.timeoutSeconds)
        ) {
            statusTimeoutJob?.cancel()
            val logEntry = createLogEntry(
                ActivityLogEvent.MagicPacketFailed(
                    targetName = wolTarget.name,
                    macAddress = wolTarget.macAddress,
                    broadcastIp = wolTarget.broadcastIp,
                    error = WakeError.INVALID_TARGET,
                ),
            )
            var autoCleared = false
            _uiState.update { state ->
                val nextLogs = state.logs + logEntry
                autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                state.copy(
                    status = WakeStatus.Error(WakeError.INVALID_TARGET),
                    logs = if (autoCleared) emptyList() else nextLogs,
                )
            }
            persistLogEntry(logEntry, autoCleared)
            scheduleStatusTimeout()
            return
        }

        // Rate-limit: at most one Magic Packet per target per MIN_WAKE_INTERVAL to prevent LAN spam
        val nowMs = elapsedMsProvider()
        val lastAttemptMs = lastWakeAttemptMsByTarget[selected.id]
        if ((lastAttemptMs != null) &&
            ((nowMs - lastAttemptMs) < MIN_WAKE_INTERVAL.inWholeMilliseconds)
        ) {
            return
        }
        lastWakeAttemptMsByTarget[selected.id] = nowMs

        hasUserMutatedStore = true
        cancelAllStatusAndProbes()

        _uiState.update { state ->
            val cleanedProbes = state.probeStatuses
                .filterValues { it !is ServerProbeStatus.Probing } - selected.id
            state.copy(
                status = WakeStatus.Sending,
                probeStatuses = cleanedProbes,
            )
        }

        viewModelScope.launch {
            val wakeStartedAtMs = elapsedMsProvider()
            val result = wolRepo.sendMagicPacket(wolTarget)
            val timestamp = nowProvider().format(timeFormatter)

            result.fold(
                onSuccess = {
                    val logEntry = createLogEntry(
                        event = ActivityLogEvent.MagicPacketSent(
                            targetName = wolTarget.name,
                            macAddress = wolTarget.macAddress,
                            broadcastIp = wolTarget.broadcastIp,
                            port = wolTarget.port,
                        ),
                        timestamp = timestamp,
                    )
                    var storeToPersist: TargetStore? = null
                    var autoCleared = false
                    var targetStillExists = false
                    _uiState.update { state ->
                        targetStillExists = state.targets.any { it.id == selected.id }
                        if (!targetStillExists) {
                            return@update state.copy(status = WakeStatus.Idle)
                        }
                        val reorderedTargets = state.targets.moveToTopById(selected.id)
                        val nextLogs = state.logs + logEntry
                        autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                        storeToPersist = TargetStore(reorderedTargets, selected.id)
                        state.copy(
                            targets = reorderedTargets,
                            selectedTargetId = selected.id,
                            status = WakeStatus.Success(
                                macAddress = wolTarget.macAddress,
                                formattedTime = timestamp,
                                targetName = wolTarget.name,
                            ),
                            logs = if (autoCleared) emptyList() else nextLogs,
                        )
                    }
                    if (!targetStillExists) return@launch
                    persistLogEntry(logEntry, autoCleared)
                    storeToPersist?.let { prefsRepo.saveStore(it) }
                    scheduleStatusTimeout()
                    startBootVerification(
                        targetId = selected.id,
                        targetName = wolTarget.name,
                        config = bootConfig,
                        wakeStartedAtMs = wakeStartedAtMs,
                    )
                },
                onFailure = { err ->
                    val wakeError = mapError(err)
                    val detail = err.cause
                        ?.let { cause ->
                            listOfNotNull(
                                cause.javaClass.simpleName.takeIf { it.isNotBlank() },
                                cause.message?.takeIf { it.isNotBlank() },
                            ).joinToString(": ")
                        }
                        .orEmpty()
                    val logEntry = createLogEntry(
                        event = ActivityLogEvent.MagicPacketFailed(
                            targetName = wolTarget.name,
                            macAddress = wolTarget.macAddress,
                            broadcastIp = wolTarget.broadcastIp,
                            error = wakeError,
                            detail = detail,
                        ),
                        timestamp = timestamp,
                    )
                    var autoCleared = false
                    prefsRepo.saveStore(TargetStore(_uiState.value.targets, selected.id))
                    _uiState.update { state ->
                        val nextLogs = state.logs + logEntry
                        autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                        state.copy(
                            status = WakeStatus.Error(wakeError),
                            logs = if (autoCleared) emptyList() else nextLogs,
                        )
                    }
                    persistLogEntry(logEntry, autoCleared)
                    scheduleStatusTimeout()
                },
            )
        }
    }

    fun resetDefaults() {
        hasUserMutatedStore = true
        lastWakeAttemptMsByTarget.clear()
        cancelAllStatusAndProbes()
        viewModelScope.launch {
            val defaultStore = prefsRepo.resetToDefault()
            val defaultTarget = defaultStore.selectedTarget
            val logEntry = defaultTarget?.let {
                createLogEntry(
                    ActivityLogEvent.TargetUpdated(
                        targetName = it.target.name,
                        macAddress = it.target.macAddress,
                        action = TargetLogAction.RESET,
                    ),
                )
            }
            var autoCleared = false
            _uiState.update { current ->
                val updatedLogs = if (logEntry != null) {
                    val nextLogs = current.logs + logEntry
                    autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                    if (autoCleared) emptyList() else nextLogs
                } else {
                    current.logs
                }
                defaultStore.toUiState(
                    logs = updatedLogs,
                    isLogsScreenOpen = current.isLogsScreenOpen,
                )
            }
            if (logEntry != null) {
                persistLogEntry(logEntry, autoCleared)
            }
        }
    }

    fun clearStatus() {
        statusTimeoutJob?.cancel()
        statusTimeoutJob = null
        _uiState.update { state ->
            if ((state.status is WakeStatus.Success) ||
                (state.status is WakeStatus.ServerOnline) ||
                (state.status is WakeStatus.Error)
            ) {
                state.copy(status = WakeStatus.Idle)
            } else {
                state
            }
        }
    }

    fun enterSleepMode() {
        cancelAllStatusAndProbes()
        val logEntry = createLogEntry(ActivityLogEvent.EnteredSleepMode)
        var autoCleared = false
        _uiState.update { state ->
            val cleanedProbes = state.probeStatuses.filterValues { it !is ServerProbeStatus.Probing }
            val nextLogs = state.logs + logEntry
            autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
            state.copy(
                status = WakeStatus.Idle,
                probeStatuses = cleanedProbes,
                logs = if (autoCleared) emptyList() else nextLogs,
            )
        }
        persistLogEntry(logEntry, autoCleared)
    }

    private fun startBootVerification(
        targetId: String,
        targetName: String,
        config: BootVerificationConfig,
        wakeStartedAtMs: Long,
    ) {
        probeJobs.remove(targetId)?.cancel()
        probeJobs[targetId] = viewModelScope.launch {
            updateProbeStatus(targetId, ServerProbeStatus.Probing(config.serverIp, config.probePort))
            appendLog(
                ActivityLogEvent.BootVerificationStarted(
                    targetName = targetName,
                    serverIp = config.serverIp,
                    probePort = config.probePort,
                    timeoutSeconds = config.timeoutSeconds,
                ),
            )

            var attemptNumber = 0
            val online = withTimeoutOrNull(config.timeoutSeconds.seconds) {
                var reached = false
                while (isActive && !reached) {
                    attemptNumber++
                    val isOpen = probeRepo.isPortOpen(
                        ip = config.serverIp,
                        port = config.probePort,
                        connectTimeoutMs = ServerProbeRepository.DEFAULT_CONNECT_TIMEOUT_MS,
                    )
                    appendLog(
                        ActivityLogEvent.HealthCheckAttempt(
                            targetName = targetName,
                            serverIp = config.serverIp,
                            probePort = config.probePort,
                            attemptNumber = attemptNumber,
                            isOpen = isOpen,
                        ),
                    )
                    if (isOpen) {
                        reached = true
                    } else {
                        delay(pollInterval)
                    }
                }
                reached
            } == true

            if (!isActive) return@launch
            val elapsedMs = (elapsedMsProvider() - wakeStartedAtMs).coerceAtLeast(0L)
            if (online) {
                val onlineLog = createLogEntry(
                    ActivityLogEvent.ServerOnline(
                        targetName = targetName,
                        serverIp = config.serverIp,
                        probePort = config.probePort,
                        elapsedMs = elapsedMs,
                    ),
                )
                var autoCleared = false
                var updatedSelectedStatus = false
                _uiState.update { state ->
                    if (state.targets.none { it.id == targetId }) {
                        return@update state
                    }
                    val nextLogs = state.logs + onlineLog
                    autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                    val isSelected = state.selectedTarget?.id == targetId
                    if (isSelected) {
                        updatedSelectedStatus = true
                    }
                    state.copy(
                        probeStatuses = state.probeStatuses +
                            (targetId to ServerProbeStatus.Online(config.serverIp, config.probePort)),
                        status = if (isSelected) {
                            WakeStatus.ServerOnline(config.serverIp, config.probePort, targetName)
                        } else {
                            state.status
                        },
                        logs = if (autoCleared) emptyList() else nextLogs,
                    )
                }
                persistLogEntry(onlineLog, autoCleared)
                if (updatedSelectedStatus) {
                    scheduleStatusTimeout()
                }
            } else {
                val timeoutLog = createLogEntry(
                    ActivityLogEvent.BootVerificationTimedOut(
                        targetName = targetName,
                        serverIp = config.serverIp,
                        probePort = config.probePort,
                        elapsedMs = elapsedMs,
                    ),
                )
                var autoCleared = false
                _uiState.update { state ->
                    if (state.targets.none { it.id == targetId }) {
                        return@update state
                    }
                    val nextLogs = state.logs + timeoutLog
                    autoCleared = nextLogs.size >= MAX_LOG_ENTRIES
                    state.copy(
                        probeStatuses = state.probeStatuses +
                            (targetId to ServerProbeStatus.TimedOut(config.serverIp, config.probePort)),
                        logs = if (autoCleared) emptyList() else nextLogs,
                    )
                }
                persistLogEntry(timeoutLog, autoCleared)
            }
            probeJobs.remove(targetId)
        }
    }

    private fun updateProbeStatus(targetId: String, probeStatus: ServerProbeStatus) {
        _uiState.update { state ->
            state.copy(probeStatuses = state.probeStatuses + (targetId to probeStatus))
        }
    }

    private fun createLogEntry(
        event: ActivityLogEvent,
        timestamp: String = nowProvider().format(timeFormatter),
    ): ActivityLogEntry = ActivityLogEntry(
        id = logIdProvider(),
        timestamp = timestamp,
        event = event,
    )

    private fun appendLog(
        event: ActivityLogEvent,
        timestamp: String = nowProvider().format(timeFormatter),
    ) {
        val entry = createLogEntry(event, timestamp)
        var autoCleared = false
        _uiState.update { state ->
            val next = state.logs + entry
            autoCleared = next.size >= MAX_LOG_ENTRIES
            state.copy(logs = if (autoCleared) emptyList() else next)
        }
        persistLogEntry(entry, autoCleared)
    }

    private fun persistLogEntry(entry: ActivityLogEntry, autoCleared: Boolean) {
        viewModelScope.launch {
            if (autoCleared) {
                logRepo.clearLogs()
            } else {
                logRepo.appendLog(entry)
            }
        }
    }

    private fun List<SavedTarget>.moveToTop(target: SavedTarget): List<SavedTarget> =
        listOf(target) + filterNot { it.id == target.id }

    private fun List<SavedTarget>.moveToTopById(targetId: String): List<SavedTarget> {
        val target = firstOrNull { it.id == targetId } ?: return this
        return moveToTop(target)
    }

    private fun scheduleStatusTimeout() {
        statusTimeoutJob?.cancel()
        statusTimeoutJob = viewModelScope.launch {
            delay(acknowledgementDuration)
            clearStatus()
        }
    }

    private fun cancelAllStatusAndProbes() {
        statusTimeoutJob?.cancel()
        statusTimeoutJob = null
        probeJobs.values.forEach { it.cancel() }
        probeJobs.clear()
    }

    private inline fun updateEditor(transform: (TargetEditorState) -> TargetEditorState) {
        _uiState.update { state ->
            val editor = state.editorState ?: return@update state
            state.copy(editorState = transform(editor))
        }
    }

    private fun TargetEditorState.withSharedEndpointWarning(
        targets: List<SavedTarget> = _uiState.value.targets,
    ): TargetEditorState {
        val editingId = (mode as? TargetEditorMode.Edit)?.targetId
        val trimmedIp = serverIpInput.trim()
        val parsedPort = WolValidator.parseValidPort(probePortInput)
        val sharesEndpoint = trimmedIp.isNotEmpty() &&
            (parsedPort != null) &&
            targets.any { existing ->
                (existing.id != editingId) &&
                    (existing.bootConfig.serverIp.trim() == trimmedIp) &&
                    (existing.bootConfig.probePort == parsedPort)
            }
        return copy(hasSharedProbeEndpointWarning = sharesEndpoint)
    }

    private fun mapError(err: Throwable): WakeError = when (err) {
        is WolFailure.NoNetwork -> WakeError.NO_NETWORK
        is WolFailure.NetworkError -> WakeError.NETWORK_FAILURE
        is WolFailure.PermissionDenied -> WakeError.PERMISSION_DENIED
        is WolFailure.InvalidTarget -> WakeError.INVALID_TARGET
        else -> WakeError.UNKNOWN
    }

    override fun onCleared() {
        localNetworkProvider.close()
        super.onCleared()
    }

    private object NoOpActivityLogRepository : ActivityLogRepository {
        override suspend fun loadLogs(): List<ActivityLogEntry> = emptyList()
        override suspend fun appendLog(entry: ActivityLogEntry): List<ActivityLogEntry> = emptyList()
        override suspend fun clearLogs() = Unit
    }

    companion object {
        val ACKNOWLEDGEMENT_DURATION: Duration = 10.seconds
        val POLL_INTERVAL: Duration = BootVerificationConfig.POLL_INTERVAL_SECONDS.seconds
        val MIN_WAKE_INTERVAL: Duration = 2.seconds
        const val MAX_LOG_ENTRIES = ActivityLogRepository.MAX_LOG_ENTRIES

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer {
                    val networkProvider = AndroidLocalNetworkProvider(appContext)
                    WolViewModel(
                        prefsRepo = TargetPreferencesRepository(appContext),
                        wolRepo = UdpWolRepository(networkProvider = networkProvider),
                        probeRepo = TcpServerProbeRepository(networkProvider = networkProvider),
                        logRepo = JsonActivityLogRepository(appContext),
                        localNetworkProvider = networkProvider,
                    )
                }
            }
        }
    }
}
