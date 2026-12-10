package com.smoothmoves.app.feature.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.feature.boxes.UnnamedPreparedBoxDialog
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.ManualCodeEntryDialog
import com.smoothmoves.app.ui.components.ManualCodeEntrySection
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.boxStatusLabelRes
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

@Composable
fun ScanRoute(
    viewModel: ScanViewModel,
    modifier: Modifier = Modifier,
    onOpenBoxSetup: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var hasAskedPermissionInSession by rememberSaveable { mutableStateOf(false) }

    val refreshPermissionState = {
        val resolved = resolveCameraPermissionState(
            context = context,
            hasAskedInSession = hasAskedPermissionInSession,
        )
        viewModel.updatePermissionState(resolved)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAskedPermissionInSession = true
        if (granted) {
            viewModel.updatePermissionState(CameraPermissionState.GRANTED)
        } else {
            val activity = context.findActivity()
            val showRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: true
            viewModel.updatePermissionState(
                if (showRationale) {
                    CameraPermissionState.DENIED
                } else {
                    CameraPermissionState.PERMANENTLY_DENIED
                },
            )
        }
    }

    LaunchedEffect(Unit) {
        refreshPermissionState()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ScanScreen(
        state = state,
        onSelectMode = viewModel::setMode,
        onRequestCameraPermission = {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        },
        onOpenAppSettings = { openAppDetailsSettings(context) },
        onToggleTorch = viewModel::toggleTorch,
        onOpenManualCode = viewModel::openManualCodeDialog,
        onDismissManualCode = viewModel::dismissManualCodeDialog,
        onManualCodeInputChange = viewModel::onManualCodeInputChange,
        onSubmitManualCode = viewModel::submitManualCode,
        onUnnamedNameChange = viewModel::onUnnamedBoxNameChange,
        onDismissUnnamedPrompt = viewModel::dismissUnnamedBoxPrompt,
        onConfirmUnnamedAdvance = viewModel::confirmUnnamedBoxAdvance,
        onOpenFullBoxSetup = {
            val targetId = state.unnamedBoxPromptTarget?.id
            viewModel.dismissUnnamedBoxPrompt()
            if (targetId != null) onOpenBoxSetup(targetId)
        },
        onUndoLastAdvance = viewModel::undoLastScanAdvance,
        onUndoDismissed = viewModel::clearPendingUndo,
        modifier = modifier,
        cameraPreviewSlot = {
            QrCameraPreview(
                isTorchEnabled = state.isTorchEnabled,
                onTorchAvailabilityChanged = viewModel::onTorchAvailabilityChanged,
                onBarcodeRawDetected = viewModel::onBarcodeDetected,
                onCameraBindFailed = viewModel::onCameraHardwareUnavailable,
            )
        },
    )
}

@Composable
fun ScanScreen(
    state: ScanUiState,
    onSelectMode: (ScanMode) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onToggleTorch: () -> Unit,
    onOpenManualCode: () -> Unit,
    onDismissManualCode: () -> Unit,
    onManualCodeInputChange: (String) -> Unit,
    onSubmitManualCode: (String) -> Unit,
    onUnnamedNameChange: (String) -> Unit,
    onDismissUnnamedPrompt: () -> Unit,
    onConfirmUnnamedAdvance: () -> Unit,
    onUndoLastAdvance: () -> Unit,
    onUndoDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFullBoxSetup: (() -> Unit)? = null,
    cameraPreviewSlot: @Composable () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    var lastHapticSeen by remember { mutableIntStateOf(state.hapticEventCount) }

    LaunchedEffect(state.hapticEventCount) {
        if (state.hapticEventCount > lastHapticSeen) {
            lastHapticSeen = state.hapticEventCount
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val undoLabel = stringResource(R.string.action_undo)
    val undoMessage = state.pendingUndo?.let { pending ->
        stringResource(
            R.string.snackbar_status_changed,
            pending.boxDisplayLabel,
            stringResource(boxStatusLabelRes(pending.appliedStatus)),
        )
    }

    LaunchedEffect(state.pendingUndo?.eventId) {
        if (state.pendingUndo != null && undoMessage != null) {
            val res = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndoLastAdvance() else onUndoDismissed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        if (state.permissionState == CameraPermissionState.GRANTED) {
            GrantedScannerLayout(
                state = state,
                onSelectMode = onSelectMode,
                onToggleTorch = onToggleTorch,
                onOpenManualCode = onOpenManualCode,
                onUndoLastAdvance = onUndoLastAdvance,
                cameraPreviewSlot = cameraPreviewSlot,
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            NonCameraScanLayout(
                state = state,
                onSelectMode = onSelectMode,
                onRequestCameraPermission = onRequestCameraPermission,
                onOpenAppSettings = onOpenAppSettings,
                onOpenManualCode = onOpenManualCode,
                onManualCodeInputChange = onManualCodeInputChange,
                onSubmitManualCode = onSubmitManualCode,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    if (state.showManualCodeDialog) {
        ManualCodeEntryDialog(
            codeInput = state.manualCodeInput,
            errorRes = state.manualCodeErrorRes,
            onCodeInputChange = onManualCodeInputChange,
            onSubmitValidCode = onSubmitManualCode,
            onDismiss = onDismissManualCode,
        )
    }

    state.unnamedBoxPromptTarget?.let { target ->
        UnnamedPreparedBoxDialog(
            formattedShortCode = target.formattedShortCode,
            nameInput = state.unnamedBoxNameInput,
            onNameInputChange = onUnnamedNameChange,
            onDismiss = onDismissUnnamedPrompt,
            onConfirm = onConfirmUnnamedAdvance,
            onOpenFullSetup = onOpenFullBoxSetup,
        )
    }
}

@Composable
private fun GrantedScannerLayout(
    state: ScanUiState,
    onSelectMode: (ScanMode) -> Unit,
    onToggleTorch: () -> Unit,
    onOpenManualCode: () -> Unit,
    onUndoLastAdvance: () -> Unit,
    cameraPreviewSlot: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        cameraPreviewSlot()

        Column(
            modifier = Modifier
                .widthIn(max = SmoothMovesSpacing.maxContentWidth)
                .fillMaxSize()
                .align(Alignment.Center)
                .padding(SmoothMovesSpacing.screenGutter),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScanModeToggleRow(
                        selectedMode = state.mode,
                        onSelectMode = onSelectMode,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.isTorchAvailable) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
                        ) {
                            IconButton(
                                onClick = onToggleTorch,
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SmoothMovesTargets.floor,
                                    minHeight = SmoothMovesTargets.floor,
                                ),
                            ) {
                                val torchDesc = if (state.isTorchEnabled) {
                                    stringResource(R.string.scan_torch_on)
                                } else {
                                    stringResource(R.string.scan_torch_off)
                                }
                                Icon(
                                    painter = painterResource(SmoothMovesIcons.Flashlight),
                                    contentDescription = torchDesc,
                                )
                            }
                        }
                    }
                }

                state.feedbackBanner?.let { banner ->
                    ScanResultBannerCard(
                        banner = banner,
                        showInlineUndo = state.pendingUndo != null && banner is ScanFeedbackBanner.Advanced,
                        onUndo = onUndoLastAdvance,
                    )
                }
            }

            PrimaryActionButton(
                labelRes = R.string.action_type_code,
                onClick = onOpenManualCode,
            )
        }
    }
}

@Composable
private fun NonCameraScanLayout(
    state: ScanUiState,
    onSelectMode: (ScanMode) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenManualCode: () -> Unit,
    onManualCodeInputChange: (String) -> Unit,
    onSubmitManualCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CenteredScreenPane(modifier = modifier) {
        ScanModeToggleRow(
            selectedMode = state.mode,
            onSelectMode = onSelectMode,
        )

        SectionCard {
            when (state.permissionState) {
                CameraPermissionState.NOT_ASKED -> {
                    Text(
                        text = stringResource(R.string.scan_perm_rationale_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.scan_perm_rationale_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryActionButton(
                        labelRes = R.string.action_allow_camera,
                        onClick = onRequestCameraPermission,
                    )
                }
                CameraPermissionState.DENIED -> {
                    Text(
                        text = stringResource(R.string.scan_perm_denied_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.scan_perm_denied_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onRequestCameraPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.action_retry))
                    }
                }
                CameraPermissionState.PERMANENTLY_DENIED -> {
                    Text(
                        text = stringResource(R.string.scan_perm_permanent_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.scan_perm_permanent_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.action_open_app_settings))
                    }
                }
                CameraPermissionState.UNAVAILABLE, CameraPermissionState.GRANTED -> {
                    Text(
                        text = stringResource(R.string.scan_camera_unavailable_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.scan_camera_unavailable_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.manual_code_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedButton(
                    onClick = onOpenManualCode,
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                ) {
                    Text(text = stringResource(R.string.action_type_code))
                }
            }
            ManualCodeEntrySection(
                codeInput = state.manualCodeInput,
                errorRes = state.manualCodeErrorRes,
                onCodeInputChange = onManualCodeInputChange,
                onSubmitValidCode = onSubmitManualCode,
            )
        }
    }
}

@Composable
private fun ScanModeToggleRow(
    selectedMode: ScanMode,
    onSelectMode: (ScanMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        ScanMode.entries.forEachIndexed { index, mode ->
            val labelRes = if (mode == ScanMode.LOOK_UP) {
                R.string.scan_mode_lookup
            } else {
                R.string.scan_mode_advance
            }
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = ScanMode.entries.size),
                modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(labelRes)) },
            )
        }
    }
}

@Composable
private fun ScanResultBannerCard(
    banner: ScanFeedbackBanner,
    showInlineUndo: Boolean,
    onUndo: () -> Unit,
) {
    val extended = SmoothMovesThemeTokens.extendedColors
    val (containerColor, contentColor, iconRes, text) = when (banner) {
        is ScanFeedbackBanner.Advanced -> Quad(
            extended.successContainer,
            extended.onSuccessContainer,
            SmoothMovesIcons.CheckCircle,
            stringResource(
                R.string.scan_result_advanced_format,
                banner.boxDisplayLabel,
                stringResource(boxStatusLabelRes(banner.newStatus)),
            ),
        )
        is ScanFeedbackBanner.AlreadyUnpacked -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            SmoothMovesIcons.CheckCircle,
            stringResource(R.string.scan_result_already_unpacked_format, banner.boxDisplayLabel),
        )
        is ScanFeedbackBanner.ErrorMessage -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            SmoothMovesIcons.Error,
            stringResource(banner.messageRes),
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SmoothMovesSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            if (showInlineUndo) {
                Button(
                    onClick = onUndo,
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier1),
                ) {
                    Text(text = stringResource(R.string.action_undo))
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

private fun resolveCameraPermissionState(
    context: Context,
    hasAskedInSession: Boolean,
): CameraPermissionState {
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
        return CameraPermissionState.UNAVAILABLE
    }
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) {
        return CameraPermissionState.GRANTED
    }
    if (!hasAskedInSession) {
        return CameraPermissionState.NOT_ASKED
    }
    val activity = context.findActivity()
    val showRationale = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
    } ?: true
    return if (showRationale) CameraPermissionState.DENIED else CameraPermissionState.PERMANENTLY_DENIED
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
