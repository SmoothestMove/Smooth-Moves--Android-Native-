package com.smoothmoves.app.feature.boxes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as ComposeBox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.BoxExteriorIconBadge
import com.smoothmoves.app.ui.components.ManualCodeEntryDialog
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.StatusChip
import com.smoothmoves.app.ui.components.boxStatusLabelRes
import com.smoothmoves.app.ui.components.personDisplayName
import com.smoothmoves.app.ui.components.spaceDisplayName
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun BoxesRoute(
    viewModel: BoxesViewModel,
    onOpenBox: (String) -> Unit,
    onOpenLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BoxesScreen(
        state = state,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onStatusFilterChange = viewModel::onStatusFilterChange,
        onPersonFilterChange = viewModel::onPersonFilterChange,
        onSpaceFilterChange = viewModel::onSpaceFilterChange,
        onToggleSortOrder = viewModel::toggleSortOrder,
        onClearFilters = viewModel::clearFilters,
        onOpenFindByCode = viewModel::openFindByCodeDialog,
        onDismissFindByCode = viewModel::dismissFindByCodeDialog,
        onManualCodeInputChange = viewModel::onManualCodeInputChange,
        onSubmitFindByCode = viewModel::submitFindByCode,
        onOpenLabels = onOpenLabels,
        onOpenBox = onOpenBox,
        onAdvanceBox = viewModel::advanceBoxOneStep,
        onDeleteBox = viewModel::deleteBox,
        onUnnamedNameChange = viewModel::onUnnamedBoxNameChange,
        onDismissUnnamedPrompt = viewModel::dismissUnnamedBoxPrompt,
        onConfirmUnnamedAdvance = viewModel::confirmUnnamedBoxAdvance,
        onUndo = viewModel::undoPendingAction,
        onUndoDismissed = viewModel::clearPendingUndo,
        modifier = modifier,
    )
}

@Composable
fun BoxesScreen(
    state: BoxesUiState,
    onSearchQueryChange: (String) -> Unit,
    onStatusFilterChange: (BoxStatus?) -> Unit,
    onPersonFilterChange: (String?) -> Unit = {},
    onSpaceFilterChange: (String?) -> Unit = {},
    onToggleSortOrder: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenFindByCode: () -> Unit,
    onDismissFindByCode: () -> Unit,
    onManualCodeInputChange: (String) -> Unit,
    onSubmitFindByCode: (String) -> Unit,
    onOpenLabels: () -> Unit,
    onOpenBox: (String) -> Unit,
    onAdvanceBox: (Box) -> Unit,
    onDeleteBox: (Box) -> Unit,
    onUnnamedNameChange: (String) -> Unit,
    onDismissUnnamedPrompt: () -> Unit,
    onConfirmUnnamedAdvance: () -> Unit,
    onUndo: () -> Unit,
    onUndoDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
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
        ComposeBox(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = SmoothMovesSpacing.maxContentWidth)
                    .fillMaxSize()
                    .padding(
                        horizontal = SmoothMovesSpacing.screenGutter,
                        vertical = SmoothMovesSpacing.md,
                    ),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                if (state.isHelper) {
                    SemanticBanner(
                        iconRes = SmoothMovesIcons.Person,
                        messageRes = R.string.helper_assigned_boxes_banner,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                BoxesFilterHeader(
                    state = state,
                    onSearchQueryChange = onSearchQueryChange,
                    onStatusFilterChange = onStatusFilterChange,
                    onPersonFilterChange = onPersonFilterChange,
                    onSpaceFilterChange = onSpaceFilterChange,
                    onToggleSortOrder = onToggleSortOrder,
                    onOpenFindByCode = onOpenFindByCode,
                )

                ComposeBox(modifier = Modifier.weight(1f)) {
                    when {
                        state.allBoxesCount == 0 -> {
                            if (state.isHelper) {
                                EmptyStateSection(
                                    titleRes = R.string.empty_boxes_title,
                                    bodyRes = R.string.helper_empty_boxes_subtitle,
                                )
                            } else {
                                EmptyStateSection(
                                    titleRes = R.string.empty_boxes_title,
                                    bodyRes = R.string.empty_boxes_subtitle,
                                    primaryActionRes = R.string.action_make_labels,
                                    onPrimaryAction = onOpenLabels,
                                )
                            }
                        }
                        state.visibleBoxes.isEmpty() -> {
                            SectionCard {
                                Text(
                                    text = stringResource(R.string.boxes_no_results_title),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = stringResource(R.string.boxes_no_results_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = onClearFilters,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = SmoothMovesTargets.tier2),
                                ) {
                                    Text(text = stringResource(R.string.action_clear_filters))
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                                contentPadding = PaddingValues(vertical = SmoothMovesSpacing.xs),
                            ) {
                                items(
                                    items = state.visibleBoxes,
                                    key = { it.box.id },
                                ) { rowItem ->
                                    BoxListRowCard(
                                        item = rowItem,
                                        canDelete = !state.isHelper,
                                        onOpen = { onOpenBox(rowItem.box.id) },
                                        onAdvance = { onAdvanceBox(rowItem.box) },
                                        onDelete = { onDeleteBox(rowItem.box) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.allBoxesCount > 0 && !state.isHelper) {
                    PrimaryActionButton(
                        labelRes = R.string.action_make_labels,
                        onClick = onOpenLabels,
                    )
                }
            }
        }
    }

    if (state.showManualCodeDialog) {
        ManualCodeEntryDialog(
            codeInput = state.manualCodeInput,
            errorRes = state.manualCodeErrorRes,
            onCodeInputChange = onManualCodeInputChange,
            onSubmitValidCode = onSubmitFindByCode,
            onDismiss = onDismissFindByCode,
        )
    }

    state.unnamedBoxPromptTarget?.let { targetBox ->
        UnnamedPreparedBoxDialog(
            formattedShortCode = targetBox.formattedShortCode,
            nameInput = state.unnamedBoxNameInput,
            onNameInputChange = onUnnamedNameChange,
            onDismiss = onDismissUnnamedPrompt,
            onConfirm = onConfirmUnnamedAdvance,
        )
    }
}

@Composable
private fun BoxesFilterHeader(
    state: BoxesUiState,
    onSearchQueryChange: (String) -> Unit,
    onStatusFilterChange: (BoxStatus?) -> Unit,
    onPersonFilterChange: (String?) -> Unit,
    onSpaceFilterChange: (String?) -> Unit,
    onToggleSortOrder: () -> Unit,
    onOpenFindByCode: () -> Unit,
) {
    OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onSearchQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        label = { Text(text = stringResource(R.string.boxes_search_label)) },
        singleLine = true,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
    ) {
        OutlinedButton(
            onClick = onOpenFindByCode,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SmoothMovesTargets.floor),
        ) {
            Text(text = stringResource(R.string.action_find_by_code))
        }
        OutlinedButton(
            onClick = onToggleSortOrder,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SmoothMovesTargets.floor),
        ) {
            val sortRes = if (state.sortOrder == BoxSortOrder.NEWEST) {
                R.string.boxes_sort_newest
            } else {
                R.string.boxes_sort_name
            }
            Text(text = stringResource(sortRes))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
    ) {
        FilterChip(
            selected = state.statusFilter == null,
            onClick = { onStatusFilterChange(null) },
            modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
            label = { Text(text = stringResource(R.string.boxes_filter_all_statuses)) },
        )
        BoxStatus.PIPELINE.forEach { status ->
            FilterChip(
                selected = state.statusFilter == status,
                onClick = { onStatusFilterChange(if (state.statusFilter == status) null else status) },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                label = { Text(text = stringResource(boxStatusLabelRes(status))) },
            )
        }
    }

    val filterablePeople = if (state.isHelper) {
        emptyList()
    } else {
        state.people.filter { !it.isArchived || it.id == state.personFilterId }
    }
    if (filterablePeople.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            FilterChip(
                selected = state.personFilterId == null,
                onClick = { onPersonFilterChange(null) },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                label = { Text(text = stringResource(R.string.boxes_filter_all_people)) },
            )
            filterablePeople.forEach { person ->
                FilterChip(
                    selected = state.personFilterId == person.id,
                    onClick = {
                        onPersonFilterChange(if (state.personFilterId == person.id) null else person.id)
                    },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = personDisplayName(person)) },
                )
            }
        }
    }

    val filterableSpaces = state.spaces.filter { !it.isArchived || it.id == state.spaceFilterId }
    if (filterableSpaces.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            FilterChip(
                selected = state.spaceFilterId == null,
                onClick = { onSpaceFilterChange(null) },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                label = { Text(text = stringResource(R.string.boxes_filter_all_spaces)) },
            )
            filterableSpaces.forEach { space ->
                FilterChip(
                    selected = state.spaceFilterId == space.id,
                    onClick = {
                        onSpaceFilterChange(if (state.spaceFilterId == space.id) null else space.id)
                    },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = spaceDisplayName(space)) },
                )
            }
        }
    }
}

