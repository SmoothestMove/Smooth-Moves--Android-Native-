package com.smoothmoves.app.feature.moves

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.core.MoneyParseError
import com.smoothmoves.app.core.SystemClock
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.RosterManageAction
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.RosterMember
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.rules.PlannerDates
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import com.smoothmoves.app.feature.plan.PendingDateRecompute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset

data class SettingsDatesUndo(
    val eventId: String,
    val reverseUpdates: List<TaskDueUpdate>,
    val updatedCount: Int,
)

data class MoveSettingsUiState(
    val moveId: String,
    val currentUid: String,
    val today: LocalDate = LocalDate.of(2027, 1, 1),
    val role: MoveRole = MoveRole.MEMBER,
    val move: Move? = null,
    val editedName: String = "",
    val members: List<Member> = emptyList(),
    val roster: List<RosterMember> = emptyList(),
    val rosterNameInput: String = "",
    val rosterInitialsInput: String = "",
    @param:StringRes val rosterErrorRes: Int? = null,
    val formattedMemberCode: String? = null,
    val memberCodeExpiresDate: String? = null,
    val formattedHelperCode: String? = null,
    val helperCodeExpiresDate: String? = null,
    val isOnline: Boolean = true,
    val isSubmitting: Boolean = false,
    val hasMultipleMoves: Boolean = false,
    val rotateCodeTargetType: JoinCodeType? = null,
    val memberPendingRemoval: Member? = null,
    val showLeaveConfirm: Boolean = false,
    val showDeleteMoveDialog: Boolean = false,
    val deleteConfirmationInput: String = "",
    val showBudgetTotalDialog: Boolean = false,
    val budgetTotalInput: String = "",
    val budgetTotalError: MoneyParseError? = null,
    val pendingDateRecompute: PendingDateRecompute? = null,
    val pendingDatesUndo: SettingsDatesUndo? = null,
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val messageRes: Int? = null,
    val isErrorMessage: Boolean = false,
) {
    val isOwner: Boolean
        get() = role == MoveRole.OWNER || move?.ownerUid == currentUid

    val isFullMember: Boolean
        get() = isOwner || role == MoveRole.MEMBER

    val formattedJoinCode: String?
        get() = formattedMemberCode

    val joinCodeExpiresDate: String?
        get() = memberCodeExpiresDate

    val showRotateCodeConfirm: Boolean
        get() = rotateCodeTargetType != null

    val canConfirmDeleteMove: Boolean
        get() {
            val expected = move?.name?.trim().orEmpty()
            return expected.isNotEmpty() && deleteConfirmationInput.trim() == expected
        }
}

class MoveSettingsViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val initialRole: MoveRole,
    private val hasMultipleMoves: Boolean,
    private val moveRepository: MoveRepository,
    memberRepository: MemberRepository,
    private val functionsClient: FunctionsClient,
    private val networkMonitor: NetworkMonitor,
    private val onSwitchMove: suspend () -> Unit,
    private val onMoveExited: suspend (String) -> Unit,
    private val clock: Clock = SystemClock,
    private val taskRepository: TaskRepository? = null,
    private val boxRepository: BoxRepository? = null,
) : ViewModel() {

    private data class LocalState(
        val editedName: String? = null,
        val rosterNameInput: String = "",
        val rosterInitialsInput: String = "",
        val rosterInitialsManuallyEdited: Boolean = false,
        val rosterErrorRes: Int? = null,
        val isSubmitting: Boolean = false,
        val rotateCodeTargetType: JoinCodeType? = null,
        val memberPendingRemoval: Member? = null,
        val showLeaveConfirm: Boolean = false,
        val showDeleteMoveDialog: Boolean = false,
        val deleteConfirmationInput: String = "",
        val showBudgetTotalDialog: Boolean = false,
        val budgetTotalInput: String = "",
        val budgetTotalError: MoneyParseError? = null,
        val pendingDateRecompute: PendingDateRecompute? = null,
        val pendingDatesUndo: SettingsDatesUndo? = null,
        val nameErrorRes: Int? = null,
        val messageRes: Int? = null,
        val isErrorMessage: Boolean = false,
        val rotatedMemberCodeOverride: String? = null,
        val rotatedHelperCodeOverride: String? = null,
    )

    private val localState = MutableStateFlow(LocalState())
    private val latestTasks = MutableStateFlow<List<Task>>(emptyList())

    init {
        taskRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeTasks(moveId).collect { latestTasks.value = it }
            }
        }
    }

    val uiState: StateFlow<MoveSettingsUiState> = combine(
        combine(
            moveRepository.observeMove(moveId),
            memberRepository.observeMembers(moveId),
            memberRepository.observeRoster(moveId),
            moveRepository.observeJoinCode(moveId),
        ) { move, members, roster, joinInfo ->
            MoveMembershipSnapshot(move, members, roster, joinInfo)
        },
        networkMonitor.isOnline,
        localState,
    ) { snap, online, local ->
        val effectiveMemberCode = local.rotatedMemberCodeOverride ?: snap.joinInfo?.memberCode
        val effectiveHelperCode = local.rotatedHelperCodeOverride ?: snap.joinInfo?.helperCode
        val formattedMemberCode = effectiveMemberCode?.let(Codes::formatJoinCode)
        val formattedHelperCode = effectiveHelperCode?.let(Codes::formatJoinCode)
        val memberExpiryIso = snap.joinInfo?.memberCodeExpiresAt?.atZone(ZoneOffset.UTC)?.toLocalDate()?.toString()
        val helperExpiryIso = snap.joinInfo?.helperCodeExpiresAt?.atZone(ZoneOffset.UTC)?.toLocalDate()?.toString()
        val resolvedRole = when {
            snap.move?.ownerUid == currentUid -> MoveRole.OWNER
            else -> snap.members.firstOrNull { it.uid == currentUid }?.role ?: initialRole
        }

        MoveSettingsUiState(
            moveId = moveId,
            currentUid = currentUid,
            today = clock.today(),
            role = resolvedRole,
            move = snap.move,
            editedName = local.editedName ?: snap.move?.name.orEmpty(),
            members = snap.members,
            roster = snap.roster,
            rosterNameInput = local.rosterNameInput,
            rosterInitialsInput = local.rosterInitialsInput,
            rosterErrorRes = local.rosterErrorRes,
            formattedMemberCode = formattedMemberCode,
            memberCodeExpiresDate = memberExpiryIso,
            formattedHelperCode = formattedHelperCode,
            helperCodeExpiresDate = helperExpiryIso,
            isOnline = online,
            isSubmitting = local.isSubmitting,
            hasMultipleMoves = hasMultipleMoves,
            rotateCodeTargetType = local.rotateCodeTargetType,
            memberPendingRemoval = local.memberPendingRemoval,
            showLeaveConfirm = local.showLeaveConfirm,
            showDeleteMoveDialog = local.showDeleteMoveDialog,
            deleteConfirmationInput = local.deleteConfirmationInput,
            showBudgetTotalDialog = local.showBudgetTotalDialog,
            budgetTotalInput = local.budgetTotalInput,
            budgetTotalError = local.budgetTotalError,
            pendingDateRecompute = local.pendingDateRecompute,
            pendingDatesUndo = local.pendingDatesUndo,
            nameErrorRes = local.nameErrorRes,
            messageRes = local.messageRes,
            isErrorMessage = local.isErrorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MoveSettingsUiState(
            moveId = moveId,
            currentUid = currentUid,
            role = initialRole,
            isOnline = networkMonitor.isOnline.value,
            hasMultipleMoves = hasMultipleMoves,
        ),
    )

    private data class MoveMembershipSnapshot(
        val move: Move?,
        val members: List<Member>,
        val roster: List<RosterMember>,
        val joinInfo: JoinCodeInfo?,
    )

    fun onNameChange(value: String) {
        localState.update { it.copy(editedName = value, nameErrorRes = null, messageRes = null) }
    }

    fun saveMoveName() {
        val name = uiState.value.editedName.trim()
        if (name.length !in 1..ChooseMoveViewModel.MAX_MOVE_NAME_LENGTH) {
            localState.update { it.copy(nameErrorRes = R.string.error_move_name_invalid) }
            return
        }
        moveRepository.updateMoveName(moveId = moveId, name = name, actorUid = currentUid)
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        localState.update { it.copy(editedName = name, messageRes = feedback, isErrorMessage = false) }
    }

    fun updateMoveDate(newMoveDate: String?) {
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
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        val recompute = if (taskRepository != null) {
            PlannerDates.recompute(latestTasks.value, newMoveDate)
        } else {
            null
        }
        if (recompute != null && recompute.changedCount > 0) {
            localState.update {
                it.copy(
                    messageRes = feedback,
                    isErrorMessage = false,
                    pendingDateRecompute = PendingDateRecompute(
                        targetMoveDate = newMoveDate,
                        updates = recompute.updates,
                    ),
                )
            }
        } else {
            localState.update { it.copy(messageRes = feedback, isErrorMessage = false) }
        }
    }

    fun dismissRecomputeTaskDates() {
        localState.update { it.copy(pendingDateRecompute = null) }
    }

    fun confirmRecomputeTaskDates() {
        val pending = localState.value.pendingDateRecompute ?: return
        val repo = taskRepository ?: return
        repo.applyDateUpdatesBatch(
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
                pendingDatesUndo = SettingsDatesUndo(
                    eventId = Ids.newId(),
                    reverseUpdates = reverse,
                    updatedCount = pending.count,
                ),
            )
        }
    }

    fun undoRecomputedDates() {
        val undo = localState.value.pendingDatesUndo ?: return
        taskRepository?.applyDateUpdatesBatch(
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

    fun openBudgetTotalDialog() {
        val move = uiState.value.move
        val currency = move?.currency ?: Money.DEFAULT_CURRENCY
        val currentTotal = move?.budgetTotalMinor
        val formatted = if (currentTotal != null && currentTotal > 0L) {
            Money.formatAmount(currentTotal, currencyCode = currency)
        } else {
            ""
        }
        localState.update {
            it.copy(
                showBudgetTotalDialog = true,
                budgetTotalInput = formatted,
                budgetTotalError = null,
            )
        }
    }

    fun dismissBudgetTotalDialog() {
        localState.update { it.copy(showBudgetTotalDialog = false, budgetTotalError = null) }
    }

    fun onBudgetTotalInputChange(value: String) {
        localState.update { it.copy(budgetTotalInput = value, budgetTotalError = null) }
    }

    fun saveBudgetTotal() {
        val currency = uiState.value.move?.currency ?: Money.DEFAULT_CURRENCY
        when (val res = Money.parse(localState.value.budgetTotalInput, currencyCode = currency, allowZero = false)) {
            is AppResult.Success -> {
                moveRepository.updateBudgetTotal(moveId = moveId, budgetTotalMinor = res.value, actorUid = currentUid)
                val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
                localState.update {
                    it.copy(
                        showBudgetTotalDialog = false,
                        budgetTotalError = null,
                        messageRes = feedback,
                        isErrorMessage = false,
                    )
                }
            }
            is AppResult.Failure -> {
                localState.update { it.copy(budgetTotalError = res.error) }
            }
        }
    }

    fun clearBudgetTotal() {
        moveRepository.updateBudgetTotal(moveId = moveId, budgetTotalMinor = null, actorUid = currentUid)
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        localState.update {
            it.copy(
                showBudgetTotalDialog = false,
                budgetTotalInput = "",
                budgetTotalError = null,
                messageRes = feedback,
                isErrorMessage = false,
            )
        }
    }

    fun requestRotateJoinCode(codeType: JoinCodeType = JoinCodeType.MEMBER_ROSTER) {
        localState.update { it.copy(rotateCodeTargetType = codeType, messageRes = null) }
    }

    fun dismissRotateJoinCode() {
        localState.update { it.copy(rotateCodeTargetType = null) }
    }

    fun confirmRotateJoinCode() {
        val targetType = localState.value.rotateCodeTargetType ?: return
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, rotateCodeTargetType = null) }
        viewModelScope.launch {
            when (val res = functionsClient.rotateJoinCode(moveId, targetType)) {
                is AppResult.Success -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            rotatedMemberCodeOverride = if (targetType == JoinCodeType.MEMBER_ROSTER) {
                                res.value
                            } else {
                                it.rotatedMemberCodeOverride
                            },
                            rotatedHelperCodeOverride = if (targetType == JoinCodeType.HELPER) {
                                res.value
                            } else {
                                it.rotatedHelperCodeOverride
                            },
                            messageRes = R.string.saved_online,
                            isErrorMessage = false,
                        )
                    }
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun onRosterNameInputChange(value: String) {
        localState.update { current ->
            val capped = value.take(60)
            val derived = if (current.rosterInitialsManuallyEdited) {
                current.rosterInitialsInput
            } else {
                Codes.deriveInitials(capped)
            }
            current.copy(
                rosterNameInput = capped,
                rosterInitialsInput = derived,
                rosterErrorRes = null,
            )
        }
    }

    fun onRosterInitialsInputChange(value: String) {
        val cleaned = value.uppercase().filter { it in 'A'..'Z' }.take(Codes.MAX_INITIALS_LENGTH)
        localState.update {
            it.copy(
                rosterInitialsInput = cleaned,
                rosterInitialsManuallyEdited = cleaned.isNotEmpty(),
                rosterErrorRes = null,
            )
        }
    }

    fun addRosterMemberSlot() {
        val current = uiState.value
        if (current.isSubmitting) return
        val trimmedName = current.rosterNameInput.trim()
        if (trimmedName.isEmpty()) {
            localState.update { it.copy(rosterErrorRes = R.string.error_name_required) }
            return
        }
        val cleanInitials = Codes.normaliseInitials(
            current.rosterInitialsInput.ifBlank { Codes.deriveInitials(trimmedName) },
        )
        if (cleanInitials == null) {
            localState.update { it.copy(rosterErrorRes = R.string.error_initials_letters_only) }
            return
        }
        val takenInitials = buildSet {
            current.roster.forEach { add(it.initials.uppercase()) }
            current.members.mapNotNull { it.initials }.forEach { add(it.uppercase()) }
        }
        if (cleanInitials in takenInitials) {
            localState.update { it.copy(rosterErrorRes = R.string.error_duplicate_initials) }
            return
        }
        val nextColor = ColorKey.nextPersonColor(current.roster.map { it.color })
        localState.update { it.copy(isSubmitting = true, rosterErrorRes = null, messageRes = null) }
        viewModelScope.launch {
            when (
                val res = functionsClient.manageRosterSlot(
                    moveId = moveId,
                    action = RosterManageAction.ADD,
                    name = trimmedName,
                    initials = cleanInitials,
                    color = nextColor,
                )
            ) {
                is AppResult.Success -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            rosterNameInput = "",
                            rosterInitialsInput = "",
                            rosterInitialsManuallyEdited = false,
                            messageRes = R.string.saved_online,
                            isErrorMessage = false,
                        )
                    }
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun removeRosterMemberSlot(rosterId: String) {
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, messageRes = null) }
        viewModelScope.launch {
            when (
                val res = functionsClient.manageRosterSlot(
                    moveId = moveId,
                    action = RosterManageAction.REMOVE,
                    rosterId = rosterId,
                )
            ) {
                is AppResult.Success -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = R.string.saved_online,
                            isErrorMessage = false,
                        )
                    }
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun requestRemoveMember(member: Member) {
        if (member.uid == currentUid) return
        localState.update { it.copy(memberPendingRemoval = member, messageRes = null) }
    }

    fun dismissRemoveMember() {
        localState.update { it.copy(memberPendingRemoval = null) }
    }

    fun confirmRemoveMember() {
        val target = localState.value.memberPendingRemoval ?: return
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, memberPendingRemoval = null) }
        viewModelScope.launch {
            when (val res = functionsClient.removeMember(moveId, target.uid)) {
                is AppResult.Success -> {
                    localState.update { it.copy(isSubmitting = false, messageRes = R.string.saved_online, isErrorMessage = false) }
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun requestLeaveMove() {
        localState.update { it.copy(showLeaveConfirm = true, messageRes = null) }
    }

    fun dismissLeaveMove() {
        localState.update { it.copy(showLeaveConfirm = false) }
    }

    fun confirmLeaveMove() {
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, showLeaveConfirm = false) }
        viewModelScope.launch {
            when (val res = functionsClient.leaveMove(moveId)) {
                is AppResult.Success -> {
                    localState.update { it.copy(isSubmitting = false) }
                    onMoveExited(moveId)
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun openDeleteMoveDialog() {
        localState.update { it.copy(showDeleteMoveDialog = true, deleteConfirmationInput = "", messageRes = null) }
    }

    fun onDeleteConfirmationInputChange(value: String) {
        localState.update { it.copy(deleteConfirmationInput = value) }
    }

    fun dismissDeleteMoveDialog() {
        localState.update { it.copy(showDeleteMoveDialog = false, deleteConfirmationInput = "") }
    }

    fun confirmDeleteMove() {
        if (!uiState.value.canConfirmDeleteMove || localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, showDeleteMoveDialog = false) }
        viewModelScope.launch {
            when (val res = functionsClient.deleteMove(moveId)) {
                is AppResult.Success -> {
                    localState.update { it.copy(isSubmitting = false) }
                    onMoveExited(moveId)
                }
                is AppResult.Failure -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            messageRes = ChooseMoveViewModel.mapFunctionErrorToRes(res.error),
                            isErrorMessage = true,
                        )
                    }
                }
            }
        }
    }

    fun switchMove() {
        viewModelScope.launch {
            onSwitchMove()
        }
    }

    companion object {
        fun factory(
            moveId: String,
            currentUid: String,
            initialRole: MoveRole,
            hasMultipleMoves: Boolean,
            moveRepository: MoveRepository,
            memberRepository: MemberRepository,
            functionsClient: FunctionsClient,
            networkMonitor: NetworkMonitor,
            onSwitchMove: suspend () -> Unit,
            onMoveExited: suspend (String) -> Unit,
            clock: Clock = SystemClock,
            taskRepository: TaskRepository? = null,
            boxRepository: BoxRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MoveSettingsViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    initialRole = initialRole,
                    hasMultipleMoves = hasMultipleMoves,
                    moveRepository = moveRepository,
                    memberRepository = memberRepository,
                    functionsClient = functionsClient,
                    networkMonitor = networkMonitor,
                    onSwitchMove = onSwitchMove,
                    onMoveExited = onMoveExited,
                    clock = clock,
                    taskRepository = taskRepository,
                    boxRepository = boxRepository,
                ) as T
            }
        }
    }
}
