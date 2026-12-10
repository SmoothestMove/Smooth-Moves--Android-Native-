package com.smoothmoves.app.feature.dashboard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.core.MoveCountdown
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivityKind
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.BoxesProgress
import com.smoothmoves.app.domain.rules.BudgetState
import com.smoothmoves.app.domain.rules.BudgetSummary
import com.smoothmoves.app.domain.rules.BudgetThresholdState
import com.smoothmoves.app.domain.rules.MilestoneProgress
import com.smoothmoves.app.domain.rules.PersonProgressSlice
import com.smoothmoves.app.domain.rules.PlannerDateBucket
import com.smoothmoves.app.domain.rules.PlannerDates
import com.smoothmoves.app.domain.rules.PlannerViews
import com.smoothmoves.app.domain.rules.SpaceProgressSlice
import com.smoothmoves.app.domain.rules.StatusRules
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import com.smoothmoves.app.feature.plan.PendingDateRecompute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

data class RemovedUnusedLabelsUndo(
    val eventId: String,
    val deletedBoxes: List<Box>,
)

data class DashboardDatesUndo(
    val eventId: String,
    val reverseUpdates: List<TaskDueUpdate>,
    val updatedCount: Int,
)

sealed interface DashboardCriticalEvent {
    val key: String

    data class MoveDateChanged(
        override val key: String,
        val previousMoveDate: String?,
        val newMoveDate: String?,
    ) : DashboardCriticalEvent

    data class OverdueTask(
        override val key: String,
        val taskId: String,
        val title: String,
        val dueDate: String,
    ) : DashboardCriticalEvent
}

data class DashboardUiState(
    val role: MoveRole = MoveRole.MEMBER,
    val move: Move? = null,
    val today: LocalDate = LocalDate.of(2027, 1, 1),
    val countdown: MoveCountdown = MoveCountdown.Unset,
    val totalBoxesCount: Int = 0,
    val linkedMePerson: Person? = null,
    val filterMyBoxesOnly: Boolean = false,
    val progress: BoxesProgress = BoxesProgress.Empty,
    val unusedPreparedBoxesCount: Int = 0,
    val showRemoveUnusedConfirm: Boolean = false,
    val pendingUnusedLabelsUndo: RemovedUnusedLabelsUndo? = null,
    val pendingDateRecompute: PendingDateRecompute? = null,
    val pendingDatesUndo: DashboardDatesUndo? = null,
    val showPersonBreakdown: Boolean = false,
    val showSpaceBreakdown: Boolean = false,
    val personBreakdown: List<PersonProgressSlice> = emptyList(),
    val spaceBreakdown: List<SpaceProgressSlice> = emptyList(),
    val criticalEvents: List<DashboardCriticalEvent> = emptyList(),
    val recentActivity: List<ActivityEntry> = emptyList(),
    val membersByUid: Map<String, Member> = emptyMap(),
    val budgetSummary: BudgetSummary = BudgetSummary(
        budgetTotalMinor = null,
        spentMinor = 0L,
        remainingMinor = null,
        plannedTotalMinor = 0L,
        state = BudgetThresholdState.UNSET,
        usedPercent = null,
        overByMinor = 0L,
    ),
    val currencyCode: String = Money.DEFAULT_CURRENCY,
    val nextTasks: List<Task> = emptyList(),
) {
    val isHelper: Boolean
        get() = role.isHelper
}

class DashboardViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val clock: Clock,
    private val moveRepository: MoveRepository,
    memberRepository: MemberRepository,
    private val boxRepository: BoxRepository,
    personRepository: PersonRepository,
    spaceRepository: SpaceRepository,
    private val taskRepository: TaskRepository,
    budgetRepository: BudgetRepository,
    private val role: MoveRole = MoveRole.MEMBER,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class LocalToggleState(
        val filterMyBoxesOnly: Boolean,
        val showPersonBreakdown: Boolean,
        val showSpaceBreakdown: Boolean,
        val showRemoveUnusedConfirm: Boolean = false,
        val pendingUnusedLabelsUndo: RemovedUnusedLabelsUndo? = null,
        val pendingDateRecompute: PendingDateRecompute? = null,
        val pendingDatesUndo: DashboardDatesUndo? = null,
    )

    private val localState = MutableStateFlow(
        LocalToggleState(
            filterMyBoxesOnly = savedStateHandle[KEY_MY_BOXES] ?: false,
            showPersonBreakdown = savedStateHandle[KEY_SHOW_BY_PERSON] ?: false,
            showSpaceBreakdown = savedStateHandle[KEY_SHOW_BY_SPACE] ?: false,
        ),
    )

    private val latestBoxes = MutableStateFlow<List<Box>>(emptyList())
    private val latestTasks = MutableStateFlow<List<Task>>(emptyList())
    private val repairedEntryIdsByBox = mutableMapOf<String, String>()

    private val boxesAndRosterFlow = combine(
        boxRepository.observeBoxes(moveId),
        boxRepository.observeRecentActivity(moveId, limit = RECENT_ACTIVITY_QUERY_LIMIT),
        personRepository.observePeople(moveId),
        spaceRepository.observeSpaces(moveId),
    ) { boxes, activity, people, spaces ->
        BoxesAndRosterSnapshot(boxes, activity, people, spaces)
    }

    private val planAndBudgetFlow = combine(
        moveRepository.observeMove(moveId),
        memberRepository.observeMembers(moveId),
        taskRepository.observeTasks(moveId),
        if (role.isHelper) flowOf(emptyList()) else budgetRepository.observeCategories(moveId),
        if (role.isHelper) flowOf(emptyList()) else budgetRepository.observeExpenses(moveId),
    ) { move, members, tasks, categories, expenses ->
        PlanAndBudgetSnapshot(move, members, tasks, categories, expenses)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        boxesAndRosterFlow,
        planAndBudgetFlow,
        localState,
    ) { roster, planBudget, local ->
        val boxActivityOnly = roster.activity.filter { it.kind == ActivityKind.BOX_STATUS }
        latestBoxes.value = roster.boxes
        latestTasks.value = planBudget.tasks
        repairDivergentBoxStatuses(roster.boxes, boxActivityOnly)

        val linkedMe = roster.people.firstOrNull { it.linkedUid == currentUid && !it.isArchived }
        val roleScopedBoxes = if (role.isHelper) {
            roster.boxes.filter { linkedMe != null && it.personId == linkedMe.id }
        } else {
            roster.boxes
        }
        val roleScopedTasks = if (role.isHelper) {
            planBudget.tasks.filter { linkedMe != null && it.assignedPersonId == linkedMe.id }
        } else {
            planBudget.tasks
        }
        val targetBoxes = if (!role.isHelper && local.filterMyBoxesOnly && linkedMe != null) {
            roleScopedBoxes.filter { it.personId == linkedMe.id }
        } else {
            roleScopedBoxes
        }
        val effectiveMyBoxesOnly = !role.isHelper && local.filterMyBoxesOnly && linkedMe != null

        val unusedPrepared = if (role.isHelper) {
            emptyList()
        } else {
            roleScopedBoxes.filter { it.status == BoxStatus.PREPARED }
        }
        val nextTasks = selectDashboardNextTasks(roleScopedTasks, clock)
        val overdueTasks = PlannerViews.groupByDateBucket(roleScopedTasks, clock)[PlannerDateBucket.OVERDUE].orEmpty()
        val latestMoveDateChange = roster.activity.firstOrNull { it.kind == ActivityKind.MOVE_DATE_CHANGED }
        val criticalEvents = buildList {
            if (latestMoveDateChange != null) {
                add(
                    DashboardCriticalEvent.MoveDateChanged(
                        key = "move_date_${latestMoveDateChange.id}",
                        previousMoveDate = latestMoveDateChange.previousMoveDate,
                        newMoveDate = latestMoveDateChange.newMoveDate,
                    ),
                )
            }
            overdueTasks.forEach { task ->
                add(
                    DashboardCriticalEvent.OverdueTask(
                        key = "overdue_${task.id}",
                        taskId = task.id,
                        title = task.title,
                        dueDate = task.dueDate.orEmpty(),
                    ),
                )
            }
        }
        val visibleBoxIds = roleScopedBoxes.map { it.id }.toSet()
        val scopedBoxActivity = if (role.isHelper) {
            boxActivityOnly.filter { it.boxId in visibleBoxIds || it.by == currentUid }
        } else {
            boxActivityOnly
        }
        val budgetSummary = BudgetState.summarize(
            budgetTotalMinor = planBudget.move?.budgetTotalMinor,
            categories = planBudget.categories,
            expenses = planBudget.expenses,
        )

        DashboardUiState(
            role = role,
            move = planBudget.move,
            today = clock.today(),
            countdown = DateMath.countdown(clock, planBudget.move?.moveDate),
            totalBoxesCount = roleScopedBoxes.size,
            linkedMePerson = linkedMe,
            filterMyBoxesOnly = effectiveMyBoxesOnly,
            progress = MilestoneProgress.milestoneProgress(targetBoxes),
            unusedPreparedBoxesCount = unusedPrepared.size,
            showRemoveUnusedConfirm = !role.isHelper && local.showRemoveUnusedConfirm && unusedPrepared.isNotEmpty(),
            pendingUnusedLabelsUndo = local.pendingUnusedLabelsUndo,
            pendingDateRecompute = local.pendingDateRecompute,
            pendingDatesUndo = local.pendingDatesUndo,
            showPersonBreakdown = !role.isHelper && local.showPersonBreakdown,
            showSpaceBreakdown = local.showSpaceBreakdown,
            personBreakdown = if (role.isHelper) emptyList() else MilestoneProgress.byPerson(roleScopedBoxes, roster.people),
            spaceBreakdown = MilestoneProgress.bySpace(roleScopedBoxes, roster.spaces),
            criticalEvents = criticalEvents,
            recentActivity = scopedBoxActivity.take(RECENT_ACTIVITY_DISPLAY_LIMIT),
            membersByUid = planBudget.members.associateBy { it.uid },
            budgetSummary = budgetSummary,
            currencyCode = planBudget.move?.currency ?: Money.DEFAULT_CURRENCY,
            nextTasks = nextTasks,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DashboardUiState(role = role),
    )

    private fun repairDivergentBoxStatuses(
        boxes: List<Box>,
        recentActivity: List<ActivityEntry>,
    ) {
        if (boxes.isEmpty() || recentActivity.isEmpty()) return
        val latestByBoxId = mutableMapOf<String, ActivityEntry>()
        for (entry in recentActivity) {
            if (entry.boxId !in latestByBoxId) {
                latestByBoxId[entry.boxId] = entry
            }
        }
        for (box in boxes) {
            val latestEntry = latestByBoxId[box.id] ?: continue
            val repairTarget = StatusRules.repairTargetStatus(box, latestEntry)
            if (repairTarget != null && repairedEntryIdsByBox[box.id] != latestEntry.id) {
                repairedEntryIdsByBox[box.id] = latestEntry.id
                boxRepository.repairBoxStatus(moveId, box.id, repairTarget, currentUid)
            }
        }
    }

    fun toggleMyBoxesOnly() {
        val next = !localState.value.filterMyBoxesOnly
        savedStateHandle[KEY_MY_BOXES] = next
        localState.update { it.copy(filterMyBoxesOnly = next) }
    }

    fun togglePersonBreakdown() {
        val next = !localState.value.showPersonBreakdown
        savedStateHandle[KEY_SHOW_BY_PERSON] = next
        localState.update { it.copy(showPersonBreakdown = next) }
    }

    fun toggleSpaceBreakdown() {
        val next = !localState.value.showSpaceBreakdown
        savedStateHandle[KEY_SHOW_BY_SPACE] = next
        localState.update { it.copy(showSpaceBreakdown = next) }
    }

    fun requestRemoveUnusedLabels() {
        if (latestBoxes.value.any { it.status == BoxStatus.PREPARED }) {
            localState.update { it.copy(showRemoveUnusedConfirm = true) }
        }
    }

    fun dismissRemoveUnusedLabels() {
        localState.update { it.copy(showRemoveUnusedConfirm = false) }
    }

    fun confirmRemoveUnusedLabels() {
        val unused = latestBoxes.value.filter { it.status == BoxStatus.PREPARED }
        if (unused.isEmpty()) {
            localState.update { it.copy(showRemoveUnusedConfirm = false) }
            return
        }
        boxRepository.deleteBoxesBatch(
            moveId = moveId,
            boxIds = unused.map { it.id },
        )
        localState.update {
            it.copy(
                showRemoveUnusedConfirm = false,
                pendingUnusedLabelsUndo = RemovedUnusedLabelsUndo(
                    eventId = Ids.newId(),
                    deletedBoxes = unused,
                ),
            )
        }
    }

    fun undoRemoveUnusedLabels() {
        val pending = localState.value.pendingUnusedLabelsUndo ?: return
        boxRepository.recreateBoxesBatch(
            moveId = moveId,
            boxes = pending.deletedBoxes,
            actorUid = currentUid,
        )
        localState.update { it.copy(pendingUnusedLabelsUndo = null) }
    }

    fun clearUnusedLabelsUndo() {
        localState.update { it.copy(pendingUnusedLabelsUndo = null) }
    }

    fun onMoveDateSelected(newMoveDate: String?) {
        if (role.isHelper) return
        val previousMoveDate = uiState.value.move?.moveDate
        moveRepository.updateMoveDate(moveId = moveId, moveDate = newMoveDate, actorUid = currentUid)
        if (previousMoveDate != newMoveDate) {
            boxRepository.recordMoveDateChangedActivity(
                moveId = moveId,
                activityEntryId = Ids.newId(),
                previousMoveDate = previousMoveDate,
                newMoveDate = newMoveDate,
                actorUid = currentUid,
            )
        }
        val recompute = PlannerDates.recompute(latestTasks.value, newMoveDate)
        if (recompute.changedCount > 0) {
            localState.update {
                it.copy(
                    pendingDateRecompute = PendingDateRecompute(
                        targetMoveDate = newMoveDate,
                        updates = recompute.updates,
                    ),
                )
            }
        }
    }

    fun dismissRecomputeTaskDates() {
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
            TaskDueUpdate(taskId = u.taskId, previousDueDate = u.newDueDate, newDueDate = u.previousDueDate)
        }
        localState.update {
            it.copy(
                pendingDateRecompute = null,
                pendingDatesUndo = DashboardDatesUndo(
                    eventId = Ids.newId(),
                    reverseUpdates = reverse,
                    updatedCount = pending.count,
                ),
            )
        }
    }

    fun undoRecomputedDates() {
        val undo = localState.value.pendingDatesUndo ?: return
        taskRepository.applyDateUpdatesBatch(
            moveId = moveId,
            updates = undo.reverseUpdates,
            dueSourceOverride = null,
            actorUid = currentUid,
        )
        localState.update { it.copy(pendingDatesUndo = null) }
    }

    fun clearDatesUndo() {
        localState.update { it.copy(pendingDatesUndo = null) }
    }

    fun toggleTaskCompleted(task: Task) {
        val targetStatus = if (task.status == TaskStatus.DONE) {
            TaskStatus.TODO
        } else {
            TaskStatus.DONE
        }
        taskRepository.updateTask(
            moveId = moveId,
            taskId = task.id,
            updates = TaskFieldUpdates(status = targetStatus),
            actorUid = currentUid,
        )
    }

    private data class BoxesAndRosterSnapshot(
        val boxes: List<Box>,
        val activity: List<ActivityEntry>,
        val people: List<Person>,
        val spaces: List<Space>,
    )

    private data class PlanAndBudgetSnapshot(
        val move: Move?,
        val members: List<Member>,
        val tasks: List<Task>,
        val categories: List<com.smoothmoves.app.domain.model.Category>,
        val expenses: List<com.smoothmoves.app.domain.model.Expense>,
    )

    companion object {
        private const val KEY_MY_BOXES = "dashboard_my_boxes_only"
        private const val KEY_SHOW_BY_PERSON = "dashboard_show_by_person"
        private const val KEY_SHOW_BY_SPACE = "dashboard_show_by_space"
        private const val RECENT_ACTIVITY_QUERY_LIMIT = 50
        internal const val RECENT_ACTIVITY_DISPLAY_LIMIT = 5
        private const val UPCOMING_DUE_LIMIT = 3

        internal fun selectDashboardNextTasks(
            tasks: List<Task>,
            clock: Clock,
        ): List<Task> {
            val grouped = PlannerViews.groupByDateBucket(tasks, clock)
            val overdue = grouped[PlannerDateBucket.OVERDUE].orEmpty()
            val upcomingDated = (
                grouped[PlannerDateBucket.TODAY].orEmpty() +
                    grouped[PlannerDateBucket.THIS_WEEK].orEmpty() +
                    grouped[PlannerDateBucket.NEXT_TWO_WEEKS].orEmpty() +
                    grouped[PlannerDateBucket.LATER].orEmpty()
                ).take(UPCOMING_DUE_LIMIT)
            return overdue + upcomingDated
        }

        fun factory(
            moveId: String,
            currentUid: String,
            clock: Clock,
            moveRepository: MoveRepository,
            memberRepository: MemberRepository,
            boxRepository: BoxRepository,
            personRepository: PersonRepository,
            spaceRepository: SpaceRepository,
            taskRepository: TaskRepository,
            budgetRepository: BudgetRepository,
            role: MoveRole = MoveRole.MEMBER,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return DashboardViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    clock = clock,
                    moveRepository = moveRepository,
                    memberRepository = memberRepository,
                    boxRepository = boxRepository,
                    personRepository = personRepository,
                    spaceRepository = spaceRepository,
                    taskRepository = taskRepository,
                    budgetRepository = budgetRepository,
                    role = role,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
