package com.example.wakeonlan.domain

data class TargetStore(
    val targets: List<SavedTarget> = emptyList(),
    val selectedTargetId: String = "",
) {
    val selectedTarget: SavedTarget?
        get() = targets.firstOrNull { it.id == selectedTargetId }
            ?: targets.firstOrNull()
}
