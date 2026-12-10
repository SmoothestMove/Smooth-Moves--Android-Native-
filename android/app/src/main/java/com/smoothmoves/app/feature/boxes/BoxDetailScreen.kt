package com.smoothmoves.app.feature.boxes

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.StatusRules
import com.smoothmoves.app.ui.components.BoxContentsImagePreview
import com.smoothmoves.app.ui.components.BoxExteriorIconBadge
import com.smoothmoves.app.ui.components.BoxPhotoCodec
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.PersonPicker
import com.smoothmoves.app.ui.components.QrCodeImage
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.components.SpacePicker
import com.smoothmoves.app.ui.components.StatusChip
import com.smoothmoves.app.ui.components.boxStatusLabelRes
import com.smoothmoves.app.ui.components.personDisplayName
import com.smoothmoves.app.ui.components.spaceDisplayName
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

private enum class PhotoCaptureSlot {
    EXTERIOR_ICON,
    CONTENTS,
}

@Composable
fun BoxDetailRoute(
    viewModel: BoxDetailViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingCameraSlot by remember { mutableStateOf<PhotoCaptureSlot?>(null) }

    val takeIconLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.saveBoxExteriorIcon(BoxPhotoCodec.encodeExteriorIconBase64(bitmap))
        }
    }

    val takeContentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.saveBoxContentsPhoto(BoxPhotoCodec.encodeContentsPhotoBase64(bitmap))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val slot = pendingCameraSlot
        pendingCameraSlot = null
        if (granted && slot != null) {
            when (slot) {
                PhotoCaptureSlot.EXTERIOR_ICON -> takeIconLauncher.launch(null)
                PhotoCaptureSlot.CONTENTS -> takeContentsLauncher.launch(null)
            }
        }
    }

    val pickIconLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            BoxPhotoCodec.loadBitmapFromUri(context, uri)?.let { bmp ->
                viewModel.saveBoxExteriorIcon(BoxPhotoCodec.encodeExteriorIconBase64(bmp))
            }
        }
    }

    val pickContentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            BoxPhotoCodec.loadBitmapFromUri(context, uri)?.let { bmp ->
                viewModel.saveBoxContentsPhoto(BoxPhotoCodec.encodeContentsPhotoBase64(bmp))
            }
        }
    }

    val launchCameraForSlot: (PhotoCaptureSlot) -> Unit = { slot ->
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            when (slot) {
                PhotoCaptureSlot.EXTERIOR_ICON -> takeIconLauncher.launch(null)
                PhotoCaptureSlot.CONTENTS -> takeContentsLauncher.launch(null)
            }
        } else {
            pendingCameraSlot = slot
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BoxDetailScreen(
        state = state,
        onNameChange = viewModel::onNameChange,
        onNotesChange = viewModel::onNotesChange,
        onStagingLocationChange = viewModel::onStagingLocationChange,
        onDestinationLocationChange = viewModel::onDestinationLocationChange,
        onSaveDetails = viewModel::saveNameAndNotes,
        onSaveFirstScanAndPack = viewModel::saveFirstScanAndPack,
        onTakeExteriorIcon = { launchCameraForSlot(PhotoCaptureSlot.EXTERIOR_ICON) },
        onPickExteriorIcon = {
            pickIconLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRemoveExteriorIcon = viewModel::removeBoxExteriorIcon,
        onTakeContentsImage = { launchCameraForSlot(PhotoCaptureSlot.CONTENTS) },
        onPickContentsImage = {
            pickContentsLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRemoveContentsImage = viewModel::removeBoxContentsPhoto,
        onSelectPerson = viewModel::selectPerson,
        onSelectSpace = viewModel::selectSpace,
        onCreatePersonInline = viewModel::createPersonInline,
        onCreateSpaceInline = viewModel::createSpaceInline,
        onNewItemInputChange = viewModel::onNewItemInputChange,
        onAddItem = viewModel::addItem,
        onRemoveItemAt = viewModel::removeItemAt,
        onRequestStatusChange = viewModel::requestStatusChange,
        onDismissStatusJump = viewModel::dismissStatusJumpConfirmation,
        onConfirmStatusJump = viewModel::confirmStatusJump,
        onAdvanceNameInputChange = viewModel::onAdvanceNameInputChange,
        onDismissAdvanceNamePrompt = viewModel::dismissAdvanceNamePrompt,
        onConfirmAdvanceWithName = viewModel::confirmAdvanceWithName,
        onRequestReplaceDuplicate = viewModel::requestReplaceDuplicateCode,
        onDismissReplaceDuplicate = viewModel::dismissReplaceDuplicateCode,
        onConfirmReplaceDuplicate = viewModel::confirmReplaceDuplicateCode,
        onDeleteBox = viewModel::deleteBox,
        onUndo = viewModel::undoPendingAction,
        onUndoDismissed = viewModel::clearPendingUndo,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxDetailScreen(
    state: BoxDetailUiState,
    onNameChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSaveDetails: () -> Unit,
    onSelectPerson: (String?) -> Unit,
    onSelectSpace: (String?) -> Unit,
    onCreatePersonInline: (String, String, ColorKey, Boolean) -> String,
    onCreateSpaceInline: (String, SpaceKind, ColorKey, String) -> String,
    onNewItemInputChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onRemoveItemAt: (Int) -> Unit,
    onRequestStatusChange: (BoxStatus) -> Unit,
    onDismissStatusJump: () -> Unit,
    onConfirmStatusJump: () -> Unit,
    onAdvanceNameInputChange: (String) -> Unit,
    onDismissAdvanceNamePrompt: () -> Unit,
    onConfirmAdvanceWithName: () -> Unit,
    onRequestReplaceDuplicate: () -> Unit,
    onDismissReplaceDuplicate: () -> Unit,
    onConfirmReplaceDuplicate: () -> Unit,
    onDeleteBox: () -> Unit,
    onUndo: () -> Unit,
    onUndoDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    onStagingLocationChange: (String) -> Unit = {},
    onDestinationLocationChange: (String) -> Unit = {},
    onSaveFirstScanAndPack: () -> Unit = {},
    onTakeExteriorIcon: () -> Unit = {},
    onPickExteriorIcon: () -> Unit = {},
    onRemoveExteriorIcon: () -> Unit = {},
    onTakeContentsImage: () -> Unit = {},
    onPickContentsImage: () -> Unit = {},
    onRemoveContentsImage: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val extended = SmoothMovesThemeTokens.extendedColors
    val undoLabel = stringResource(R.string.action_undo)

    val undoMessage = when (val pending = state.pendingUndo) {
        is BoxesUndoAction.StatusAdvanced -> stringResource(
            R.string.snackbar_status_changed,
            pending.boxDisplayLabel,
            stringResource(boxStatusLabelRes(pending.appliedStatus)),
        )
        is BoxesUndoAction.BoxDeleted -> stringResource(
            R.string.snackbar_box_deleted,
            pending.boxDisplayLabel,
        )
        null -> null
    }

    LaunchedEffect(state.pendingUndo?.eventId) {
        if (state.pendingUndo != null && undoMessage != null) {
            val res = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndo() else onUndoDismissed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        val box = state.box
        if (box == null) {
            CenteredScreenPane(modifier = Modifier.padding(innerPadding)) {
                EmptyStateSection(
                    titleRes = R.string.title_box_details,
                    bodyRes = R.string.box_details_not_found,
                )
            }
        } else {
            val nextStatus = StatusRules.nextStep(box.status)

            CenteredScreenPane(modifier = Modifier.padding(innerPadding)) {
                if (state.isFirstScanSetup) {
                    SemanticBanner(
                        iconRes = SmoothMovesIcons.QrScanner,
                        messageRes = R.string.box_first_scan_banner,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                if (state.isDuplicateShortCode) {
                    SemanticBanner(
                        iconRes = SmoothMovesIcons.Warning,
                        messageRes = R.string.box_duplicate_code_banner,
                        containerColor = extended.warningContainer,
                        contentColor = extended.onWarningContainer,
                    )
                    OutlinedButton(
                        onClick = onRequestReplaceDuplicate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.action_replace_duplicate_label))
                    }
                }

                QrAndStatusCard(
                    box = box,
                    context = context,
                    onRequestStatusChange = onRequestStatusChange,
                )

                nextStatus?.let { next ->
                    Button(
                        onClick = { onRequestStatusChange(next) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier1),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.action_advance_to_format,
                                stringResource(boxStatusLabelRes(next)),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (state.isHelper) {
                    HelperReadOnlyBoxCard(
                        box = box,
                        state = state,
                    )

                    if (box.items.isNotEmpty()) {
                        SectionCard {
                            Text(
                                text = stringResource(R.string.box_items_heading),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            box.items.forEach { itemText ->
                                Text(
                                    text = itemText,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }

                    BoxHistoryCard(state = state)
                } else {
                    BoxImagesCard(
                        box = box,
                        contentsPhotoBase64 = state.contentsPhotoBase64,
                        onTakeExteriorIcon = onTakeExteriorIcon,
                        onPickExteriorIcon = onPickExteriorIcon,
                        onRemoveExteriorIcon = onRemoveExteriorIcon,
                        onTakeContentsImage = onTakeContentsImage,
                        onPickContentsImage = onPickContentsImage,
                        onRemoveContentsImage = onRemoveContentsImage,
                    )

                    SectionCard {
                        OutlinedTextField(
                            value = state.editedName,
                            onValueChange = onNameChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = SmoothMovesTargets.tier2),
                            label = { Text(text = stringResource(R.string.box_field_name)) },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = state.editedStagingLocation,
                            onValueChange = onStagingLocationChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = SmoothMovesTargets.tier2),
                            label = { Text(text = stringResource(R.string.box_field_staging_location)) },
                            supportingText = {
                                Text(text = stringResource(R.string.box_staging_location_helper))
                            },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = state.editedDestinationLocation,
                            onValueChange = onDestinationLocationChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = SmoothMovesTargets.tier2),
                            label = { Text(text = stringResource(R.string.box_field_destination_location)) },
                            supportingText = {
                                Text(text = stringResource(R.string.box_destination_location_helper))
                            },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = state.editedNotes,
                            onValueChange = onNotesChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(text = stringResource(R.string.box_field_notes)) },
                        )

                        if (state.isFirstScanSetup) {
                            Button(
                                onClick = onSaveFirstScanAndPack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = SmoothMovesTargets.tier1),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(
                                    text = stringResource(R.string.action_save_and_pack),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }

                        Button(
                            onClick = onSaveDetails,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = SmoothMovesTargets.tier2),
                        ) {
                            Text(text = stringResource(R.string.box_save_details))
                        }

                        PersonPicker(
                            people = state.people,
                            selectedPersonId = box.personId,
                            onSelectPersonId = onSelectPerson,
                            onCreatePersonInline = onCreatePersonInline,
                        )

                        SpacePicker(
                            spaces = state.spaces,
                            selectedSpaceId = box.destinationSpaceId,
                            onSelectSpaceId = onSelectSpace,
                            onCreateSpaceInline = onCreateSpaceInline,
                        )
                    }

                    BoxItemsCard(
                        items = box.items,
                        newItemInput = state.newItemInput,
                        onNewItemInputChange = onNewItemInputChange,
                        onAddItem = onAddItem,
                        onRemoveItemAt = onRemoveItemAt,
                    )

                    BoxHistoryCard(state = state)

                    Button(
                        onClick = onDeleteBox,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.action_delete_box))
                    }
                }
            }
        }
    }

    BoxDetailDialogs(
        state = state,
        onDismissStatusJump = onDismissStatusJump,
        onConfirmStatusJump = onConfirmStatusJump,
        onAdvanceNameInputChange = onAdvanceNameInputChange,
        onDismissAdvanceNamePrompt = onDismissAdvanceNamePrompt,
        onConfirmAdvanceWithName = onConfirmAdvanceWithName,
        onDismissReplaceDuplicate = onDismissReplaceDuplicate,
        onConfirmReplaceDuplicate = onConfirmReplaceDuplicate,
    )
}

@Composable
private fun HelperReadOnlyBoxCard(
    box: Box,
    state: BoxDetailUiState,
) {
    SectionCard {
        val displayTitle = box.name.ifBlank {
            stringResource(R.string.box_unnamed_label, box.formattedShortCode)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!box.boxIconBase64.isNullOrBlank()) {
                BoxExteriorIconBadge(
                    base64 = box.boxIconBase64,
                    boxLabel = displayTitle,
                )
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (box.stagingLocation.isNotBlank()) {
            Text(
                text = stringResource(R.string.box_staging_summary_format, box.stagingLocation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (box.destinationLocation.isNotBlank()) {
            Text(
                text = stringResource(R.string.box_destination_summary_format, box.destinationLocation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (box.notes.isNotBlank()) {
            Text(
                text = box.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!state.contentsPhotoBase64.isNullOrBlank()) {
            BoxContentsImagePreview(
                base64 = state.contentsPhotoBase64,
                boxLabel = displayTitle,
            )
        }
        val assignedPerson = box.personId?.let { id -> state.people.firstOrNull { it.id == id } }
        val destinationSpace = box.destinationSpaceId?.let { id -> state.spaces.firstOrNull { it.id == id } }
        assignedPerson?.let { p ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonColorAvatar(initials = p.initials, colorKey = p.color)
                Text(text = personDisplayName(p), style = MaterialTheme.typography.bodyLarge)
            }
        }
        destinationSpace?.let { s ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpaceColorBadge(
                    iconRes = SmoothMovesIcons.forSpaceIcon(s.icon),
                    colorKey = s.color,
                )
                Text(text = spaceDisplayName(s), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun BoxImagesCard(
    box: Box,
    contentsPhotoBase64: String?,
    onTakeExteriorIcon: () -> Unit,
    onPickExteriorIcon: () -> Unit,
    onRemoveExteriorIcon: () -> Unit,
    onTakeContentsImage: () -> Unit,
    onPickContentsImage: () -> Unit,
    onRemoveContentsImage: () -> Unit,
) {
    val boxLabel = box.name.ifBlank { box.formattedShortCode }

    SectionCard {
        Text(
            text = stringResource(R.string.box_images_heading),
            style = MaterialTheme.typography.titleLarge,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxExteriorIconBadge(
                base64 = box.boxIconBase64,
                boxLabel = boxLabel,
                size = SmoothMovesTargets.boxDetailIconSize,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.box_icon_label),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.box_icon_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Button(
                onClick = onTakeExteriorIcon,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.floor),
            ) {
                Icon(
                    painter = painterResource(SmoothMovesIcons.Camera),
                    contentDescription = null,
                    modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
                )
                Text(
                    text = stringResource(R.string.action_take_box_icon),
                    modifier = Modifier.padding(start = SmoothMovesSpacing.xs),
                )
            }
            OutlinedButton(
                onClick = onPickExteriorIcon,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.floor),
            ) {
                Text(text = stringResource(R.string.action_pick_box_icon))
            }
        }

        if (!box.boxIconBase64.isNullOrBlank()) {
            TextButton(
                onClick = onRemoveExteriorIcon,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_remove_box_icon))
            }
        }

        Text(
            text = stringResource(R.string.box_contents_image_label),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.box_contents_image_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!contentsPhotoBase64.isNullOrBlank()) {
            BoxContentsImagePreview(
                base64 = contentsPhotoBase64,
                boxLabel = boxLabel,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Button(
                onClick = onTakeContentsImage,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.floor),
            ) {
                Icon(
                    painter = painterResource(SmoothMovesIcons.Camera),
                    contentDescription = null,
                    modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
                )
                Text(
                    text = stringResource(R.string.action_take_contents_image),
                    modifier = Modifier.padding(start = SmoothMovesSpacing.xs),
                )
            }
            OutlinedButton(
                onClick = onPickContentsImage,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.floor),
            ) {
                Text(text = stringResource(R.string.action_pick_contents_image))
            }
        }

        if (!contentsPhotoBase64.isNullOrBlank()) {
            TextButton(
                onClick = onRemoveContentsImage,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_remove_contents_image))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QrAndStatusCard(
    box: Box,
    context: Context,
    onRequestStatusChange: (BoxStatus) -> Unit,
) {
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            if (!box.boxIconBase64.isNullOrBlank()) {
                BoxExteriorIconBadge(
                    base64 = box.boxIconBase64,
                    boxLabel = box.name.ifBlank { box.formattedShortCode },
                    size = SmoothMovesTargets.boxDetailIconSize,
                )
            }
            QrCodeImage(shortCode = box.shortCode)
            Text(
                text = box.formattedShortCode,
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(box.formattedShortCode, box.formattedShortCode))
                },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
            ) {
                Text(text = stringResource(R.string.action_copy_code))
            }
            StatusChip(status = box.status)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            BoxStatus.PIPELINE.forEach { step ->
                FilterChip(
                    selected = box.status == step,
                    onClick = { onRequestStatusChange(step) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(boxStatusLabelRes(step))) },
                )
            }
        }
    }
}

@Composable
private fun BoxItemsCard(
    items: List<String>,
    newItemInput: String,
    onNewItemInputChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onRemoveItemAt: (Int) -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.box_items_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = newItemInput,
                onValueChange = onNewItemInputChange,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
                singleLine = true,
                label = { Text(text = stringResource(R.string.box_new_item_label)) },
            )
            Button(
                onClick = onAddItem,
                enabled = newItemInput.isNotBlank(),
                modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_add_item))
            }
        }
        items.forEachIndexed { index, itemText ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.floor),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = itemText,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onRemoveItemAt(index) },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Icon(
                        painter = painterResource(SmoothMovesIcons.Delete),
                        contentDescription = stringResource(R.string.action_remove_item, itemText),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxHistoryCard(state: BoxDetailUiState) {
    if (state.history.isEmpty()) return
    SectionCard {
        Text(
            text = stringResource(R.string.box_history_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        state.history.forEach { entry ->
            val toLabel = stringResource(boxStatusLabelRes(entry.toStatus))
            val transitionText = if (entry.fromStatus != null) {
                stringResource(
                    R.string.box_history_from_to_format,
                    stringResource(boxStatusLabelRes(entry.fromStatus)),
                    toLabel,
                )
            } else {
                toLabel
            }
            val actorName = state.membersByUid[entry.by]?.displayName ?: entry.by
            Text(
                text = stringResource(R.string.box_history_entry_format, transitionText, actorName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics(mergeDescendants = true) {},
            )
        }
    }
}

@Composable
private fun BoxDetailDialogs(
    state: BoxDetailUiState,
    onDismissStatusJump: () -> Unit,
    onConfirmStatusJump: () -> Unit,
    onAdvanceNameInputChange: (String) -> Unit,
    onDismissAdvanceNamePrompt: () -> Unit,
    onConfirmAdvanceWithName: () -> Unit,
    onDismissReplaceDuplicate: () -> Unit,
    onConfirmReplaceDuplicate: () -> Unit,
) {
    state.pendingStatusJump?.let { jump ->
        AlertDialog(
            onDismissRequest = onDismissStatusJump,
            title = {
                Text(
                    text = stringResource(
                        R.string.confirm_status_jump_title,
                        stringResource(boxStatusLabelRes(jump.fromStatus)),
                        stringResource(boxStatusLabelRes(jump.toStatus)),
                    ),
                )
            },
            text = { Text(text = stringResource(R.string.confirm_status_jump_body)) },
            dismissButton = {
                TextButton(
                    onClick = onDismissStatusJump,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmStatusJump,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
        )
    }

    if (state.showNamePromptForAdvance && state.box != null) {
        UnnamedPreparedBoxDialog(
            formattedShortCode = state.box.formattedShortCode,
            nameInput = state.advanceNameInput,
            onNameInputChange = onAdvanceNameInputChange,
            onDismiss = onDismissAdvanceNamePrompt,
            onConfirm = onConfirmAdvanceWithName,
        )
    }

    if (state.showReplaceDuplicateConfirm) {
        AlertDialog(
            onDismissRequest = onDismissReplaceDuplicate,
            title = { Text(text = stringResource(R.string.confirm_replace_label_title)) },
            text = { Text(text = stringResource(R.string.confirm_replace_label_body)) },
            dismissButton = {
                TextButton(
                    onClick = onDismissReplaceDuplicate,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmReplaceDuplicate,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
        )
    }
}
