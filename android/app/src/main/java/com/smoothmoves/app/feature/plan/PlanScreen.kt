package com.smoothmoves.app.feature.plan

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.MoveCountdown
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.PlannerDateBucket
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.MoveDatePickerDialog
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.UpdateTaskDatesConfirmDialog
import com.smoothmoves.app.ui.components.personDisplayName
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

@Composable
fun PlanRoute(
    viewModel: PlanViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PlanScreen(
        state = state,
        onSelectViewMode = viewModel::setViewMode,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onStatusFilterChange = viewModel::onStatusFilterChange,
        onPersonFilterChange = viewModel::onPersonFilterChange,
        onClearFilters = viewModel::clearFilters,
        onMoveDateSelected = viewModel::onMoveDateSelected,
        onConfirmRecomputeDates = viewModel::confirmRecomputeTaskDates,
        onDismissRecomputeDates = viewModel::dismissRecomputePrompt,
        onRequestCatchUp = viewModel::requestCatchUp,
        onDismissCatchUp = viewModel::dismissCatchUpConfirm,
        onConfirmCatchUp = viewModel::confirmCatchUp,
        onToggleTaskQuickComplete = viewModel::toggleTaskQuickComplete,
        onOpenAddTask = viewModel::openAddTaskForm,
        onOpenEditTask = viewModel::openEditTaskForm,
        onFormDraftChange = viewModel::updateFormDraft,
        onCreatePersonInline = viewModel::createPersonInline,
        onDeleteOpenTask = viewModel::deleteOpenTask,
        onDismissTaskForm = viewModel::dismissTaskForm,
        onSaveTaskForm = viewModel::saveTaskForm,
        onUndo = viewModel::undoPendingAction,
        onUndoDismissed = viewModel::clearPendingUndo,
        onSaveFeedbackConsumed = viewModel::clearSaveFeedback,
        modifier = modifier,
    )
}

