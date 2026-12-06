package com.example.wakeonlan.ui.wol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.wakeonlan.R
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.ServerProbeStatus
import com.example.wakeonlan.domain.WakeError
import com.example.wakeonlan.domain.WakeStatus
import com.example.wakeonlan.ui.theme.LightGreenPrimary
import com.example.wakeonlan.ui.theme.PowerButtonGlow
import com.example.wakeonlan.ui.theme.PowerButtonGreenEnd
import com.example.wakeonlan.ui.theme.PowerButtonGreenStart
import com.example.wakeonlan.ui.theme.StatusOfflinePillBg
import com.example.wakeonlan.ui.theme.StatusOfflineRed
import com.example.wakeonlan.ui.theme.StatusOnlineGreen
import com.example.wakeonlan.ui.theme.StatusOnlinePillBg
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun WolScreen(viewModel: WolViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editorState = state.editorState

    when {
        editorState != null -> {
            TargetEditorScreen(
                state = editorState,
                canDelete = state.targets.isNotEmpty(),
                onNameChanged = viewModel::onEditorNameChanged,
                onMacChanged = viewModel::onEditorMacChanged,
                onIpChanged = viewModel::onEditorIpChanged,
                onServerIpChanged = viewModel::onEditorServerIpChanged,
                onProbePortChanged = viewModel::onEditorProbePortChanged,
                onTimeoutSecondsChanged = viewModel::onEditorTimeoutSecondsChanged,
                onResetDefaultsClick = viewModel::resetEditorDefaults,
                onSaveClick = viewModel::saveTarget,
                onDeleteClick = viewModel::requestEditorDeleteConfirmation,
                onNavigateBack = viewModel::requestCloseEditor,
                onDismissDiscardDialog = viewModel::dismissDiscardDialog,
                onDiscardChanges = viewModel::discardEditorChanges,
                onDismissDeleteDialog = viewModel::dismissEditorDeleteDialog,
                onConfirmDelete = viewModel::confirmEditorDelete,
            )
        }

        state.isLogsScreenOpen -> {
            LogsScreen(
                logs = state.logs,
                onClearLogs = viewModel::clearLogs,
                onNavigateBack = viewModel::closeLogs,
            )
        }

        else -> {
            WolHomeScreen(
                state = state,
                onSelectTarget = viewModel::selectTarget,
                onMoveTarget = viewModel::moveTarget,
                onFinishReorder = viewModel::finishTargetReorder,
                onEditSelectedClick = { viewModel.openEditTarget() },
                onAddTargetClick = viewModel::openAddTarget,
                onOpenLogsClick = viewModel::openLogs,
                onImmediateDeleteClick = viewModel::deleteTarget,
                onRequestDeleteConfirmation = viewModel::requestDeleteConfirmation,
                onDismissDeleteConfirmation = viewModel::dismissDeleteConfirmation,
                onConfirmDelete = viewModel::confirmDeleteTarget,
                onWakeClick = viewModel::wakeServer,
                onDismissStatus = viewModel::clearStatus,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WolHomeScreen(
    state: WolUiState,
    onSelectTarget: (String) -> Unit,
    onMoveTarget: (Int, Int) -> Unit,
    onFinishReorder: (String?, Boolean) -> Unit,
    onEditSelectedClick: () -> Unit,
    onAddTargetClick: () -> Unit,
    onOpenLogsClick: () -> Unit,
    onImmediateDeleteClick: (String) -> Unit,
    onRequestDeleteConfirmation: (String) -> Unit,
    onDismissDeleteConfirmation: () -> Unit,
    onConfirmDelete: () -> Unit,
    onWakeClick: () -> Unit,
    onDismissStatus: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var isErrorSnackbar by remember { mutableStateOf(value = false) }
    var revealedTargetId by remember { mutableStateOf<String?>(null) }
    var hasPromptedLocalNetwork by remember { mutableStateOf(false) }
    var pendingWakeAfterPermission by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val settingsLabel = stringResource(R.string.action_settings)

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        if (pendingWakeAfterPermission) {
            pendingWakeAfterPermission = false
            onWakeClick()
        }
    }

    val handleWakeClick = {
        val needsLocalNetworkPermission =
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) &&
                (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_LOCAL_NETWORK,
                ) != PackageManager.PERMISSION_GRANTED)

        if (needsLocalNetworkPermission && !hasPromptedLocalNetwork) {
            hasPromptedLocalNetwork = true
            pendingWakeAfterPermission = true
            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            onWakeClick()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    state.pendingDeleteTarget?.let { targetToDelete ->
        DeleteTargetConfirmDialog(
            targetName = targetToDelete.target.name,
            onCancel = onDismissDeleteConfirmation,
            onConfirm = onConfirmDelete,
        )
    }

    val acknowledgementMessage = when (val status = state.status) {
        WakeStatus.Idle, WakeStatus.Sending -> null
        is WakeStatus.Success -> if (status.targetName.isNotBlank()) {
            stringResource(
                R.string.status_sent_named_format,
                status.targetName,
                status.macAddress,
                status.formattedTime,
            )
        } else {
            stringResource(
                R.string.status_sent_format,
                status.macAddress,
                status.formattedTime,
            )
        }
        is WakeStatus.ServerOnline -> if (status.targetName.isNotBlank()) {
            stringResource(
                R.string.status_server_online_named_format,
                status.targetName,
                status.serverIp,
                status.port,
            )
        } else {
            stringResource(
                R.string.status_server_online_format,
                status.serverIp,
                status.port,
            )
        }
        is WakeStatus.Error -> stringResource(status.error.toMessageRes())
    }

    LaunchedEffect(state.status, acknowledgementMessage) {
        val message = acknowledgementMessage ?: return@LaunchedEffect
        val statusSnapshot = state.status
        isErrorSnackbar = statusSnapshot is WakeStatus.Error
        val needsSettingsAction =
            (statusSnapshot as? WakeStatus.Error)?.error == WakeError.PERMISSION_DENIED

        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (needsSettingsAction) settingsLabel else null,
            withDismissAction = true,
            duration = SnackbarDuration.Indefinite,
        )
        when (result) {
            SnackbarResult.ActionPerformed -> {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                onDismissStatus()
            }
            SnackbarResult.Dismissed -> onDismissStatus()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )

                NavigationDrawerItem(
                    icon = {
                        LogsGlyph(
                            tint = if (state.isLogsScreenOpen) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            description = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.action_logs),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    selected = state.isLogsScreenOpen,
                    onClick = {
                        coroutineScope.launch { drawerState.close() }
                        onOpenLogsClick()
                    },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedContainerColor = Color.Transparent,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.screen_title)) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { coroutineScope.launch { drawerState.open() } },
                        ) {
                            MenuGlyph(
                                tint = MaterialTheme.colorScheme.onSurface,
                                description = stringResource(R.string.cd_menu),
                            )
                        }
                    },
                    actions = {
                        if (state.selectedTarget != null) {
                            IconButton(onClick = onEditSelectedClick) {
                                EditGlyph(
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    description = stringResource(R.string.cd_edit_target),
                                )
                            }
                        }
                        IconButton(onClick = onAddTargetClick) {
                            AddGlyph(
                                tint = MaterialTheme.colorScheme.onSurface,
                                description = stringResource(R.string.cd_add_target),
                            )
                        }
                    },
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.imePadding(),
                ) { data ->
                    val containerColor = if (isErrorSnackbar) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val contentColor = if (isErrorSnackbar) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Snackbar(
                        snackbarData = data,
                        containerColor = containerColor,
                        contentColor = contentColor,
                        actionContentColor = contentColor,
                        dismissActionContentColor = contentColor,
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (state.targets.isEmpty()) {
                        EmptyTargetsCard(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                                .fillMaxWidth(),
                        )
                    } else {
                        val listState = rememberLazyListState()
                        val density = LocalDensity.current
                        val haptic = LocalHapticFeedback.current
                        var firstCardHeightPx by remember { mutableIntStateOf(0) }
                        var draggingTargetId by remember { mutableStateOf<String?>(null) }
                        var draggingOffsetY by remember { mutableFloatStateOf(0f) }
                        var didReorderDuringDrag by remember { mutableStateOf(false) }

                        val latestTargets by rememberUpdatedState(state.targets)
                        val latestOnMoveTarget by rememberUpdatedState(onMoveTarget)
                        val latestOnFinishReorder by rememberUpdatedState(onFinishReorder)

                        val isOverflowContainer = state.targets.size > 2
                        val cardHeightDp = if (firstCardHeightPx > 0) {
                            with(density) { firstCardHeightPx.toDp() }
                        } else {
                            132.dp
                        }
                        val listTopPadding = 20.dp
                        val itemSpacing = 12.dp
                        val overflowMaxHeight =
                            listTopPadding + (cardHeightDp * 2.5f) + (itemSpacing * 2)
                        val selectedId = state.selectedTarget?.id
                        val topTargetId = state.targets.firstOrNull()?.id

                        LaunchedEffect(topTargetId, state.targets.size, selectedId, draggingTargetId) {
                            if (draggingTargetId != null) return@LaunchedEffect
                            val selectedIndex = state.targets.indexOfFirst { it.id == selectedId }
                            if (selectedIndex >= 0) {
                                val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
                                if ((selectedIndex == 0) &&
                                    ((listState.firstVisibleItemIndex > 0) ||
                                        (listState.firstVisibleItemScrollOffset > 0))
                                ) {
                                    listState.animateScrollToItem(0)
                                } else if (visibleIndices.isNotEmpty() && selectedIndex !in visibleIndices) {
                                    listState.animateScrollToItem(selectedIndex)
                                }
                            }
                        }

                        LaunchedEffect(draggingTargetId) {
                            val activeId = draggingTargetId ?: return@LaunchedEffect
                            val edgeZonePx = with(density) { 48.dp.toPx() }
                            while (draggingTargetId == activeId) {
                                val info = listState.layoutInfo
                                val currentItem = info.visibleItemsInfo.firstOrNull { it.key == activeId }
                                if (currentItem != null) {
                                    val draggedTop = currentItem.offset + draggingOffsetY
                                    val draggedBottom = draggedTop + currentItem.size
                                    val scrollStep = when {
                                        (draggedBottom > info.viewportEndOffset - edgeZonePx) &&
                                            listState.canScrollForward -> 14f
                                        (draggedTop < info.viewportStartOffset + edgeZonePx) &&
                                            listState.canScrollBackward -> -14f
                                        else -> 0f
                                    }
                                    if (scrollStep != 0f) {
                                        val consumed = listState.scrollBy(scrollStep)
                                        if (consumed != 0f) {
                                            val updatedItem = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == activeId }
                                            if (updatedItem != null) {
                                                draggingOffsetY += (currentItem.offset - updatedItem.offset)
                                                val swapDelta = trySwapDraggedItem(
                                                    targetId = activeId,
                                                    draggingOffsetY = draggingOffsetY,
                                                    listState = listState,
                                                    targets = latestTargets,
                                                    onMoveTarget = latestOnMoveTarget,
                                                )
                                                if (swapDelta != null) {
                                                    draggingOffsetY -= swapDelta
                                                    didReorderDuringDrag = true
                                                }
                                            }
                                        }
                                    }
                                }
                                withFrameNanos { }
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isOverflowContainer) {
                                            Modifier.heightIn(max = overflowMaxHeight)
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = listTopPadding,
                                    end = 16.dp,
                                    bottom = 8.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                            ) {
                                itemsIndexed(
                                    items = state.targets,
                                    key = { _, target -> target.id },
                                ) { index, savedTarget ->
                                    val isSelected = savedTarget.id == selectedId
                                    val isDragging = draggingTargetId == savedTarget.id
                                    Box(
                                        modifier = Modifier
                                            .zIndex(if (isDragging) 1f else 0f)
                                            .animateItem(
                                                placementSpec = if (isDragging) {
                                                    null
                                                } else {
                                                    spring(stiffness = Spring.StiffnessMediumLow)
                                                },
                                            )
                                            .pointerInput(savedTarget.id) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        if (latestTargets.size > 1) {
                                                            haptic.performHapticFeedback(
                                                                HapticFeedbackType.LongPress,
                                                            )
                                                            revealedTargetId = null
                                                            draggingTargetId = savedTarget.id
                                                            draggingOffsetY = 0f
                                                            didReorderDuringDrag = false
                                                        }
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        if (draggingTargetId != savedTarget.id) {
                                                            return@detectDragGesturesAfterLongPress
                                                        }
                                                        change.consume()
                                                        draggingOffsetY += dragAmount.y
                                                        val swapDelta = trySwapDraggedItem(
                                                            targetId = savedTarget.id,
                                                            draggingOffsetY = draggingOffsetY,
                                                            listState = listState,
                                                            targets = latestTargets,
                                                            onMoveTarget = latestOnMoveTarget,
                                                        )
                                                        if (swapDelta != null) {
                                                            draggingOffsetY -= swapDelta
                                                            didReorderDuringDrag = true
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        if (draggingTargetId == savedTarget.id) {
                                                            val reordered = didReorderDuringDrag
                                                            draggingTargetId = null
                                                            draggingOffsetY = 0f
                                                            didReorderDuringDrag = false
                                                            if (reordered) {
                                                                latestOnFinishReorder(savedTarget.id, true)
                                                            }
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        if (draggingTargetId == savedTarget.id) {
                                                            val reordered = didReorderDuringDrag
                                                            draggingTargetId = null
                                                            draggingOffsetY = 0f
                                                            didReorderDuringDrag = false
                                                            if (reordered) {
                                                                latestOnFinishReorder(savedTarget.id, true)
                                                            }
                                                        }
                                                    },
                                                )
                                            },
                                    ) {
                                        SwipeableTargetCard(
                                            savedTarget = savedTarget,
                                            isSelected = isSelected,
                                            probeStatus = state.probeStatusFor(savedTarget.id),
                                            isRevealed = revealedTargetId == savedTarget.id,
                                            isPendingDelete = state.pendingDeleteTargetId == savedTarget.id,
                                            isDragging = isDragging,
                                            onRevealChanged = { revealed ->
                                                revealedTargetId = if (revealed) {
                                                    savedTarget.id
                                                } else if (revealedTargetId == savedTarget.id) {
                                                    null
                                                } else {
                                                    revealedTargetId
                                                }
                                            },
                                            onSelectClick = { onSelectTarget(savedTarget.id) },
                                            onImmediateDeleteClick = { onImmediateDeleteClick(savedTarget.id) },
                                            onRequestDeleteConfirmation = {
                                                onRequestDeleteConfirmation(savedTarget.id)
                                            },
                                            modifier = Modifier
                                                .graphicsLayer {
                                                    if (isDragging) {
                                                        translationY = draggingOffsetY
                                                        scaleX = 1.02f
                                                        scaleY = 1.02f
                                                        shadowElevation = 12.dp.toPx()
                                                    }
                                                }
                                                .then(
                                                    if (index == 0) {
                                                        Modifier.onSizeChanged { firstCardHeightPx = it.height }
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }

                            if (isOverflowContainer && listState.canScrollForward) {
                                val fadeColor = MaterialTheme.colorScheme.background
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    fadeColor.copy(alpha = 0.72f),
                                                    fadeColor,
                                                ),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                }

                PowerControlSection(
                    enabled = state.selectedTarget != null,
                    isSending = state.status is WakeStatus.Sending,
                    onClick = handleWakeClick,
                )
            }
        }
    }
}

private fun trySwapDraggedItem(
    targetId: String,
    draggingOffsetY: Float,
    listState: LazyListState,
    targets: List<SavedTarget>,
    onMoveTarget: (Int, Int) -> Unit,
): Float? {
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val currentItem = visibleItems.firstOrNull { it.key == targetId } ?: return null
    val expectedModelIndex = targets.indexOfFirst { it.id == targetId }
    if ((expectedModelIndex < 0) || (currentItem.index != expectedModelIndex)) {
        return null
    }

    val currentTop = currentItem.offset + draggingOffsetY
    val currentCenter = currentTop + (currentItem.size / 2f)

    val nextItem = visibleItems.firstOrNull { it.index == currentItem.index + 1 }
    if ((nextItem != null) && (currentCenter > nextItem.offset + (nextItem.size / 2f))) {
        val layoutDelta =
            ((nextItem.offset + nextItem.size) - (currentItem.offset + currentItem.size)).toFloat()
        onMoveTarget(currentItem.index, nextItem.index)
        return layoutDelta
    }

    val prevItem = visibleItems.firstOrNull { it.index == currentItem.index - 1 }
    if ((prevItem != null) && (currentCenter < prevItem.offset + (prevItem.size / 2f))) {
        val layoutDelta = (prevItem.offset - currentItem.offset).toFloat()
        onMoveTarget(currentItem.index, prevItem.index)
        return layoutDelta
    }

    return null
}

@Composable
private fun SwipeableTargetCard(
    savedTarget: SavedTarget,
    isSelected: Boolean,
    probeStatus: ServerProbeStatus,
    isRevealed: Boolean,
    isPendingDelete: Boolean,
    isDragging: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onSelectClick: () -> Unit,
    onImmediateDeleteClick: () -> Unit,
    onRequestDeleteConfirmation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val revealWidth = 84.dp
    val revealWidthPx = with(density) { revealWidth.toPx() }
    val fastFlingVelocityPx = with(density) { 1200.dp.toPx() }
    val snapVelocityThresholdPx = with(density) { 350.dp.toPx() }

    var cardWidthPx by remember { mutableFloatStateOf(0f) }
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val deleteDescription = stringResource(R.string.cd_delete_target)

    LaunchedEffect(isRevealed, isPendingDelete) {
        if (!isRevealed && !isPendingDelete && (offsetX.value != 0f)) {
            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx = it.width.toFloat() }
            .clip(RoundedCornerShape(22.dp)),
    ) {
        if (offsetX.value < -0.5f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(StatusOfflineRed),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    modifier = Modifier
                        .width(revealWidth)
                        .fillMaxHeight()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = deleteDescription,
                            onClick = {
                                onRevealChanged(false)
                                onImmediateDeleteClick()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    DeleteGlyph(
                        tint = Color.White,
                        description = deleteDescription,
                    )
                }
            }
        }

        ServerTargetCard(
            savedTarget = savedTarget,
            isSelected = isSelected,
            probeStatus = probeStatus,
            isDragging = isDragging,
            onSelectClick = onSelectClick,
            onCardClick = {
                if (offsetX.value < -1f) {
                    onRevealChanged(false)
                } else {
                    onSelectClick()
                }
            },
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    enabled = !isDragging,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val minOffset = if (cardWidthPx > 0f) -cardWidthPx else -revealWidthPx * 3f
                        val next = (offsetX.value + delta).coerceIn(minOffset, 0f)
                        scope.launch { offsetX.snapTo(next) }
                    },
                    onDragStopped = { velocity ->
                        val confirmDistancePx = max(revealWidthPx * 2.1f, cardWidthPx * 0.45f)
                        val isDeepOrFastSwipe =
                            (offsetX.value <= -confirmDistancePx) ||
                                ((velocity <= -fastFlingVelocityPx) && (offsetX.value < -revealWidthPx * 0.25f))

                        scope.launch {
                            if (isDeepOrFastSwipe) {
                                onRevealChanged(false)
                                onRequestDeleteConfirmation()
                                offsetX.animateTo(
                                    -revealWidthPx,
                                    spring(stiffness = Spring.StiffnessMediumLow),
                                )
                            } else {
                                val shouldReveal =
                                    (offsetX.value <= -revealWidthPx * 0.45f) ||
                                        ((velocity <= -snapVelocityThresholdPx) && (offsetX.value < 0f))
                                val target = if (shouldReveal) -revealWidthPx else 0f
                                onRevealChanged(shouldReveal)
                                offsetX.animateTo(
                                    target,
                                    spring(stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        }
                    },
                ),
        )
    }
}

@Composable
private fun EmptyTargetsCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.empty_targets_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.empty_targets_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ServerTargetCard(
    savedTarget: SavedTarget,
    isSelected: Boolean,
    probeStatus: ServerProbeStatus,
    isDragging: Boolean,
    onSelectClick: () -> Unit,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = when {
        isDragging -> LightGreenPrimary
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (isDragging || isSelected) 1.5.dp else 1.dp
    val selectDescription = stringResource(R.string.cd_select_target)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { selected = isSelected }
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = !isDragging, onClick = onCardClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = onSelectClick,
                    modifier = Modifier
                        .size(22.dp)
                        .semantics { contentDescription = selectDescription },
                )

                ServerDeviceGlyph(
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    description = stringResource(R.string.cd_server_icon),
                )

                Text(
                    text = savedTarget.target.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                ServerStatusPill(probeStatus = probeStatus)
            }

            Column(
                modifier = Modifier.padding(start = 72.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.card_mac_format, savedTarget.target.macAddress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.card_ip_format, savedTarget.target.broadcastIp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CardProbeSubtitle(probeStatus = probeStatus)
            }
        }
    }
}

@Composable
private fun ServerStatusPill(probeStatus: ServerProbeStatus) {
    val pillBackground = when (probeStatus) {
        ServerProbeStatus.Idle -> MaterialTheme.colorScheme.surfaceVariant
        is ServerProbeStatus.Probing -> MaterialTheme.colorScheme.primaryContainer
        is ServerProbeStatus.Online -> StatusOnlinePillBg
        is ServerProbeStatus.TimedOut -> StatusOfflinePillBg
    }
    val textColor = when (probeStatus) {
        ServerProbeStatus.Idle -> MaterialTheme.colorScheme.onSurfaceVariant
        is ServerProbeStatus.Probing -> MaterialTheme.colorScheme.onPrimaryContainer
        is ServerProbeStatus.Online -> StatusOnlineGreen
        is ServerProbeStatus.TimedOut -> StatusOfflineRed
    }
    val labelRes = when (probeStatus) {
        ServerProbeStatus.Idle -> R.string.pill_status_idle
        is ServerProbeStatus.Probing -> R.string.pill_status_checking
        is ServerProbeStatus.Online -> R.string.pill_status_online
        is ServerProbeStatus.TimedOut -> R.string.pill_status_offline
    }
    val dotColor = MaterialTheme.colorScheme.outline

    Surface(
        shape = CircleShape,
        color = pillBackground,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (probeStatus) {
                ServerProbeStatus.Idle -> {
                    Spacer(
                        modifier = Modifier
                            .size(8.dp)
                            .drawBehind { drawCircle(color = dotColor) },
                    )
                }
                is ServerProbeStatus.Probing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = LightGreenPrimary,
                    )
                }
                is ServerProbeStatus.Online -> {
                    Spacer(
                        modifier = Modifier
                            .size(8.dp)
                            .drawBehind { drawCircle(color = StatusOnlineGreen) },
                    )
                }
                is ServerProbeStatus.TimedOut -> {
                    Spacer(
                        modifier = Modifier
                            .size(10.dp)
                            .drawBehind {
                                val stroke = 1.8.dp.toPx()
                                val w = size.width
                                val h = size.height
                                drawLine(
                                    color = StatusOfflineRed,
                                    start = Offset(w * 0.15f, h * 0.15f),
                                    end = Offset(w * 0.85f, h * 0.85f),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = StatusOfflineRed,
                                    start = Offset(w * 0.85f, h * 0.15f),
                                    end = Offset(w * 0.15f, h * 0.85f),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round,
                                )
                            },
                    )
                }
            }

            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
            )
        }
    }
}

