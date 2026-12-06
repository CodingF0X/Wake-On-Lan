package com.example.wakeonlan.ui.wol

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.wakeonlan.R
import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.ActivityLogEvent
import com.example.wakeonlan.domain.TargetLogAction
import com.example.wakeonlan.domain.WakeError
import com.example.wakeonlan.ui.theme.LightGreenPrimary
import com.example.wakeonlan.ui.theme.StatusOfflinePillBg
import com.example.wakeonlan.ui.theme.StatusOfflineRed
import com.example.wakeonlan.ui.theme.StatusOnlineGreen
import com.example.wakeonlan.ui.theme.StatusOnlinePillBg
import com.example.wakeonlan.ui.theme.WarningAmber
import com.example.wakeonlan.ui.theme.WarningAmberBg
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(
    logs: List<ActivityLogEntry>,
    onClearLogs: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    BackHandler(onBack = onNavigateBack)

    val listState = rememberLazyListState()

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.scrollToItem(logs.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_logs)) },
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
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Text(
                                text = stringResource(R.string.action_clear_logs),
                                color = LightGreenPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (logs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.logs_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.logs_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = logs,
                    key = { it.id },
                ) { entry ->
                    ActivityLogCard(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun ActivityLogCard(entry: ActivityLogEntry) {
    val presentation = entry.event.toPresentation()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = presentation.badgeBg,
                ) {
                    Text(
                        text = stringResource(presentation.categoryRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = presentation.badgeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = entry.timestamp,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = presentation.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            presentation.detail?.let { detailText ->
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            presentation.elapsedMs?.let { elapsed ->
                val formattedElapsed = formatElapsedDuration(elapsed)
                Surface(
                    shape = CircleShape,
                    color = presentation.badgeBg,
                ) {
                    Text(
                        text = stringResource(R.string.log_elapsed_format, formattedElapsed),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = presentation.badgeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

private data class LogPresentation(
    @param:StringRes val categoryRes: Int,
    val title: String,
    val detail: String?,
    val badgeBg: Color,
    val badgeText: Color,
    val elapsedMs: Long? = null,
)

@Composable
private fun ActivityLogEvent.toPresentation(): LogPresentation = when (this) {
    is ActivityLogEvent.MagicPacketSent -> LogPresentation(
        categoryRes = R.string.log_category_packet,
        title = stringResource(R.string.log_packet_sent_title, targetName),
        detail = stringResource(R.string.log_packet_sent_detail, macAddress, broadcastIp, port),
        badgeBg = MaterialTheme.colorScheme.primaryContainer,
        badgeText = MaterialTheme.colorScheme.onPrimaryContainer,
    )

    is ActivityLogEvent.MagicPacketFailed -> LogPresentation(
        categoryRes = R.string.log_category_error,
        title = stringResource(R.string.log_packet_failed_title, targetName),
        detail = stringResource(
            R.string.log_packet_failed_detail,
            macAddress,
            broadcastIp,
            if (detail.isNotBlank()) {
                "${stringResource(error.toErrorMessageRes())} ($detail)"
            } else {
                stringResource(error.toErrorMessageRes())
            },
        ),
        badgeBg = StatusOfflinePillBg,
        badgeText = StatusOfflineRed,
    )

    is ActivityLogEvent.BootVerificationStarted -> LogPresentation(
        categoryRes = R.string.log_category_check,
        title = stringResource(R.string.log_probe_started_title, targetName),
        detail = stringResource(R.string.log_probe_started_detail, serverIp, probePort, timeoutSeconds),
        badgeBg = MaterialTheme.colorScheme.secondaryContainer,
        badgeText = MaterialTheme.colorScheme.onSecondaryContainer,
    )

    is ActivityLogEvent.HealthCheckAttempt -> LogPresentation(
        categoryRes = if (isOpen) R.string.log_category_online else R.string.log_category_check,
        title = stringResource(R.string.log_health_check_title, attemptNumber, targetName),
        detail = stringResource(
            if (isOpen) {
                R.string.log_health_check_open_detail
            } else {
                R.string.log_health_check_closed_detail
            },
            serverIp,
            probePort,
        ),
        badgeBg = if (isOpen) StatusOnlinePillBg else MaterialTheme.colorScheme.surfaceVariant,
        badgeText = if (isOpen) StatusOnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
    )

    is ActivityLogEvent.ServerOnline -> LogPresentation(
        categoryRes = R.string.log_category_online,
        title = stringResource(R.string.log_server_online_title, targetName),
        detail = stringResource(R.string.log_server_online_detail, serverIp, probePort),
        badgeBg = StatusOnlinePillBg,
        badgeText = StatusOnlineGreen,
        elapsedMs = elapsedMs,
    )

    is ActivityLogEvent.BootVerificationTimedOut -> LogPresentation(
        categoryRes = R.string.log_category_timeout,
        title = stringResource(R.string.log_probe_timeout_title, targetName),
        detail = stringResource(R.string.log_probe_timeout_detail, serverIp, probePort),
        badgeBg = StatusOfflinePillBg,
        badgeText = StatusOfflineRed,
        elapsedMs = elapsedMs,
    )

    is ActivityLogEvent.TargetSelected -> LogPresentation(
        categoryRes = R.string.log_category_target,
        title = stringResource(R.string.log_target_selected_title, targetName),
        detail = stringResource(R.string.log_target_mac_detail, macAddress),
        badgeBg = MaterialTheme.colorScheme.surfaceVariant,
        badgeText = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    is ActivityLogEvent.TargetUpdated -> {
        val title = when (action) {
            TargetLogAction.ADDED -> stringResource(R.string.log_target_added_title, targetName)
            TargetLogAction.EDITED -> stringResource(R.string.log_target_edited_title, targetName)
            TargetLogAction.DELETED -> stringResource(R.string.log_target_deleted_title, targetName)
            TargetLogAction.REORDERED -> stringResource(R.string.log_target_reordered_title, targetName)
            TargetLogAction.RESET -> stringResource(R.string.log_target_reset_title)
        }
        LogPresentation(
            categoryRes = R.string.log_category_target,
            title = title,
            detail = stringResource(R.string.log_target_mac_detail, macAddress),
            badgeBg = MaterialTheme.colorScheme.surfaceVariant,
            badgeText = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    ActivityLogEvent.EnteredSleepMode -> LogPresentation(
        categoryRes = R.string.log_category_system,
        title = stringResource(R.string.log_sleep_title),
        detail = stringResource(R.string.log_sleep_detail),
        badgeBg = WarningAmberBg,
        badgeText = WarningAmber,
    )
}

@StringRes
private fun WakeError.toErrorMessageRes(): Int = when (this) {
    WakeError.NO_NETWORK -> R.string.error_no_network
    WakeError.NETWORK_FAILURE -> R.string.error_network_send
    WakeError.PERMISSION_DENIED -> R.string.error_permission_denied
    WakeError.INVALID_TARGET -> R.string.error_invalid_target
    WakeError.UNKNOWN -> R.string.error_unknown
}

private fun formatElapsedDuration(elapsedMs: Long): String {
    if (elapsedMs < 1_000L) {
        return "${elapsedMs}ms"
    }
    val totalSeconds = elapsedMs / 1_000.0
    if (totalSeconds < 60.0) {
        return String.format(Locale.US, "%.1fs", totalSeconds)
    }
    val minutes = elapsedMs / 60_000L
    val remainingSeconds = (elapsedMs % 60_000L) / 1_000.0
    return String.format(Locale.US, "%dm %.1fs", minutes, remainingSeconds)
}
