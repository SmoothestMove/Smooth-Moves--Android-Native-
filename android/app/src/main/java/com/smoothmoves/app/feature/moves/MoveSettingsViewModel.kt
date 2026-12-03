package com.smoothmoves.app.feature.moves

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneOffset

data class MoveSettingsUiState(
    val moveId: String,
    val currentUid: String,
    val role: MoveRole = MoveRole.MEMBER,
    val move: Move? = null,
    val editedName: String = "",
    val members: List<Member> = emptyList(),
    val formattedJoinCode: String? = null,
    val joinCodeExpiresDate: String? = null,
    val isOnline: Boolean = true,
    val isSubmitting: Boolean = false,
    val hasMultipleMoves: Boolean = false,
    val showRotateCodeConfirm: Boolean = false,
    val memberPendingRemoval: Member? = null,
    val showLeaveConfirm: Boolean = false,
    val showDeleteMoveDialog: Boolean = false,
    val deleteConfirmationInput: String = "",
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val messageRes: Int? = null,
    val isErrorMessage: Boolean = false,
) {
    val isOwner: Boolean
        get() = role == MoveRole.OWNER || move?.ownerUid == currentUid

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
) : ViewModel() {

    private data class LocalState(
        val editedName: String? = null,
        val isSubmitting: Boolean = false,
        val showRotateCodeConfirm: Boolean = false,
        val memberPendingRemoval: Member? = null,
        val showLeaveConfirm: Boolean = false,
        val showDeleteMoveDialog: Boolean = false,
        val deleteConfirmationInput: String = "",
        val nameErrorRes: Int? = null,
        val messageRes: Int? = null,
        val isErrorMessage: Boolean = false,
        val rotatedJoinCodeOverride: String? = null,
    )

    private val localState = MutableStateFlow(LocalState())

    val uiState: StateFlow<MoveSettingsUiState> = combine(
        moveRepository.observeMove(moveId),
        memberRepository.observeMembers(moveId),
        moveRepository.observeJoinCode(moveId),
        networkMonitor.isOnline,
        localState,
    ) { move, members, joinInfo, online, local ->
        val effectiveCode = local.rotatedJoinCodeOverride ?: joinInfo?.code
        val formattedCode = effectiveCode?.let { Codes.formatJoinCode(it) }
        val expiryIso = joinInfo?.expiresAt?.atZone(ZoneOffset.UTC)?.toLocalDate()?.toString()
        val resolvedRole = if (move?.ownerUid == currentUid) MoveRole.OWNER else initialRole

        MoveSettingsUiState(
            moveId = moveId,
            currentUid = currentUid,
            role = resolvedRole,
            move = move,
            editedName = local.editedName ?: move?.name.orEmpty(),
            members = members,
            formattedJoinCode = formattedCode,
            joinCodeExpiresDate = expiryIso,
            isOnline = online,
            isSubmitting = local.isSubmitting,
            hasMultipleMoves = hasMultipleMoves,
            showRotateCodeConfirm = local.showRotateCodeConfirm,
            memberPendingRemoval = local.memberPendingRemoval,
            showLeaveConfirm = local.showLeaveConfirm,
            showDeleteMoveDialog = local.showDeleteMoveDialog,
            deleteConfirmationInput = local.deleteConfirmationInput,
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
        moveRepository.updateMoveDate(moveId = moveId, moveDate = newMoveDate, actorUid = currentUid)
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        localState.update { it.copy(messageRes = feedback, isErrorMessage = false) }
    }

    fun requestRotateJoinCode() {
        localState.update { it.copy(showRotateCodeConfirm = true, messageRes = null) }
    }

    fun dismissRotateJoinCode() {
        localState.update { it.copy(showRotateCodeConfirm = false) }
    }

    fun confirmRotateJoinCode() {
        if (localState.value.isSubmitting) return
        localState.update { it.copy(isSubmitting = true, showRotateCodeConfirm = false) }
        viewModelScope.launch {
            when (val res = functionsClient.rotateJoinCode(moveId)) {
                is AppResult.Success -> {
                    localState.update {
                        it.copy(
                            isSubmitting = false,
                            rotatedJoinCodeOverride = res.value,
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
                ) as T
            }
        }
    }
}
