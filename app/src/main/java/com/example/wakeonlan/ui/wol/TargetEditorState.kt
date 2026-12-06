package com.example.wakeonlan.ui.wol

import com.example.wakeonlan.domain.BootVerificationConfig
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.WolTarget
import com.example.wakeonlan.domain.WolValidator

data class TargetEditorState(
    val mode: TargetEditorMode,
    val nameInput: String,
    val macInput: String,
    val ipInput: String,
    val port: Int,
    val serverIpInput: String,
    val probePortInput: String,
    val timeoutSecondsInput: String,
    val initialName: String = nameInput,
    val initialMac: String = macInput,
    val initialIp: String = ipInput,
    val initialServerIp: String = serverIpInput,
    val initialProbePort: String = probePortInput,
    val initialTimeoutSeconds: String = timeoutSecondsInput,
    val isMacInvalid: Boolean = false,
    val isIpInvalid: Boolean = false,
    val isServerIpInvalid: Boolean = false,
    val isProbePortInvalid: Boolean = false,
    val isTimeoutInvalid: Boolean = false,
    val isDuplicateError: Boolean = false,
    val hasSharedProbeEndpointWarning: Boolean = false,
    val showAllErrors: Boolean = false,
    val showDiscardDialog: Boolean = false,
    val showDeleteDialog: Boolean = false,
) {
    val hasUnsavedChanges: Boolean
        get() = (nameInput != initialName) ||
            (macInput != initialMac) ||
            (ipInput != initialIp) ||
            (serverIpInput != initialServerIp) ||
            (probePortInput != initialProbePort) ||
            (timeoutSecondsInput != initialTimeoutSeconds)

    val isFormValid: Boolean
        get() = !isMacInvalid &&
            !isIpInvalid &&
            !isServerIpInvalid &&
            !isProbePortInvalid &&
            !isTimeoutInvalid &&
            WolValidator.isValidPort(port)

    val showMacError: Boolean
        get() = isMacInvalid && (showAllErrors || macInput.isNotEmpty())

    val showIpError: Boolean
        get() = isIpInvalid && (showAllErrors || ipInput.isNotEmpty())

    val showServerIpError: Boolean
        get() = isServerIpInvalid && (showAllErrors || serverIpInput.isNotEmpty())

    val showProbePortError: Boolean
        get() = isProbePortInvalid && (showAllErrors || probePortInput.isNotEmpty())

    val showTimeoutError: Boolean
        get() = isTimeoutInvalid && (showAllErrors || timeoutSecondsInput.isNotEmpty())

    fun validated(showAllErrors: Boolean = this.showAllErrors): TargetEditorState = copy(
        isMacInvalid = !WolValidator.isValidMac(macInput),
        isIpInvalid = !WolValidator.isValidIpv4(ipInput),
        isServerIpInvalid = !WolValidator.isValidIpv4(serverIpInput),
        isProbePortInvalid = WolValidator.parseValidPort(probePortInput) == null,
        isTimeoutInvalid = WolValidator.parseValidTimeoutSeconds(timeoutSecondsInput) == null,
        showAllErrors = showAllErrors,
    )

    companion object {
        fun forNewTarget(): TargetEditorState = TargetEditorState(
            mode = TargetEditorMode.Add,
            nameInput = "",
            macInput = "",
            ipInput = WolTarget.DEFAULT_BROADCAST_IP,
            port = WolTarget.DEFAULT_PORT,
            serverIpInput = "",
            probePortInput = BootVerificationConfig.DEFAULT_PROBE_PORT.toString(),
            timeoutSecondsInput = BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS.toString(),
        ).validated(showAllErrors = false)

        fun forExistingTarget(saved: SavedTarget): TargetEditorState = TargetEditorState(
            mode = TargetEditorMode.Edit(saved.id),
            nameInput = saved.target.name,
            macInput = saved.target.macAddress,
            ipInput = saved.target.broadcastIp,
            port = saved.target.port,
            serverIpInput = saved.bootConfig.serverIp,
            probePortInput = saved.bootConfig.probePort.toString(),
            timeoutSecondsInput = saved.bootConfig.timeoutSeconds.toString(),
        ).validated(showAllErrors = true)

        fun defaultsForMode(
            mode: TargetEditorMode,
            existingPort: Int = WolTarget.DEFAULT_PORT,
            baseline: TargetEditorState? = null,
        ): TargetEditorState = TargetEditorState(
            mode = mode,
            nameInput = WolTarget.DEFAULT_NAME,
            macInput = WolTarget.DEFAULT_MAC,
            ipInput = WolTarget.DEFAULT_BROADCAST_IP,
            port = existingPort,
            serverIpInput = BootVerificationConfig.DEFAULT_SERVER_IP,
            probePortInput = BootVerificationConfig.DEFAULT_PROBE_PORT.toString(),
            timeoutSecondsInput = BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS.toString(),
            initialName = baseline?.initialName ?: WolTarget.DEFAULT_NAME,
            initialMac = baseline?.initialMac ?: WolTarget.DEFAULT_MAC,
            initialIp = baseline?.initialIp ?: WolTarget.DEFAULT_BROADCAST_IP,
            initialServerIp = baseline?.initialServerIp ?: BootVerificationConfig.DEFAULT_SERVER_IP,
            initialProbePort = baseline?.initialProbePort ?: BootVerificationConfig.DEFAULT_PROBE_PORT.toString(),
            initialTimeoutSeconds = baseline?.initialTimeoutSeconds
                ?: BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS.toString(),
        ).validated(showAllErrors = true)
    }
}
