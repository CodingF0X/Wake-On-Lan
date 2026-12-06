package com.example.wakeonlan.ui.wol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.wakeonlan.R
import com.example.wakeonlan.ui.theme.StatusOfflinePillBg
import com.example.wakeonlan.ui.theme.StatusOfflineRed

@Composable
fun DeleteTargetConfirmDialog(
    targetName: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    WolConfirmDialog(
        title = stringResource(R.string.dialog_delete_title),
        message = stringResource(R.string.dialog_delete_message, targetName),
        cancelLabel = stringResource(R.string.action_cancel),
        confirmLabel = stringResource(R.string.action_delete),
        iconTint = StatusOfflineRed,
        iconBackground = StatusOfflinePillBg,
        confirmContainerColor = StatusOfflineRed,
        confirmContentColor = Color.White,
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}

@Composable
fun WolConfirmDialog(
    title: String,
    message: String,
    cancelLabel: String,
    confirmLabel: String,
    iconTint: Color,
    iconBackground: Color,
    confirmContainerColor: Color,
    confirmContentColor: Color,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(color = iconBackground, shape = CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        WarningGlyph(tint = iconTint)
                    }

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(15.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = cancelLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = confirmContainerColor,
                            contentColor = confirmContentColor,
                        ),
                    ) {
                        Text(text = confirmLabel)
                    }
                }
            }
        }
    }
}
