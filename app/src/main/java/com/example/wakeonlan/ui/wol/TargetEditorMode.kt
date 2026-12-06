package com.example.wakeonlan.ui.wol

sealed interface TargetEditorMode {
    data object Add : TargetEditorMode
    data class Edit(val targetId: String) : TargetEditorMode
}
