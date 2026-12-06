package com.example.wakeonlan.domain

data class SavedTarget(
    val id: String = DEFAULT_ID,
    val target: WolTarget = WolTarget(),
    val bootConfig: BootVerificationConfig = BootVerificationConfig(),
) {
    companion object {
        const val DEFAULT_ID = "default-ubuntu-home"
    }
}
