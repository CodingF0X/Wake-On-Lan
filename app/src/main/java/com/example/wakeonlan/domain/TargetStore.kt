package com.example.wakeonlan.domain

data class TargetStore(
    val targets: List<SavedTarget> = listOf(SavedTarget()),
    val selectedTargetId: String = SavedTarget.DEFAULT_ID,
) {
    val selectedTarget: SavedTarget?
        get() = targets.firstOrNull { it.id == selectedTargetId }
            ?: targets.firstOrNull()
}
