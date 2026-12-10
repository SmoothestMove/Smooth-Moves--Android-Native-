package com.smoothmoves.app.feature.plan

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.MoveCountdown
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.rules.PhaseTaskGroup
import com.smoothmoves.app.domain.rules.PlannerDateBucket
import com.smoothmoves.app.domain.rules.PlannerDates
import com.smoothmoves.app.domain.rules.PlannerViews
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.smoothmoves.app.domain.model.Task as DomainTask
import com.smoothmoves.app.domain.model.TaskStatus as DomainTaskStatus

enum class PlanViewMode {
    BY_PHASE,
    BY_DATE,
}

enum class PlanStatusFilter {
    ALL,
    OPEN,
    DONE,
}

sealed interface PlanUndoAction {
    val eventId: String

    data class TaskDeleted(
        override val eventId: String,
        val deletedTask: DomainTask,
    ) : PlanUndoAction

    data class DatesRecomputed(
        override val eventId: String,
        val reverseUpdates: List<TaskDueUpdate>,
        val updatedCount: Int,
    ) : PlanUndoAction

    data class CatchUpApplied(
        override val eventId: String,
        val reverseUpdates: List<TaskDueUpdate>,
        val movedCount: Int,
    ) : PlanUndoAction
}

data class PendingDateRecompute(
    val targetMoveDate: String?,
    val updates: List<TaskDueUpdate>,
) {
    val count: Int
        get() = updates.size
}

data class PlanUiState(
    val role: MoveRole = MoveRole.MEMBER,
    val move: Move? = null,
    val today: LocalDate = LocalDate.of(2027, 1, 1),
    val countdown: MoveCountdown = MoveCountdown.Unset,
    val isOnline: Boolean = true,
    val viewMode: PlanViewMode = PlanViewMode.BY_PHASE,
    val searchQuery: String = "",
    val statusFilter: PlanStatusFilter = PlanStatusFilter.ALL,
    val personFilterId: String? = null,
    val people: List<Person> = emptyList(),
    val peopleById: Map<String, Person> = emptyMap(),
    val allTasksCount: Int = 0,
    val visibleTasksCount: Int = 0,
    val phaseGroups: List<PhaseTaskGroup> = emptyList(),
    val dateBuckets: Map<PlannerDateBucket, List<DomainTask>> = emptyMap(),
    val catchUpEligibleCount: Int = 0,
    val showCatchUpBanner: Boolean = false,
    val showCatchUpConfirm: Boolean = false,
    val pendingDateRecompute: PendingDateRecompute? = null,
    val openFormDraft: TaskFormDraft? = null,
    val pendingUndo: PlanUndoAction? = null,
    @param:StringRes val saveFeedbackRes: Int? = null,
) {
    val isHelper: Boolean
        get() = role.isHelper

    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            statusFilter != PlanStatusFilter.ALL ||
            personFilterId != null
}

class PlanViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val clock: Clock,
    private val moveRepository: MoveRepository,
    private val taskRepository: TaskRepository,
    private val personRepository: PersonRepository,
    private val networkMonitor: NetworkMonitor,
    private val role: MoveRole = MoveRole.MEMBER,
    private val boxRepository: BoxRepository? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class LocalPlanState(
        val viewMode: PlanViewMode,
        val searchQuery: String,
        val statusFilter: PlanStatusFilter,
        val personFilterId: String?,
        val openFormDraft: TaskFormDraft?,
        val pendingDateRecompute: PendingDateRecompute? = null,
        val showCatchUpConfirm: Boolean = false,
        val pendingUndo: PlanUndoAction? = null,
        val saveFeedbackRes: Int? = null,
    )

    private val localState = MutableStateFlow(
        LocalPlanState(
            viewMode = savedStateHandle.get<String>(KEY_VIEW_MODE)
                ?.let { runCatching { PlanViewMode.valueOf(it) }.getOrNull() }
                ?: PlanViewMode.BY_PHASE,
            searchQuery = savedStateHandle[KEY_SEARCH] ?: "",
            statusFilter = savedStateHandle.get<String>(KEY_STATUS_FILTER)
                ?.let { runCatching { PlanStatusFilter.valueOf(it) }.getOrNull() }
                ?: PlanStatusFilter.ALL,
            personFilterId = savedStateHandle[KEY_PERSON_FILTER],
            openFormDraft = savedStateHandle.get<Bundle>(KEY_FORM_BUNDLE)
                ?.let(TaskFormDraft::fromBundle),
        ),
    )

    private val latestTasks = MutableStateFlow<List<DomainTask>>(emptyList())

    val uiState: StateFlow<PlanUiState> = combine(
        moveRepository.observeMove(moveId),
        taskRepository.observeTasks(moveId),
        personRepository.observePeople(moveId),
        networkMonitor.isOnline,
        localState,
    ) { move, rawTasks, people, online, local ->
        latestTasks.value = rawTasks
        val today = clock.today()
        val todayIso = DateMath.formatDate(today)
        val hasMoveDate = !move?.moveDate.isNullOrBlank()
        val linkedMe = people.firstOrNull { it.linkedUid == currentUid }
        val roleScopedTasks = if (role.isHelper) {
            rawTasks.filter { linkedMe != null && it.assignedPersonId == linkedMe.id }
        } else {
            rawTasks
        }

        val displayTasks = roleScopedTasks.map { t ->
            if (!hasMoveDate && t.dueSource == DueSource.TEMPLATE && t.dueDate != null) {
                t.copy(dueDate = null)
            } else {
                t
            }
        }

        val queryLower = local.searchQuery.trim().lowercase()
        val filtered = displayTasks.filter { task ->
            val matchesQuery = queryLower.isEmpty() ||
                task.title.lowercase().contains(queryLower) ||
                task.description.lowercase().contains(queryLower) ||
                task.subtasks.any { it.title.lowercase().contains(queryLower) }
            val matchesStatus = when (local.statusFilter) {
                PlanStatusFilter.ALL -> true
                PlanStatusFilter.OPEN -> task.status != DomainTaskStatus.DONE
                PlanStatusFilter.DONE -> task.status == DomainTaskStatus.DONE
            }
            val matchesPerson = role.isHelper || local.personFilterId == null || task.assignedPersonId == local.personFilterId
            matchesQuery && matchesStatus && matchesPerson
        }

        val allPhaseGroups = PlannerViews.groupByPhase(filtered)
        val hasFilters = role.isHelper ||
            local.searchQuery.isNotBlank() ||
            local.statusFilter != PlanStatusFilter.ALL ||
            local.personFilterId != null
        val visiblePhaseGroups = if (hasFilters) {
            allPhaseGroups.filter { it.totalCount > 0 }
        } else {
            allPhaseGroups
        }

        val catchUpPreview = PlannerDates.catchUp(displayTasks, todayIso)
        val parsedMoveDate = DateMath.parseDate(move?.moveDate)
        val daysUntilMove = parsedMoveDate?.let { ChronoUnit.DAYS.between(today, it) }
        val showCatchUp = !role.isHelper && hasMoveDate && (
            catchUpPreview.movedCount >= CATCH_UP_MIN_BULK_OVERDUE ||
                (catchUpPreview.movedCount >= 1 && daysUntilMove != null && daysUntilMove <= CATCH_UP_CLOSE_DAYS)
            )

        PlanUiState(
            role = role,
            move = move,
            today = today,
            countdown = DateMath.countdown(clock, move?.moveDate),
            isOnline = online,
            viewMode = local.viewMode,
            searchQuery = local.searchQuery,
            statusFilter = local.statusFilter,
            personFilterId = local.personFilterId,
            people = people,
            peopleById = people.associateBy { it.id },
            allTasksCount = displayTasks.size,
            visibleTasksCount = filtered.size,
            phaseGroups = visiblePhaseGroups,
            dateBuckets = PlannerViews.groupByDateBucket(filtered, clock),
            catchUpEligibleCount = if (role.isHelper) 0 else catchUpPreview.movedCount,
            showCatchUpBanner = showCatchUp,
            showCatchUpConfirm = !role.isHelper && local.showCatchUpConfirm && catchUpPreview.movedCount > 0,
            pendingDateRecompute = local.pendingDateRecompute,
            openFormDraft = local.openFormDraft,
            pendingUndo = local.pendingUndo,
            saveFeedbackRes = local.saveFeedbackRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PlanUiState(role = role, today = clock.today()),
    )

    fun setViewMode(mode: PlanViewMode) {
        savedStateHandle[KEY_VIEW_MODE] = mode.name
        localState.update { it.copy(viewMode = mode) }
    }

    fun onSearchQueryChange(query: String) {
        savedStateHandle[KEY_SEARCH] = query
        localState.update { it.copy(searchQuery = query) }
    }

    fun onStatusFilterChange(filter: PlanStatusFilter) {
        savedStateHandle[KEY_STATUS_FILTER] = filter.name
        localState.update { it.copy(statusFilter = filter) }
    }

    fun onPersonFilterChange(personId: String?) {
        savedStateHandle[KEY_PERSON_FILTER] = personId
        localState.update { it.copy(personFilterId = personId) }
    }

    fun clearFilters() {
        onSearchQueryChange("")
        onStatusFilterChange(PlanStatusFilter.ALL)
        onPersonFilterChange(null)
    }

    fun onMoveDateSelected(newMoveDate: String?) {
        if (role.isHelper) return
        val previousMoveDate = uiState.value.move?.moveDate
        moveRepository.updateMoveDate(moveId = moveId, moveDate = newMoveDate, actorUid = currentUid)
        if (previousMoveDate != newMoveDate) {
            boxRepository?.recordMoveDateChangedActivity(
                moveId = moveId,
                activityEntryId = Ids.newId(),
                previousMoveDate = previousMoveDate,
                newMoveDate = newMoveDate,
                actorUid = currentUid,
            )
        }
        val recompute = PlannerDates.recompute(latestTasks.value, newMoveDate)
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        if (recompute.changedCount > 0) {
            localState.update {
                it.copy(
                    pendingDateRecompute = PendingDateRecompute(
                        targetMoveDate = newMoveDate,
                        updates = recompute.updates,
                    ),
                    saveFeedbackRes = feedback,
                )
            }
        } else {
            localState.update { it.copy(saveFeedbackRes = feedback) }
        }
    }

    fun dismissRecomputePrompt() {
        localState.update { it.copy(pendingDateRecompute = null) }
    }

    fun confirmRecomputeTaskDates() {
        val pending = localState.value.pendingDateRecompute ?: return
        taskRepository.applyDateUpdatesBatch(
            moveId = moveId,
            updates = pending.updates,
            dueSourceOverride = null,
            actorUid = currentUid,
        )
        val reverse = pending.updates.map { u ->
            TaskDueUpdate(
                taskId = u.taskId,
                previousDueDate = u.newDueDate,
                newDueDate = u.previousDueDate,
            )
        }
        localState.update {
            it.copy(
                pendingDateRecompute = null,
                pendingUndo = PlanUndoAction.DatesRecomputed(
                    eventId = Ids.newId(),
                    reverseUpdates = reverse,
                    updatedCount = pending.count,
                ),
            )
        }
    }

    fun requestCatchUp() {
        localState.update { it.copy(showCatchUpConfirm = true) }
    }

    fun dismissCatchUpConfirm() {
        localState.update { it.copy(showCatchUpConfirm = false) }
    }

    fun confirmCatchUp() {
        val todayIso = DateMath.formatDate(clock.today())
        val result = PlannerDates.catchUp(latestTasks.value, todayIso)
        if (result.movedCount == 0) {
            localState.update { it.copy(showCatchUpConfirm = false) }
            return
        }
        taskRepository.applyDateUpdatesBatch(
            moveId = moveId,
            updates = result.updates,
            dueSourceOverride = DueSource.TEMPLATE,
            actorUid = currentUid,
        )
        val reverse = result.updates.map { u ->
            TaskDueUpdate(
                taskId = u.taskId,
                previousDueDate = u.newDueDate,
                newDueDate = u.previousDueDate,
            )
        }
        localState.update {
            it.copy(
                showCatchUpConfirm = false,
                pendingUndo = PlanUndoAction.CatchUpApplied(
                    eventId = Ids.newId(),
                    reverseUpdates = reverse,
                    movedCount = result.movedCount,
                ),
            )
        }
    }

    fun toggleTaskQuickComplete(task: DomainTask) {
        val nextStatus = if (task.status == DomainTaskStatus.DONE) {
            DomainTaskStatus.TODO
        } else {
            DomainTaskStatus.DONE
        }
        taskRepository.updateTask(
            moveId = moveId,
            taskId = task.id,
            updates = TaskFieldUpdates(status = nextStatus),
            actorUid = currentUid,
        )
    }

    fun openAddTaskForm() {
        if (role.isHelper) return
        persistDraft(TaskFormDraft.forNewTask())
    }

    fun openEditTaskForm(task: DomainTask) {
        persistDraft(TaskFormDraft.forExistingTask(task))
    }

    fun updateFormDraft(draft: TaskFormDraft) {
        persistDraft(draft)
    }

    fun dismissTaskForm() {
        persistDraft(null)
    }

    private fun persistDraft(draft: TaskFormDraft?) {
        savedStateHandle[KEY_FORM_BUNDLE] = draft?.toBundle()
        localState.update { it.copy(openFormDraft = draft) }
    }

    fun createPersonInline(
        name: String,
        initials: String,
        color: ColorKey,
        linkToMe: Boolean,
    ): String {
        val newId = Ids.newId()
        if (linkToMe) {
            uiState.value.people.filter { it.linkedUid == currentUid }.forEach { prev ->
                personRepository.updatePerson(
                    moveId = moveId,
                    personId = prev.id,
                    updates = PersonUpdates(linkedUid = null, updateLinkedUid = true),
                    actorUid = currentUid,
                )
            }
        }
        personRepository.createPerson(
            moveId = moveId,
            personId = newId,
            name = name,
            initials = initials,
            color = color,
            linkedUid = if (linkToMe) currentUid else null,
            actorUid = currentUid,
        )
        localState.value.openFormDraft?.let { current ->
            persistDraft(current.copy(assignedPersonId = newId))
        }
        return newId
    }

    fun saveTaskForm() {
        val currentDraft = localState.value.openFormDraft ?: return
        if (role.isHelper) {
            val editingId = currentDraft.editingTaskId ?: return
            taskRepository.updateTask(
                moveId = moveId,
                taskId = editingId,
                updates = TaskFieldUpdates(
                    status = currentDraft.status,
                    subtasks = currentDraft.subtasks,
                ),
                actorUid = currentUid,
            )
            val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
            savedStateHandle[KEY_FORM_BUNDLE] = null
            localState.update { it.copy(openFormDraft = null, saveFeedbackRes = feedback) }
            return
        }
        val validated = currentDraft.validated()
        if (validated.titleErrorRes != null) {
            persistDraft(validated)
            return
        }

        val finalDraft = if (validated.newSubtaskInput.isNotBlank()) {
            validated.withAddedSubtask()
        } else {
            validated
        }
        val trimmedTitle = finalDraft.title.trim()
        val editingId = finalDraft.editingTaskId

        if (editingId == null) {
            taskRepository.createTask(
                moveId = moveId,
                taskId = Ids.newId(),
                phaseId = finalDraft.phaseId,
                title = trimmedTitle,
                description = finalDraft.description,
                status = finalDraft.status,
                priority = finalDraft.priority,
                dueOffsetDays = finalDraft.dueOffsetDays,
                dueDate = finalDraft.dueDate,
                dueSource = finalDraft.dueSource,
                assignedPersonId = finalDraft.assignedPersonId,
                subtasks = finalDraft.subtasks,
                actorUid = currentUid,
            )
        } else {
            taskRepository.updateTask(
                moveId = moveId,
                taskId = editingId,
                updates = TaskFieldUpdates(
                    phaseId = finalDraft.phaseId,
                    title = trimmedTitle,
                    description = finalDraft.description,
                    status = finalDraft.status,
                    priority = finalDraft.priority,
                    dueDate = finalDraft.dueDate,
                    updateDueDate = true,
                    dueSource = finalDraft.dueSource,
                    assignedPersonId = finalDraft.assignedPersonId,
                    updateAssignedPersonId = true,
                    subtasks = finalDraft.subtasks,
                ),
                actorUid = currentUid,
            )
        }

        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        savedStateHandle[KEY_FORM_BUNDLE] = null
        localState.update { it.copy(openFormDraft = null, saveFeedbackRes = feedback) }
    }

    fun deleteOpenTask() {
        if (role.isHelper) return
        val editingId = localState.value.openFormDraft?.editingTaskId ?: return
        val existingTask = latestTasks.value.firstOrNull { it.id == editingId } ?: return
        taskRepository.deleteTask(moveId = moveId, taskId = editingId)
        savedStateHandle[KEY_FORM_BUNDLE] = null
        localState.update {
            it.copy(
                openFormDraft = null,
                pendingUndo = PlanUndoAction.TaskDeleted(
                    eventId = Ids.newId(),
                    deletedTask = existingTask,
                ),
            )
        }
    }

    fun undoPendingAction() {
        when (val undo = localState.value.pendingUndo) {
            is PlanUndoAction.TaskDeleted -> {
                taskRepository.recreateTask(
                    moveId = moveId,
                    task = undo.deletedTask,
                    actorUid = currentUid,
                )
            }
            is PlanUndoAction.DatesRecomputed -> {
                taskRepository.applyDateUpdatesBatch(
                    moveId = moveId,
                    updates = undo.reverseUpdates,
                    dueSourceOverride = null,
                    actorUid = currentUid,
                )
            }
            is PlanUndoAction.CatchUpApplied -> {
                taskRepository.applyDateUpdatesBatch(
                    moveId = moveId,
                    updates = undo.reverseUpdates,
                    dueSourceOverride = DueSource.TEMPLATE,
                    actorUid = currentUid,
                )
            }
            null -> Unit
        }
        localState.update { it.copy(pendingUndo = null) }
    }

    fun clearPendingUndo() {
        localState.update { it.copy(pendingUndo = null) }
    }

    fun clearSaveFeedback() {
        localState.update { it.copy(saveFeedbackRes = null) }
    }

    companion object {
        private const val KEY_VIEW_MODE = "plan_view_mode"
        private const val KEY_SEARCH = "plan_search"
        private const val KEY_STATUS_FILTER = "plan_status_filter"
        private const val KEY_PERSON_FILTER = "plan_person_filter"
        private const val KEY_FORM_BUNDLE = "plan_form_bundle"
        private const val CATCH_UP_MIN_BULK_OVERDUE = 3
        private const val CATCH_UP_CLOSE_DAYS = 14L

        fun factory(
            moveId: String,
            currentUid: String,
            clock: Clock,
            moveRepository: MoveRepository,
            taskRepository: TaskRepository,
            personRepository: PersonRepository,
            networkMonitor: NetworkMonitor,
            role: MoveRole = MoveRole.MEMBER,
            boxRepository: BoxRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return PlanViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    clock = clock,
                    moveRepository = moveRepository,
                    taskRepository = taskRepository,
                    personRepository = personRepository,
                    networkMonitor = networkMonitor,
                    role = role,
                    boxRepository = boxRepository,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
