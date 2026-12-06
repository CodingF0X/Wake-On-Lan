package com.example.wakeonlan.ui.wol

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.wakeonlan.R
import com.example.wakeonlan.domain.WolTarget
import com.example.wakeonlan.domain.WolValidator
import com.example.wakeonlan.ui.theme.StatusOfflineRed
import com.example.wakeonlan.ui.theme.WarningAmber
import com.example.wakeonlan.ui.theme.WarningAmberBg

private val MacKeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.Characters,
    autoCorrectEnabled = false,
)

private val NumberKeyboardOptions = KeyboardOptions(
    keyboardType = KeyboardType.Number,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetEditorScreen(
    state: TargetEditorState,
    canDelete: Boolean,
    onNameChanged: (String) -> Unit,
    onMacChanged: (String) -> Unit,
    onIpChanged: (String) -> Unit,
    onServerIpChanged: (String) -> Unit,
    onProbePortChanged: (String) -> Unit,
    onTimeoutSecondsChanged: (String) -> Unit,
    onResetDefaultsClick: () -> Unit,
    onSaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onNavigateBack: () -> Unit,
    onDismissDiscardDialog: () -> Unit,
    onDiscardChanges: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    BackHandler(
        enabled = !state.showDiscardDialog && !state.showDeleteDialog,
        onBack = onNavigateBack,
    )

    if (state.showDiscardDialog) {
        WolConfirmDialog(
            title = stringResource(R.string.dialog_discard_title),
            message = stringResource(R.string.dialog_discard_message),
            cancelLabel = stringResource(R.string.action_cancel),
            confirmLabel = stringResource(R.string.action_discard),
            iconTint = WarningAmber,
            iconBackground = WarningAmberBg,
            confirmContainerColor = MaterialTheme.colorScheme.errorContainer,
            confirmContentColor = MaterialTheme.colorScheme.onErrorContainer,
            onCancel = onDismissDiscardDialog,
            onConfirm = onDiscardChanges,
        )
    }

    if (state.showDeleteDialog) {
        val targetName = state.initialName.ifBlank {
            state.nameInput.ifBlank { WolTarget.DEFAULT_NAME }
        }
        DeleteTargetConfirmDialog(
            targetName = targetName,
            onCancel = onDismissDeleteDialog,
            onConfirm = onConfirmDelete,
        )
    }

    val titleRes = when (state.mode) {
        TargetEditorMode.Add -> R.string.title_add_target
        is TargetEditorMode.Edit -> R.string.title_edit_target
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleRes)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        BackArrowGlyph(
                            tint = MaterialTheme.colorScheme.onSurface,
                            description = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    if ((state.mode is TargetEditorMode.Edit) && canDelete) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.size(48.dp),
                        ) {
                            DeleteGlyph(
                                tint = StatusOfflineRed,
                                description = stringResource(R.string.cd_delete_target),
                                size = 28.dp,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            TargetConfigCard(
                state = state,
                onNameChanged = onNameChanged,
                onMacChanged = onMacChanged,
                onIpChanged = onIpChanged,
                onResetClick = onResetDefaultsClick,
            )

            Spacer(modifier = Modifier.height(16.dp))

            BootVerificationCard(
                state = state,
                onServerIpChanged = onServerIpChanged,
                onProbePortChanged = onProbePortChanged,
                onTimeoutSecondsChanged = onTimeoutSecondsChanged,
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (state.isDuplicateError) {
                Text(
                    text = stringResource(R.string.error_duplicate_target),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }

            Button(
                onClick = onSaveClick,
                enabled = state.isFormValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_save_target),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TargetConfigCard(
    state: TargetEditorState,
    onNameChanged: (String) -> Unit,
    onMacChanged: (String) -> Unit,
    onIpChanged: (String) -> Unit,
    onResetClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_target_config),
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(onClick = onResetClick) {
                    Text(stringResource(R.string.action_reset_defaults))
                }
            }

            ValidatedTextField(
                value = state.nameInput,
                onValueChange = onNameChanged,
                labelRes = R.string.label_device_name,
                placeholderRes = R.string.placeholder_device_name,
                modifier = Modifier.fillMaxWidth(),
            )

            MacAddressTextField(
                value = state.macInput,
                editorMode = state.mode,
                onValueChange = onMacChanged,
                isError = state.showMacError || state.isDuplicateError,
                errorRes = if (state.isDuplicateError) {
                    R.string.error_duplicate_target
                } else {
                    R.string.error_invalid_mac
                },
                modifier = Modifier.fillMaxWidth(),
            )

            ValidatedTextField(
                value = state.ipInput,
                onValueChange = onIpChanged,
                labelRes = R.string.label_broadcast_ip,
                placeholderRes = R.string.placeholder_broadcast_ip,
                isError = state.showIpError,
                errorRes = R.string.error_invalid_ip,
                keyboardOptions = NumberKeyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BootVerificationCard(
    state: TargetEditorState,
    onServerIpChanged: (String) -> Unit,
    onProbePortChanged: (String) -> Unit,
    onTimeoutSecondsChanged: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.section_boot_verification),
                style = MaterialTheme.typography.titleMedium,
            )

            ValidatedTextField(
                value = state.serverIpInput,
                onValueChange = onServerIpChanged,
                labelRes = R.string.label_server_ip,
                placeholderRes = R.string.placeholder_server_ip,
                isError = state.showServerIpError,
                errorRes = R.string.error_invalid_ip,
                keyboardOptions = NumberKeyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ValidatedTextField(
                    value = state.probePortInput,
                    onValueChange = onProbePortChanged,
                    labelRes = R.string.label_health_check_port,
                    isError = state.showProbePortError,
                    errorRes = R.string.error_invalid_port,
                    keyboardOptions = NumberKeyboardOptions,
                    modifier = Modifier.weight(1f),
                )

                ValidatedTextField(
                    value = state.timeoutSecondsInput,
                    onValueChange = onTimeoutSecondsChanged,
                    labelRes = R.string.label_probe_timeout_seconds,
                    isError = state.showTimeoutError,
                    errorRes = R.string.error_invalid_timeout,
                    keyboardOptions = NumberKeyboardOptions,
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PresetChip(
                    selected = state.probePortInput.trim() == "22",
                    labelRes = R.string.chip_port_ssh,
                ) { onProbePortChanged("22") }
                PresetChip(
                    selected = state.probePortInput.trim() == "443",
                    labelRes = R.string.chip_port_https,
                ) { onProbePortChanged("443") }
                PresetChip(
                    selected = state.probePortInput.trim() == "2283",
                    labelRes = R.string.chip_port_immich,
                ) { onProbePortChanged("2283") }
                PresetChip(
                    selected = state.timeoutSecondsInput.trim() == "60",
                    labelRes = R.string.chip_timeout_60s,
                ) { onTimeoutSecondsChanged("60") }
                PresetChip(
                    selected = state.timeoutSecondsInput.trim() == "90",
                    labelRes = R.string.chip_timeout_90s,
                ) { onTimeoutSecondsChanged("90") }
            }

            val parsedPort = state.probePortInput.trim().toIntOrNull()
            if (state.hasSharedProbeEndpointWarning &&
                state.serverIpInput.isNotBlank() &&
                (parsedPort != null)
            ) {
                Text(
                    text = stringResource(
                        R.string.warning_shared_probe_endpoint,
                        state.serverIpInput.trim(),
                        parsedPort,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber,
                )
            }
        }
    }
}

@Composable
private fun PresetChip(
    selected: Boolean,
    @StringRes labelRes: Int,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(labelRes)) },
    )
}

@Composable
private fun MacAddressTextField(
    value: String,
    editorMode: TargetEditorMode,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    @StringRes errorRes: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var fieldValue by remember(editorMode) {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length),
            ),
        )
    }

    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(
                text = value,
                selection = TextRange(value.length),
            )
        }
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { incoming ->
            if (incoming.text == fieldValue.text) {
                fieldValue = incoming
            } else {
                val (formattedText, selectionEnd) = WolValidator.formatMacEdit(
                    previousText = fieldValue.text,
                    newText = incoming.text,
                    newCursorOffset = incoming.selection.end,
                )
                fieldValue = TextFieldValue(
                    text = formattedText,
                    selection = TextRange(selectionEnd),
                )
                if (formattedText != value) {
                    onValueChange(formattedText)
                }
            }
        },
        label = { Text(stringResource(R.string.label_mac_address)) },
        placeholder = { Text(stringResource(R.string.placeholder_mac_address)) },
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(errorRes)) }
        } else {
            null
        },
        trailingIcon = {
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    val clipText = clipboard?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                        .orEmpty()
                    if (clipText.isNotBlank()) {
                        val formatted = WolValidator.formatMacEdit(
                            previousText = "",
                            newText = clipText,
                            newCursorOffset = clipText.length,
                        )
                        fieldValue = TextFieldValue(
                            text = formatted.text,
                            selection = TextRange(formatted.selectionEnd),
                        )
                        onValueChange(formatted.text)
                    }
                },
            ) {
                PasteGlyph(
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    description = stringResource(R.string.cd_paste_mac),
                )
            }
        },
        singleLine = true,
        keyboardOptions = MacKeyboardOptions,
        modifier = modifier,
    )
}

@Composable
private fun ValidatedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes labelRes: Int,
    modifier: Modifier = Modifier,
    @StringRes placeholderRes: Int? = null,
    isError: Boolean = false,
    @StringRes errorRes: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        placeholder = placeholderRes?.let { res ->
            { Text(stringResource(res)) }
        },
        isError = isError,
        supportingText = if (isError && (errorRes != null)) {
            { Text(stringResource(errorRes)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        modifier = modifier,
    )
}