@Composable
private fun BoxListRowCard(
    item: BoxRowItem,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onAdvance: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val boxTitle = if (item.box.name.isNotBlank()) {
        item.box.name
    } else {
        stringResource(R.string.box_unnamed_label, item.box.formattedShortCode)
    }

    Surface(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SmoothMovesSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!item.box.boxIconBase64.isNullOrBlank()) {
                    BoxExteriorIconBadge(
                        base64 = item.box.boxIconBase64,
                        boxLabel = boxTitle,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                ) {
                    Text(text = boxTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = item.box.formattedShortCode,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.box.stagingLocation.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.box_staging_summary_format, item.box.stagingLocation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (item.box.destinationLocation.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.box_destination_summary_format, item.box.destinationLocation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusChip(status = item.box.status)
                        item.person?.let { p ->
                            PersonColorAvatar(initials = p.initials, colorKey = p.color)
                            Text(
                                text = personDisplayName(p),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        item.space?.let { s ->
                            Text(
                                text = spaceDisplayName(s),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (canDelete || item.nextStatus != null) {
                    ComposeBox {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.defaultMinSize(
                                minWidth = SmoothMovesTargets.floor,
                                minHeight = SmoothMovesTargets.floor,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(SmoothMovesIcons.MoreVert),
                                contentDescription = stringResource(R.string.action_more_options_for, boxTitle),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            item.nextStatus?.let { next ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(
                                                R.string.action_advance_to_format,
                                                stringResource(boxStatusLabelRes(next)),
                                            ),
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onAdvance()
                                    },
                                )
                            }
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = { Text(text = stringResource(R.string.action_delete_box)) },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item.nextStatus?.let { next ->
                OutlinedButton(
                    onClick = onAdvance,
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
                    )
                }
            }
        }
    }
}

@Composable
fun UnnamedPreparedBoxDialog(
    formattedShortCode: String,
    nameInput: String,
    onNameInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onOpenFullSetup: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.prompt_name_prepared_box_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
                Text(text = stringResource(R.string.prompt_name_prepared_box_body, formattedShortCode))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = onNameInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.box_field_name)) },
                )
                if (onOpenFullSetup != null) {
                    OutlinedButton(
                        onClick = onOpenFullSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.action_open_full_box_setup))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = nameInput.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
    )
}
