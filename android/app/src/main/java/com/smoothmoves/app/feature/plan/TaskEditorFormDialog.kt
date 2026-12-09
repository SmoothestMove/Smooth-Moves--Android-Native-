package com.smoothmoves.app.feature.plan

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.smoothmoves.app.R
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.ui.components.FormScaffoldDialog
import com.smoothmoves.app.ui.components.MoveDatePickerDialog
import com.smoothmoves.app.ui.components.PersonPicker
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import java.time.LocalDate
import kotlin.math.abs

@StringRes
fun phaseTitleRes(phaseId: PhaseId): Int = when (phaseId) {
    PhaseId.GET_SET_UP -> R.string.phase_get_set_up
    PhaseId.PLAN_PURGE -> R.string.phase_plan_purge
    PhaseId.SUPPLIES -> R.string.phase_supplies
    PhaseId.LOGISTICS -> R.string.phase_logistics
    PhaseId.PACKING -> R.string.phase_packing
    PhaseId.ADMIN -> R.string.phase_admin
    PhaseId.CONFIRMATIONS -> R.string.phase_confirmations
    PhaseId.HOME_STRETCH -> R.string.phase_home_stretch
    PhaseId.DAY_BEFORE -> R.string.phase_day_before
    PhaseId.MOVE_DAY -> R.string.phase_move_day
    PhaseId.POST_MOVE -> R.string.phase_post_move
    PhaseId.UNKNOWN -> R.string.phase_unknown
}

@Composable
fun phaseWindowSubtitle(phaseId: PhaseId): String {
    val start = phaseId.windowStartDays
    return when {
        start == null -> stringResource(R.string.plan_phase_window_anytime)
        start == 0 -> stringResource(R.string.plan_phase_window_move_day)
        start == -1 -> stringResource(R.string.plan_phase_window_day_before)
        start > 0 -> stringResource(R.string.plan_phase_window_post_move)
        else -> {
            val weeks = (abs(start) / 7).coerceAtLeast(1)
            if (weeks == 1) {
                stringResource(R.string.plan_phase_window_one_week_before)
            } else {
                stringResource(R.string.plan_phase_window_weeks_before, weeks)
            }
        }
    }
}

@StringRes
fun taskStatusLabelRes(status: TaskStatus): Int = when (status) {
    TaskStatus.TODO, TaskStatus.UNKNOWN -> R.string.task_status_todo
    TaskStatus.IN_PROGRESS -> R.string.task_status_in_progress
    TaskStatus.DONE -> R.string.task_status_done
}

@StringRes
fun taskPriorityLabelRes(priority: TaskPriority): Int = when (priority) {
    TaskPriority.LOW -> R.string.task_priority_low
    TaskPriority.MEDIUM, TaskPriority.UNKNOWN -> R.string.task_priority_medium
    TaskPriority.HIGH -> R.string.task_priority_high
    TaskPriority.CRITICAL -> R.string.task_priority_critical
}

