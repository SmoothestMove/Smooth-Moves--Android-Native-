package com.smoothmoves.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.core.MoveCountdown
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxesProgress
import com.smoothmoves.app.domain.rules.PersonProgressSlice
import com.smoothmoves.app.domain.rules.SpaceProgressSlice
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.MoveDatePickerDialog
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.ProgressRow
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.components.UpdateTaskDatesConfirmDialog
import com.smoothmoves.app.ui.components.boxStatusLabelRes
import com.smoothmoves.app.ui.components.personDisplayName
import com.smoothmoves.app.ui.components.spaceDisplayName
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    onOpenScan: () -> Unit,
    onOpenMakeLabels: () -> Unit,
    onOpenQuickAddBox: () -> Unit,
    onOpenBox: (String) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenMoveSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(
        state = state,
        onToggleMyBoxesOnly = viewModel::toggleMyBoxesOnly,
        onRequestRemoveUnusedLabels = viewModel::requestRemoveUnusedLabels,
        onDismissRemoveUnusedLabels = viewModel::dismissRemoveUnusedLabels,
        onConfirmRemoveUnusedLabels = viewModel::confirmRemoveUnusedLabels,
        onUndoRemoveUnusedLabels = viewModel::undoRemoveUnusedLabels,
        onUndoDismissed = viewModel::clearUnusedLabelsUndo,
        onMoveDateSelected = viewModel::onMoveDateSelected,
        onConfirmRecomputeDates = viewModel::confirmRecomputeTaskDates,
        onDismissRecomputeDates = viewModel::dismissRecomputeTaskDates,
        onUndoRecomputedDates = viewModel::undoRecomputedDates,
        onDatesUndoDismissed = viewModel::clearDatesUndo,
        onTogglePersonBreakdown = viewModel::togglePersonBreakdown,
        onToggleSpaceBreakdown = viewModel::toggleSpaceBreakdown,
        onToggleTaskCompleted = viewModel::toggleTaskCompleted,
        onOpenScan = onOpenScan,
        onOpenMakeLabels = onOpenMakeLabels,
        onOpenQuickAddBox = onOpenQuickAddBox,
        onOpenBox = onOpenBox,
        onOpenPlan = onOpenPlan,
        onOpenBudget = onOpenBudget,
        onOpenMoveSettings = onOpenMoveSettings,
        modifier = modifier,
    )
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onToggleMyBoxesOnly: () -> Unit,
    onRequestRemoveUnusedLabels: () -> Unit,
    onDismissRemoveUnusedLabels: () -> Unit,
    onConfirmRemoveUnusedLabels: () -> Unit,
    onUndoRemoveUnusedLabels: () -> Unit,
    onUndoDismissed: () -> Unit,
    onMoveDateSelected: (String?) -> Unit = {},
    onConfirmRecomputeDates: () -> Unit = {},
    onDismissRecomputeDates: () -> Unit = {},
    onUndoRecomputedDates: () -> Unit = {},
    onDatesUndoDismissed: () -> Unit = {},
    onTogglePersonBreakdown: () -> Unit,
    onToggleSpaceBreakdown: () -> Unit,
    onToggleTaskCompleted: (Task) -> Unit,
    onOpenScan: () -> Unit,
    onOpenMakeLabels: () -> Unit,
    onOpenQuickAddBox: () -> Unit,
    onOpenBox: (String) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenMoveSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showMoveDatePicker by rememberSaveable { mutableStateOf(false) }
    val undoLabel = stringResource(R.string.action_undo)
    val removedCount = state.pendingUnusedLabelsUndo?.deletedBoxes?.size ?: 0
    val undoMessage = if (removedCount > 0) {
        stringResource(R.string.snackbar_unused_labels_removed, removedCount)
    } else {
        null
    }
    val datesUpdatedCount = state.pendingDatesUndo?.updatedCount ?: 0
    val datesUndoMessage = if (datesUpdatedCount > 0) {
        stringResource(R.string.snackbar_task_dates_updated, datesUpdatedCount)
    } else {
        null
    }

    LaunchedEffect(state.pendingUnusedLabelsUndo?.eventId) {
        if (state.pendingUnusedLabelsUndo != null && undoMessage != null) {
            val res = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndoRemoveUnusedLabels() else onUndoDismissed()
        }
    }

    LaunchedEffect(state.pendingDatesUndo?.eventId) {
        if (state.pendingDatesUndo != null && datesUndoMessage != null) {
            val res = snackbarHostState.showSnackbar(
                message = datesUndoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndoRecomputedDates() else onDatesUndoDismissed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        CenteredScreenPane(modifier = Modifier.padding(innerPadding)) {
            MoveCountdownCard(
                moveName = state.move?.name,
                moveDate = state.move?.moveDate,
                countdown = state.countdown,
                canEditMoveDate = !state.isHelper,
                onPickMoveDateClick = { showMoveDatePicker = true },
            )

            BoxProgressCard(
                state = state,
                onToggleMyBoxesOnly = onToggleMyBoxesOnly,
                onOpenMakeLabels = onOpenMakeLabels,
                onOpenQuickAddBox = onOpenQuickAddBox,
                onRequestRemoveUnusedLabels = onRequestRemoveUnusedLabels,
            )

            if (state.totalBoxesCount > 0) {
                if (!state.isHelper) {
                    BreakdownByPersonCard(
                        expanded = state.showPersonBreakdown,
                        slices = state.personBreakdown,
                        onToggleExpanded = onTogglePersonBreakdown,
                    )
                }

                BreakdownBySpaceCard(
                    expanded = state.showSpaceBreakdown,
                    slices = state.spaceBreakdown,
                    onToggleExpanded = onToggleSpaceBreakdown,
                )
            }

            QuickActionsCard(
                isHelper = state.isHelper,
                onOpenScan = onOpenScan,
                onOpenQuickAddBox = onOpenQuickAddBox,
                onOpenMakeLabels = onOpenMakeLabels,
            )

            if (state.criticalEvents.isNotEmpty() || state.recentActivity.isNotEmpty()) {
                RecentActivityCard(
                    criticalEvents = state.criticalEvents,
                    entries = state.recentActivity,
                    membersByUid = state.membersByUid,
                    onOpenBox = onOpenBox,
                    onOpenPlan = onOpenPlan,
                )
            }

            if (!state.isHelper) {
                DashboardBudgetCard(
                    state = state,
                    onOpenBudget = onOpenBudget,
                )
            }

            DashboardNextTasksCard(
                nextTasks = state.nextTasks,
                onToggleTaskCompleted = onToggleTaskCompleted,
                onOpenPlan = onOpenPlan,
            )
        }
    }

    if (showMoveDatePicker) {
        MoveDatePickerDialog(
            currentIsoDate = state.move?.moveDate,
            today = state.today,
            allowClear = true,
            showPastDateWarning = true,
            onDateSelected = onMoveDateSelected,
            onDismiss = { showMoveDatePicker = false },
        )
    }

    state.pendingDateRecompute?.let { pending ->
        UpdateTaskDatesConfirmDialog(
            changedTaskCount = pending.count,
            onConfirmUpdate = onConfirmRecomputeDates,
            onKeepCurrentDates = onDismissRecomputeDates,
        )
    }

    if (state.showRemoveUnusedConfirm) {
        AlertDialog(
            onDismissRequest = onDismissRemoveUnusedLabels,
            title = {
                Text(
                    text = stringResource(
                        R.string.confirm_remove_labels_title,
                        state.unusedPreparedBoxesCount,
                    ),
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.confirm_remove_labels_body,
                        state.unusedPreparedBoxesCount,
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = onDismissRemoveUnusedLabels) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(onClick = onConfirmRemoveUnusedLabels) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
        )
    }
}

@Composable
private fun MoveCountdownCard(
    moveName: String?,
    moveDate: String?,
    countdown: MoveCountdown,
    canEditMoveDate: Boolean,
    onPickMoveDateClick: () -> Unit,
) {
    val countdownText = when (countdown) {
        MoveCountdown.Unset -> stringResource(R.string.home_set_move_date_prompt)
        MoveCountdown.MoveDay -> stringResource(R.string.home_countdown_move_day)
        is MoveCountdown.DaysUntil -> if (countdown.days == 1L) {
            stringResource(R.string.home_countdown_one_day)
        } else {
            stringResource(R.string.home_countdown_days_until, countdown.days.toInt())
        }
        is MoveCountdown.DaysSince -> stringResource(
            R.string.home_countdown_days_since,
            countdown.days.toInt(),
        )
    }

    SectionCard {
        Text(
            text = moveName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.moves_unnamed_fallback),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (countdown == MoveCountdown.Unset) {
            if (canEditMoveDate) {
                OutlinedButton(
                    onClick = onPickMoveDateClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = countdownText)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (!moveDate.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.moves_selected_date_format, moveDate),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (canEditMoveDate) {
                    TextButton(
                        onClick = onPickMoveDateClick,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Text(text = stringResource(R.string.action_change_move_date))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxProgressCard(
    state: DashboardUiState,
    onToggleMyBoxesOnly: () -> Unit,
    onOpenMakeLabels: () -> Unit,
    onOpenQuickAddBox: () -> Unit,
    onRequestRemoveUnusedLabels: () -> Unit,
) {
    if (state.totalBoxesCount == 0) {
        if (state.isHelper) {
            EmptyStateSection(
                titleRes = R.string.empty_home_boxes,
                bodyRes = R.string.helper_empty_boxes_subtitle,
            )
        } else {
            EmptyStateSection(
                titleRes = R.string.empty_home_boxes,
                bodyRes = R.string.empty_home_subtitle,
                primaryActionRes = R.string.action_make_labels,
                onPrimaryAction = onOpenMakeLabels,
            )
            OutlinedButton(
                onClick = onOpenQuickAddBox,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_add_box))
            }
        }
        return
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_progress_heading),
                style = MaterialTheme.typography.titleLarge,
            )
            if (!state.isHelper && state.linkedMePerson != null) {
                FilterChip(
                    selected = state.filterMyBoxesOnly,
                    onClick = onToggleMyBoxesOnly,
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(R.string.home_my_boxes_filter)) },
                )
            }
        }

        when (val progress = state.progress) {
            BoxesProgress.Empty -> {
                Text(
                    text = stringResource(R.string.empty_home_boxes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is BoxesProgress.Populated -> {
                ProgressRow(
                    label = stringResource(R.string.home_milestone_packed),
                    milestone = progress.packed,
                    planned = progress.planned,
                )
                ProgressRow(
                    label = stringResource(R.string.home_milestone_loaded),
                    milestone = progress.loaded,
                    planned = progress.planned,
                )
                ProgressRow(
                    label = stringResource(R.string.home_milestone_unloaded),
                    milestone = progress.unloaded,
                    planned = progress.planned,
                )
                ProgressRow(
                    label = stringResource(R.string.home_milestone_delivered),
                    milestone = progress.delivered,
                    planned = progress.planned,
                )
                ProgressRow(
                    label = stringResource(R.string.home_milestone_unpacked),
                    milestone = progress.unpacked,
                    planned = progress.planned,
                )
            }
        }

        if (!state.isHelper) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = stringResource(
                            R.string.home_labels_ready_format,
                            state.unusedPreparedBoxesCount,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(
                            horizontal = SmoothMovesSpacing.md,
                            vertical = SmoothMovesSpacing.sm,
                        ),
                    )
                }

                if (state.unusedPreparedBoxesCount > 0) {
                    OutlinedButton(
                        onClick = onRequestRemoveUnusedLabels,
                        modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    ) {
                        Text(text = stringResource(R.string.action_remove_unused_labels))
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownByPersonCard(
    expanded: Boolean,
    slices: List<PersonProgressSlice>,
    onToggleExpanded: () -> Unit,
) {
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_breakdown_by_person),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onToggleExpanded,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                val toggleRes = if (expanded) R.string.action_hide_breakdown else R.string.action_show_breakdown
                Text(text = stringResource(toggleRes))
            }
        }

        if (expanded) {
            slices.forEach { slice ->
                val displayName = slice.person?.let { personDisplayName(it) }
                    ?: stringResource(R.string.picker_person_unassigned)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slice.person?.let { p ->
                            PersonColorAvatar(initials = p.initials, colorKey = p.color)
                        }
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    ProgressRow(
                        label = stringResource(R.string.home_milestone_packed),
                        milestone = slice.progress.packed,
                        planned = slice.progress.planned,
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownBySpaceCard(
    expanded: Boolean,
    slices: List<SpaceProgressSlice>,
    onToggleExpanded: () -> Unit,
) {
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_breakdown_by_space),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onToggleExpanded,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                val toggleRes = if (expanded) R.string.action_hide_breakdown else R.string.action_show_breakdown
                Text(text = stringResource(toggleRes))
            }
        }

        if (expanded) {
            slices.forEach { slice ->
                val displayName = slice.space?.let { spaceDisplayName(it) }
                    ?: stringResource(R.string.picker_space_unassigned)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slice.space?.let { s ->
                            SpaceColorBadge(
                                iconRes = SmoothMovesIcons.forSpaceIcon(s.icon),
                                colorKey = s.color,
                            )
                        }
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    ProgressRow(
                        label = stringResource(R.string.home_milestone_packed),
                        milestone = slice.progress.packed,
                        planned = slice.progress.planned,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionsCard(
    isHelper: Boolean,
    onOpenScan: () -> Unit,
    onOpenQuickAddBox: () -> Unit,
    onOpenMakeLabels: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.home_quick_actions_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        PrimaryActionButton(
            labelRes = R.string.action_scan_box,
            onClick = onOpenScan,
        )
        if (!isHelper) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                OutlinedButton(
                    onClick = onOpenQuickAddBox,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = stringResource(R.string.action_add_box))
                }
                OutlinedButton(
                    onClick = onOpenMakeLabels,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = stringResource(R.string.action_make_labels))
                }
            }
        }
    }
}

@Composable
private fun RecentActivityCard(
    criticalEvents: List<DashboardCriticalEvent>,
    entries: List<ActivityEntry>,
    membersByUid: Map<String, com.smoothmoves.app.domain.model.Member>,
    onOpenBox: (String) -> Unit,
    onOpenPlan: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.home_recent_activity_heading),
            style = MaterialTheme.typography.titleLarge,
        )

        criticalEvents.forEach { event ->
            val alertText = when (event) {
                is DashboardCriticalEvent.OverdueTask -> stringResource(
                    R.string.home_critical_overdue_task_format,
                    event.title,
                    event.dueDate,
                )
                is DashboardCriticalEvent.MoveDateChanged -> when {
                    event.previousMoveDate == null && event.newMoveDate != null ->
                        stringResource(R.string.home_critical_move_date_set_format, event.newMoveDate)
                    event.newMoveDate == null ->
                        stringResource(R.string.home_critical_move_date_cleared)
                    else ->
                        stringResource(
                            R.string.home_critical_move_date_changed_format,
                            event.previousMoveDate.orEmpty(),
                            event.newMoveDate,
                        )
                }
            }
            Surface(
                onClick = onOpenPlan,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.floor)
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                border = BorderStroke(SmoothMovesSpacing.swatchDarkRingWidth, MaterialTheme.colorScheme.error),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = SmoothMovesSpacing.md,
                            vertical = SmoothMovesSpacing.sm,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(SmoothMovesIcons.Warning),
                        contentDescription = null,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.targetGap),
                    ) {
                        Text(
                            text = stringResource(R.string.home_critical_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = alertText,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        entries.forEach { entry ->
            val statusText = stringResource(boxStatusLabelRes(entry.toStatus))
            val actor = membersByUid[entry.by]?.displayName
            val conciseRowText = if (!actor.isNullOrBlank()) {
                stringResource(R.string.home_activity_actor_row_format, entry.boxLabel, statusText, actor)
            } else {
                stringResource(R.string.home_activity_row_format, entry.boxLabel, statusText)
            }
            Surface(
                onClick = { onOpenBox(entry.boxId) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.floor)
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = SmoothMovesSpacing.md,
                            vertical = SmoothMovesSpacing.sm,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = conciseRowText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardBudgetCard(
    state: DashboardUiState,
    onOpenBudget: () -> Unit,
) {
    val spentFormatted = remember(state.budgetSummary.spentMinor, state.currencyCode) {
        Money.formatCurrency(state.budgetSummary.spentMinor, currencyCode = state.currencyCode)
    }
    val totalFormatted = remember(state.budgetSummary.budgetTotalMinor, state.currencyCode) {
        state.budgetSummary.budgetTotalMinor?.takeIf { it > 0L }?.let {
            Money.formatCurrency(it, currencyCode = state.currencyCode)
        }
    }

    Surface(
        onClick = onOpenBudget,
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
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
        ) {
            Text(
                text = stringResource(R.string.home_budget_card_heading),
                style = MaterialTheme.typography.titleLarge,
            )
            val bodyText = if (totalFormatted != null) {
                stringResource(R.string.home_budget_summary_format, spentFormatted, totalFormatted)
            } else {
                stringResource(R.string.home_budget_no_total_format, spentFormatted)
            }
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DashboardNextTasksCard(
    nextTasks: List<Task>,
    onToggleTaskCompleted: (Task) -> Unit,
    onOpenPlan: () -> Unit,
) {
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_next_tasks_heading),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onOpenPlan,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.nav_plan))
            }
        }

        if (nextTasks.isEmpty()) {
            Text(
                text = stringResource(R.string.home_no_upcoming_tasks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            nextTasks.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier1),
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = SmoothMovesTargets.tier1,
                                minHeight = SmoothMovesTargets.tier1,
                            )
                            .clickable(
                                role = Role.Checkbox,
                                onClick = { onToggleTaskCompleted(task) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Checkbox(
                            checked = task.status == TaskStatus.DONE,
                            onCheckedChange = null,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {},
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        task.dueDate?.let { due ->
                            Text(
                                text = due,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