@Composable
private fun CardProbeSubtitle(probeStatus: ServerProbeStatus) {
    if (probeStatus !is ServerProbeStatus.TimedOut) return

    Text(
        text = stringResource(R.string.probe_status_timeout),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = StatusOfflineRed,
    )
}

@Composable
private fun PowerControlSection(
    enabled: Boolean,
    isSending: Boolean,
    onClick: () -> Unit,
) {
    val wakeDescription = stringResource(R.string.action_wake_server)
    val sendingDescription = stringResource(R.string.action_sending_packet)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 50.dp)
            .alpha(if (enabled) 1f else 0.42f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(184.dp)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                PowerButtonGlow.copy(alpha = 0.48f),
                                PowerButtonGlow.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            radius = size.minDimension / 2f,
                        ),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                PowerButtonGreenStart,
                                PowerButtonGreenEnd,
                            ),
                        ),
                    )
                    .border(
                        width = 1.5.dp,
                        color = LightGreenPrimary.copy(alpha = 0.85f),
                        shape = CircleShape,
                    )
                    .clickable(
                        enabled = enabled && !isSending,
                        role = Role.Button,
                        onClickLabel = wakeDescription,
                        onClick = onClick,
                    )
                    .semantics {
                        contentDescription = if (isSending) sendingDescription else wakeDescription
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(44.dp),
                        strokeWidth = 3.5.dp,
                        color = Color.White,
                    )
                } else {
                    PowerSymbolGlyph(tint = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.action_wake_server),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = LightGreenPrimary,
        )
    }
}

@StringRes
private fun WakeError.toMessageRes(): Int = when (this) {
    WakeError.NO_NETWORK -> R.string.error_no_network
    WakeError.NETWORK_FAILURE -> R.string.error_network_send
    WakeError.PERMISSION_DENIED -> R.string.error_permission_denied
    WakeError.INVALID_TARGET -> R.string.error_invalid_target
    WakeError.UNKNOWN -> R.string.error_unknown
}