data class TaskFormDraft(
    val editingTaskId: String? = null,
    val title: String = "",
    val description: String = "",
    val phaseId: PhaseId = PhaseId.GET_SET_UP,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val status: TaskStatus = TaskStatus.TODO,
    val dueOffsetDays: Int? = null,
    val dueSource: DueSource = DueSource.NONE,
    val dueDate: String? = null,
    val assignedPersonId: String? = null,
    val subtasks: List<Subtask> = emptyList(),
    val newSubtaskInput: String = "",
    @param:StringRes val titleErrorRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = editingTaskId != null

    val canUseMoveSchedule: Boolean
        get() = dueOffsetDays != null || phaseId.windowStartDays != null

    fun withTitle(newTitle: String): TaskFormDraft = copy(
        title = newTitle.take(Task.MAX_TITLE_LENGTH + 5),
        titleErrorRes = null,
    )

    fun withDescription(newDesc: String): TaskFormDraft = copy(
        description = newDesc.take(Task.MAX_DESCRIPTION_LENGTH),
    )

    fun withManualDueDate(isoDate: String): TaskFormDraft = copy(
        dueSource = DueSource.MANUAL,
        dueDate = isoDate,
    )

    fun withUseMoveSchedule(moveDate: String?): TaskFormDraft {
        val offset = dueOffsetDays ?: phaseId.windowStartDays ?: return copy(
            dueSource = DueSource.NONE,
            dueDate = null,
        )
        val computed = moveDate
            ?.takeIf { DateMath.isValidIsoDate(it) }
            ?.let { DateMath.computeDueDate(it, offset) }
        return copy(
            dueOffsetDays = offset,
            dueSource = DueSource.TEMPLATE,
            dueDate = computed,
        )
    }

    fun withClearedDueDate(): TaskFormDraft = copy(
        dueSource = DueSource.NONE,
        dueDate = null,
    )

    fun withAddedSubtask(): TaskFormDraft {
        val trimmed = newSubtaskInput.trim().take(Subtask.MAX_TITLE_LENGTH)
        if (trimmed.isEmpty() || subtasks.size >= Task.MAX_SUBTASKS_COUNT) return this
        val added = Subtask(
            id = Ids.newId(),
            title = trimmed,
            done = false,
        )
        return copy(
            subtasks = subtasks + added,
            newSubtaskInput = "",
        )
    }

    fun withToggledSubtask(subtaskId: String): TaskFormDraft = copy(
        subtasks = subtasks.map { st ->
            if (st.id == subtaskId) st.copy(done = !st.done) else st
        },
    )

    fun withRemovedSubtask(subtaskId: String): TaskFormDraft = copy(
        subtasks = subtasks.filterNot { it.id == subtaskId },
    )

    fun validated(): TaskFormDraft {
        val trimmedTitle = title.trim()
        val err = if (trimmedTitle.length !in 1..Task.MAX_TITLE_LENGTH) {
            R.string.error_task_title_required
        } else {
            null
        }
        return copy(titleErrorRes = err)
    }

    fun toBundle(): Bundle = Bundle().apply {
        putString(B_EDITING_ID, editingTaskId)
        putString(B_TITLE, title)
        putString(B_DESC, description)
        putString(B_PHASE, phaseId.storageId)
        putString(B_PRIORITY, priority.name)
        putString(B_STATUS, status.name)
        if (dueOffsetDays != null) {
            putBoolean(B_HAS_OFFSET, true)
            putInt(B_OFFSET, dueOffsetDays)
        } else {
            putBoolean(B_HAS_OFFSET, false)
        }
        putString(B_DUE_SOURCE, dueSource.name)
        putString(B_DUE_DATE, dueDate)
        putString(B_PERSON_ID, assignedPersonId)
        putString(B_NEW_SUBTASK, newSubtaskInput)
        val subtaskBundles = ArrayList<Bundle>(subtasks.size)
        subtasks.forEach { st ->
            subtaskBundles.add(
                Bundle().apply {
                    putString(B_ST_ID, st.id)
                    putString(B_ST_TITLE, st.title)
                    putBoolean(B_ST_DONE, st.done)
                },
            )
        }
        putParcelableArrayList(B_SUBTASKS, subtaskBundles)
    }

    companion object {
        private const val B_EDITING_ID = "editing_id"
        private const val B_TITLE = "title"
        private const val B_DESC = "desc"
        private const val B_PHASE = "phase"
        private const val B_PRIORITY = "priority"
        private const val B_STATUS = "status"
        private const val B_HAS_OFFSET = "has_offset"
        private const val B_OFFSET = "offset"
        private const val B_DUE_SOURCE = "due_source"
        private const val B_DUE_DATE = "due_date"
        private const val B_PERSON_ID = "person_id"
        private const val B_NEW_SUBTASK = "new_subtask"
        private const val B_SUBTASKS = "subtasks"
        private const val B_ST_ID = "st_id"
        private const val B_ST_TITLE = "st_title"
        private const val B_ST_DONE = "st_done"

        fun forNewTask(defaultPhase: PhaseId = PhaseId.GET_SET_UP): TaskFormDraft = TaskFormDraft(
            editingTaskId = null,
            phaseId = if (defaultPhase.isStorable) defaultPhase else PhaseId.GET_SET_UP,
            priority = TaskPriority.MEDIUM,
            status = TaskStatus.TODO,
            dueOffsetDays = null,
            dueSource = DueSource.NONE,
            dueDate = null,
        )

        fun forExistingTask(task: Task): TaskFormDraft = TaskFormDraft(
            editingTaskId = task.id,
            title = task.title,
            description = task.description,
            phaseId = if (task.phaseId.isStorable) task.phaseId else PhaseId.GET_SET_UP,
            priority = if (task.priority.isStorable) task.priority else TaskPriority.MEDIUM,
            status = if (task.status.isStorable) task.status else TaskStatus.TODO,
            dueOffsetDays = task.dueOffsetDays,
            dueSource = if (task.dueSource.isStorable) task.dueSource else DueSource.NONE,
            dueDate = task.dueDate,
            assignedPersonId = task.assignedPersonId,
            subtasks = task.subtasks,
        )

        @Suppress("DEPRECATION")
        fun fromBundle(bundle: Bundle): TaskFormDraft {
            val hasOffset = bundle.getBoolean(B_HAS_OFFSET, false)
            val subtaskBundles = bundle.getParcelableArrayList<Bundle>(B_SUBTASKS).orEmpty()
            val parsedSubtasks = subtaskBundles.mapNotNull { sb ->
                val id = sb.getString(B_ST_ID) ?: return@mapNotNull null
                val stTitle = sb.getString(B_ST_TITLE) ?: return@mapNotNull null
                Subtask(
                    id = id,
                    title = stTitle,
                    done = sb.getBoolean(B_ST_DONE, false),
                )
            }
            val rawPhase = PhaseId.fromStorage(bundle.getString(B_PHASE))
            val rawPriority = TaskPriority.fromStorage(bundle.getString(B_PRIORITY))
            val rawStatus = TaskStatus.fromStorage(bundle.getString(B_STATUS))
            val rawDueSource = DueSource.fromStorage(bundle.getString(B_DUE_SOURCE))

            return TaskFormDraft(
                editingTaskId = bundle.getString(B_EDITING_ID),
                title = bundle.getString(B_TITLE).orEmpty(),
                description = bundle.getString(B_DESC).orEmpty(),
                phaseId = if (rawPhase.isStorable) rawPhase else PhaseId.GET_SET_UP,
                priority = if (rawPriority.isStorable) rawPriority else TaskPriority.MEDIUM,
                status = if (rawStatus.isStorable) rawStatus else TaskStatus.TODO,
                dueOffsetDays = if (hasOffset) bundle.getInt(B_OFFSET) else null,
                dueSource = if (rawDueSource.isStorable) rawDueSource else DueSource.NONE,
                dueDate = bundle.getString(B_DUE_DATE),
                assignedPersonId = bundle.getString(B_PERSON_ID),
                subtasks = parsedSubtasks,
                newSubtaskInput = bundle.getString(B_NEW_SUBTASK).orEmpty(),
            )
        }
    }
}