@Composable
fun PlanScreen(
    state: PlanUiState,
    onSelectViewMode: (PlanViewMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStatusFilterChange: (PlanStatusFilter) -> Unit,
    onPersonFilterChange: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onMoveDateSelected: (String?) -> Unit,
    onConfirmRecomputeDates: () -> Unit,
    onDismissRecomputeDates: () -> Unit,
    onRequestCatchUp: () -> Unit,
    onDismissCatchUp: () -> Unit,
    onConfirmCatchUp: () -> Unit,
    onToggleTaskQuickComplete: (Task) -> Unit,
    onOpenAddTask: () -> Unit,
    onOpenEditTask: (Task) -> Unit,
    onFormDraftChange: (TaskFormDraft) -> Unit,
    onCreatePersonInline: (String, String, ColorKey, Boolean) -> String,
    onDeleteOpenTask: () -> Unit,
    onDismissTaskForm: () -> Unit,
    onSaveTaskForm: () -> Unit,
    onUndo: () -> Unit,
    onUndoDismissed: () -> Unit,
    onSaveFeedbackConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showMoveDatePicker by rememberSaveable { mutableStateOf(false) }
    val undoLabel = stringResource(R.string.action_undo)

    val undoMessage = when (val pending = state.pendingUndo) {
        is PlanUndoAction.TaskDeleted -> stringResource(R.string.snackbar_task_deleted, pending.deletedTask.title)
        is PlanUndoAction.DatesRecomputed -> stringResource(R.string.snackbar_task_dates_updated, pending.updatedCount)
        is PlanUndoAction.CatchUpApplied -> stringResource(R.string.snackbar_catch_up_applied, pending.movedCount)
        null -> null
    }

    val saveFeedbackText = state.saveFeedbackRes?.let { stringResource(it) }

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

    LaunchedEffect(state.saveFeedbackRes) {
        if (state.saveFeedbackRes != null && saveFeedbackText != null && state.pendingUndo == null) {
            snackbarHostState.showSnackbar(
                message = saveFeedbackText,
                duration = SnackbarDuration.Short,
            )
            onSaveFeedbackConsumed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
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
                        vertical = SmoothMovesSpacing.sm,
                    ),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    contentPadding = PaddingValues(vertical = SmoothMovesSpacing.xs),
                ) {
                    if (state.isHelper) {
                        item(key = "helper_banner") {
                            SemanticBanner(
                                iconRes = SmoothMovesIcons.Person,
                                messageRes = R.string.helper_assigned_tasks_banner,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }

                    item(key = "header_move_date") {
                        PlanMoveDateHeaderCard(
                            moveDate = state.move?.moveDate,
                            countdown = state.countdown,
                            canEditMoveDate = !state.isHelper,
                            onOpenDatePicker = { showMoveDatePicker = true },
                        )
                    }

                    if (state.showCatchUpBanner) {
                        item(key = "banner_catch_up") {
                            CatchUpBannerCard(
                                overdueCount = state.catchUpEligibleCount,
                                onRequestCatchUp = onRequestCatchUp,
                            )
                        }
                    }

                    item(key = "controls_filters") {
                        PlanControlsSection(
                            state = state,
                            onSelectViewMode = onSelectViewMode,
                            onSearchQueryChange = onSearchQueryChange,
                            onStatusFilterChange = onStatusFilterChange,
                            onPersonFilterChange = onPersonFilterChange,
                            onOpenAddTask = onOpenAddTask,
                        )
                    }

                    when {
                        state.allTasksCount == 0 -> {
                            item(key = "empty_all_tasks") {
                                if (state.isHelper) {
                                    EmptyStateSection(
                                        titleRes = R.string.plan_empty_tasks_title,
                                        bodyRes = R.string.helper_empty_tasks_subtitle,
                                    )
                                } else {
                                    EmptyStateSection(
                                        titleRes = R.string.plan_empty_tasks_title,
                                        bodyRes = R.string.plan_empty_tasks_body,
                                        primaryActionRes = R.string.action_add_task,
                                        onPrimaryAction = onOpenAddTask,
                                    )
                                }
                            }
                        }
                        state.visibleTasksCount == 0 && state.hasActiveFilters -> {
                            item(key = "empty_filtered_tasks") {
                                SectionCard {
                                    Text(
                                        text = stringResource(R.string.plan_no_matching_tasks_title),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Text(
                                        text = stringResource(R.string.plan_no_matching_tasks_body),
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
                        }
                        state.viewMode == PlanViewMode.BY_PHASE -> {
                            state.phaseGroups.forEach { group ->
                                item(key = "phase_header_${group.phaseId.name}") {
                                    PhaseSectionHeader(
                                        title = stringResource(phaseTitleRes(group.phaseId)),
                                        doneText = stringResource(
                                            R.string.plan_phase_done_format,
                                            group.doneCount,
                                            group.totalCount,
                                        ),
                                        windowSubtitle = phaseWindowSubtitle(group.phaseId),
                                    )
                                }
                                items(
                                    items = group.tasks,
                                    key = { it.id },
                                ) { task ->
                                    PlanTaskRowCard(
                                        task = task,
                                        assignedPerson = task.assignedPersonId?.let { state.peopleById[it] },
                                        onToggleComplete = { onToggleTaskQuickComplete(task) },
                                        onEditTask = { onOpenEditTask(task) },
                                    )
                                }
                            }
                        }
                        else -> {
                            PlannerDateBucket.entries.forEach { bucket ->
                                val bucketTasks = state.dateBuckets[bucket].orEmpty()
                                if (bucketTasks.isNotEmpty()) {
                                    item(key = "bucket_header_${bucket.name}") {
                                        Text(
                                            text = stringResource(dateBucketTitleRes(bucket)),
                                            style = MaterialTheme.typography.titleLarge,
                                            modifier = Modifier.padding(top = SmoothMovesSpacing.xs),
                                        )
                                    }
                                    items(
                                        items = bucketTasks,
                                        key = { it.id },
                                    ) { task ->
                                        PlanTaskRowCard(
                                            task = task,
                                            assignedPerson = task.assignedPersonId?.let { state.peopleById[it] },
                                            onToggleComplete = { onToggleTaskQuickComplete(task) },
                                            onEditTask = { onOpenEditTask(task) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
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

    if (state.showCatchUpConfirm) {
        AlertDialog(
            onDismissRequest = onDismissCatchUp,
            title = {
                Text(
                    text = stringResource(R.string.confirm_catch_up_title, state.catchUpEligibleCount),
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.confirm_catch_up_body,
                        state.catchUpEligibleCount,
                        DateMath.formatDate(state.today),
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = onDismissCatchUp) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(onClick = onConfirmCatchUp) {
                    Text(text = stringResource(R.string.action_catch_up))
                }
            },
        )
    }

    state.openFormDraft?.let { draft ->
        TaskEditorFormDialog(
            draft = draft,
            moveDate = state.move?.moveDate,
            today = state.today,
            people = state.people,
            isHelperMode = state.isHelper,
            onDraftChange = onFormDraftChange,
            onCreatePersonInline = onCreatePersonInline,
            onDeleteTask = if (draft.isEditMode && !state.isHelper) onDeleteOpenTask else null,
            onDismiss = onDismissTaskForm,
            onSave = onSaveTaskForm,
        )
    }
}

@Composable
private fun PlanMoveDateHeaderCard(
    moveDate: String?,
    countdown: MoveCountdown,
    canEditMoveDate: Boolean,
    onOpenDatePicker: () -> Unit,
) {
    if (moveDate.isNullOrBlank()) {
        if (!canEditMoveDate) return
        SectionCard {
            Text(
                text = stringResource(R.string.move_date_unset_banner_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.move_date_unset_banner_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryActionButton(
                labelRes = R.string.action_set_move_date,
                onClick = onOpenDatePicker,
            )
        }
    } else {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.moves_selected_date_format, moveDate),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (canEditMoveDate) {
                    OutlinedButton(
                        onClick = onOpenDatePicker,
                        modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    ) {
                        Text(text = stringResource(R.string.action_change_move_date))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatchUpBannerCard(
    overdueCount: Int,
    onRequestCatchUp: () -> Unit,
) {
    val extended = SmoothMovesThemeTokens.extendedColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = extended.warningContainer,
        contentColor = extended.onWarningContainer,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SmoothMovesSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Text(
                text = stringResource(R.string.plan_catch_up_banner_title, overdueCount),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.plan_catch_up_banner_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onRequestCatchUp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_catch_up))
            }
        }
    }
}

@Composable
private fun PlanControlsSection(
    state: PlanUiState,
    onSelectViewMode: (PlanViewMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStatusFilterChange: (PlanStatusFilter) -> Unit,
    onPersonFilterChange: (String?) -> Unit,
    onOpenAddTask: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
        if (!state.isHelper && state.allTasksCount > 0) {
            PrimaryActionButton(
                labelRes = R.string.action_add_task,
                onClick = onOpenAddTask,
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PlanViewMode.entries.forEachIndexed { index, mode ->
                val labelRes = if (mode == PlanViewMode.BY_PHASE) {
                    R.string.plan_view_by_phase
                } else {
                    R.string.plan_view_by_date
                }
                SegmentedButton(
                    selected = state.viewMode == mode,
                    onClick = { onSelectViewMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = PlanViewMode.entries.size),
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.plan_search_label)) },
            singleLine = true,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            listOf(
                PlanStatusFilter.ALL to R.string.plan_filter_status_all,
                PlanStatusFilter.OPEN to R.string.plan_filter_status_open,
                PlanStatusFilter.DONE to R.string.plan_filter_status_done,
            ).forEach { (filter, labelRes) ->
                FilterChip(
                    selected = state.statusFilter == filter,
                    onClick = { onStatusFilterChange(filter) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }

        val visiblePeople = if (state.isHelper) {
            emptyList()
        } else {
            state.people.filter { !it.isArchived || it.id == state.personFilterId }
        }
        if (visiblePeople.isNotEmpty()) {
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
                    label = { Text(text = stringResource(R.string.plan_filter_all_people)) },
                )
                visiblePeople.forEach { person ->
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
    }
}

@Composable
private fun PhaseSectionHeader(
    title: String,
    doneText: String,
    windowSubtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SmoothMovesSpacing.xs)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = doneText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = windowSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlanTaskRowCard(
    task: Task,
    assignedPerson: Person?,
    onToggleComplete: () -> Unit,
    onEditTask: () -> Unit,
) {
    val dueText = if (!task.dueDate.isNullOrBlank()) {
        stringResource(R.string.plan_due_date_format, task.dueDate)
    } else {
        stringResource(R.string.plan_no_due_date)
    }

    Surface(
        onClick = onEditTask,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier1),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    end = SmoothMovesSpacing.cardPadding,
                    top = SmoothMovesSpacing.xs,
                    bottom = SmoothMovesSpacing.xs,
                ),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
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
                        onClick = onToggleComplete,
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
                    .padding(vertical = SmoothMovesSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dueText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (task.subtasks.isNotEmpty()) {
                        val doneCount = task.subtasks.count { it.done }
                        Text(
                            text = stringResource(
                                R.string.plan_subtasks_progress_format,
                                doneCount,
                                task.subtasks.size,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                assignedPerson?.let { person ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PersonColorAvatar(initials = person.initials, colorKey = person.color)
                        Text(
                            text = personDisplayName(person),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@StringRes
private fun dateBucketTitleRes(bucket: PlannerDateBucket): Int = when (bucket) {
    PlannerDateBucket.OVERDUE -> R.string.plan_bucket_overdue
    PlannerDateBucket.TODAY -> R.string.plan_bucket_today
    PlannerDateBucket.THIS_WEEK -> R.string.plan_bucket_this_week
    PlannerDateBucket.NEXT_TWO_WEEKS -> R.string.plan_bucket_next_two_weeks
    PlannerDateBucket.LATER -> R.string.plan_bucket_later
    PlannerDateBucket.NO_DATE -> R.string.plan_bucket_no_date
    PlannerDateBucket.DONE -> R.string.plan_bucket_done
}