/**
 * Single shared form composable for both adding and editing a Task (G27, C-FRM-01, F-TSK-1..7).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorFormDialog(
    draft: TaskFormDraft,
    moveDate: String?,
    today: LocalDate,
    people: List<Person>,
    onDraftChange: (TaskFormDraft) -> Unit,
    onCreatePersonInline: (String, String, ColorKey, Boolean) -> String,
    onDeleteTask: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    isHelperMode: Boolean = false,
) {
    var showPhaseMenu by remember { mutableStateOf(false) }
    var showManualDatePicker by rememberSaveable { mutableStateOf(false) }

    FormScaffoldDialog(
        titleRes = when {
            isHelperMode -> R.string.helper_task_details_title
            draft.isEditMode -> R.string.action_edit_task
            else -> R.string.action_add_task
        },
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        if (isHelperMode) {
            Text(
                text = draft.title,
                style = MaterialTheme.typography.titleLarge,
            )
            if (draft.description.isNotBlank()) {
                Text(
                    text = draft.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!draft.dueDate.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.plan_due_date_format, draft.dueDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            OutlinedTextField(
                value = draft.title,
                onValueChange = { onDraftChange(draft.withTitle(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.task_field_title)) },
                singleLine = true,
                isError = draft.titleErrorRes != null,
                supportingText = draft.titleErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            )

            OutlinedTextField(
                value = draft.description,
                onValueChange = { onDraftChange(draft.withDescription(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = stringResource(R.string.task_field_description)) },
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showPhaseMenu = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(
                        text = stringResource(
                            R.string.task_phase_selected_format,
                            stringResource(phaseTitleRes(draft.phaseId)),
                        ),
                    )
                }
                DropdownMenu(
                    expanded = showPhaseMenu,
                    onDismissRequest = { showPhaseMenu = false },
                ) {
                    PhaseId.ORDERED_PHASES.forEach { phase ->
                        DropdownMenuItem(
                            text = { Text(text = stringResource(phaseTitleRes(phase))) },
                            onClick = {
                                showPhaseMenu = false
                                onDraftChange(draft.copy(phaseId = phase))
                            },
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.task_field_status),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            listOf(TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.DONE).forEach { st ->
                FilterChip(
                    selected = draft.status == st,
                    onClick = { onDraftChange(draft.copy(status = st)) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(taskStatusLabelRes(st))) },
                )
            }
        }

        if (!isHelperMode) {
            Text(
                text = stringResource(R.string.task_field_priority),
                style = MaterialTheme.typography.titleMedium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                listOf(
                    TaskPriority.LOW,
                    TaskPriority.MEDIUM,
                    TaskPriority.HIGH,
                    TaskPriority.CRITICAL,
                ).forEach { prio ->
                    FilterChip(
                        selected = draft.priority == prio,
                        onClick = { onDraftChange(draft.copy(priority = prio)) },
                        modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                        label = { Text(text = stringResource(taskPriorityLabelRes(prio))) },
                    )
                }
            }

            TaskDueDateEditorSection(
                draft = draft,
                moveDate = moveDate,
                onOpenManualPicker = { showManualDatePicker = true },
                onUseMoveSchedule = { onDraftChange(draft.withUseMoveSchedule(moveDate)) },
                onClearDueDate = { onDraftChange(draft.withClearedDueDate()) },
            )

            PersonPicker(
                people = people,
                selectedPersonId = draft.assignedPersonId,
                onSelectPersonId = { onDraftChange(draft.copy(assignedPersonId = it)) },
                onCreatePersonInline = onCreatePersonInline,
            )
        }

        if (!isHelperMode || draft.subtasks.isNotEmpty()) {
            TaskSubtasksEditorSection(
                subtasks = draft.subtasks,
                newSubtaskInput = draft.newSubtaskInput,
                canAddOrRemove = !isHelperMode,
                onNewSubtaskInputChange = {
                    onDraftChange(draft.copy(newSubtaskInput = it.take(Subtask.MAX_TITLE_LENGTH)))
                },
                onAddSubtask = { onDraftChange(draft.withAddedSubtask()) },
                onToggleSubtask = { id -> onDraftChange(draft.withToggledSubtask(id)) },
                onRemoveSubtask = { id -> onDraftChange(draft.withRemovedSubtask(id)) },
            )
        }

        if (!isHelperMode && draft.isEditMode && onDeleteTask != null) {
            Button(
                onClick = onDeleteTask,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_delete_task))
            }
        }
    }

    if (showManualDatePicker) {
        MoveDatePickerDialog(
            currentIsoDate = draft.dueDate ?: moveDate,
            today = today,
            allowClear = false,
            showPastDateWarning = false,
            onDateSelected = { pickedIso ->
                if (pickedIso != null) {
                    onDraftChange(draft.withManualDueDate(pickedIso))
                }
            },
            onDismiss = { showManualDatePicker = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskDueDateEditorSection(
    draft: TaskFormDraft,
    moveDate: String?,
    onOpenManualPicker: () -> Unit,
    onUseMoveSchedule: () -> Unit,
    onClearDueDate: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs)) {
        Text(
            text = stringResource(R.string.task_field_due_section),
            style = MaterialTheme.typography.titleMedium,
        )
        val summaryText = when (draft.dueSource) {
            DueSource.TEMPLATE -> {
                val effectiveDate = draft.dueDate?.takeIf { !moveDate.isNullOrBlank() }
                if (effectiveDate != null) {
                    stringResource(R.string.task_due_auto_scheduled_format, effectiveDate)
                } else {
                    stringResource(R.string.task_due_auto_awaiting_move_date)
                }
            }
            DueSource.MANUAL -> if (!draft.dueDate.isNullOrBlank()) {
                stringResource(R.string.task_due_manual_format, draft.dueDate)
            } else {
                stringResource(R.string.plan_no_due_date)
            }
            DueSource.NONE, DueSource.UNKNOWN -> stringResource(R.string.plan_no_due_date)
        }
        Text(
            text = summaryText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            OutlinedButton(
                onClick = onOpenManualPicker,
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
            ) {
                Text(text = stringResource(R.string.action_set_own_date))
            }
            if (draft.dueSource != DueSource.TEMPLATE && draft.canUseMoveSchedule) {
                OutlinedButton(
                    onClick = onUseMoveSchedule,
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                ) {
                    Text(text = stringResource(R.string.action_use_move_schedule))
                }
            }
            if (draft.dueSource != DueSource.NONE || draft.dueDate != null) {
                TextButton(
                    onClick = onClearDueDate,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.moves_clear_date))
                }
            }
        }
    }
}

@Composable
private fun TaskSubtasksEditorSection(
    subtasks: List<Subtask>,
    newSubtaskInput: String,
    canAddOrRemove: Boolean = true,
    onNewSubtaskInputChange: (String) -> Unit,
    onAddSubtask: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRemoveSubtask: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs)) {
        Text(
            text = stringResource(R.string.task_subtasks_heading),
            style = MaterialTheme.typography.titleMedium,
        )
        if (canAddOrRemove) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newSubtaskInput,
                    onValueChange = onNewSubtaskInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SmoothMovesTargets.tier2),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.task_new_subtask_label)) },
                )
                Button(
                    onClick = onAddSubtask,
                    enabled = newSubtaskInput.isNotBlank(),
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                ) {
                    Text(text = stringResource(R.string.action_add_subtask))
                }
            }
        }

        subtasks.forEach { st ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.floor),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        )
                        .clickable(
                            role = Role.Checkbox,
                            onClick = { onToggleSubtask(st.id) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Checkbox(
                        checked = st.done,
                        onCheckedChange = null,
                    )
                }
                Text(
                    text = st.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (canAddOrRemove) {
                    IconButton(
                        onClick = { onRemoveSubtask(st.id) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(SmoothMovesIcons.Delete),
                            contentDescription = stringResource(R.string.action_remove_subtask, st.title),
                        )
                    }
                }
            }
        }
    }
}
