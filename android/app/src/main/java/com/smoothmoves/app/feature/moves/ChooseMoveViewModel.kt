package com.smoothmoves.app.feature.moves

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.MoveSummaryItem
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.RosterSlotSpec
import com.smoothmoves.app.data.session.UnclaimedRosterOption
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.JoinCodeType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class RosterDraftItem(
    val id: String,
    val name: String,
    val initials: String,
    val color: ColorKey,
)

data class PendingRosterClaim(
    val normalisedCode: String,
    val moveName: String,
    val options: List<UnclaimedRosterOption>,
    val takenMemberInitials: List<String> = emptyList(),
    val suggestedInitials: String? = null,
    val newMemberName: String = "",
    val newMemberInitials: String = "",
    @param:StringRes val newMemberErrorRes: Int? = null,
) {
    val orderedOptions: List<UnclaimedRosterOption>
        get() {
            val cleanSuggested = suggestedInitials?.trim()?.uppercase(Locale.ROOT)
            if (cleanSuggested.isNullOrEmpty()) return options
            val (matching, others) = options.partition {
                it.initials.equals(cleanSuggested, ignoreCase = true)
            }
            return matching + others
        }
}

data class ChooseMoveUiState(
    val moves: List<MoveSummaryItem> = emptyList(),
    val isOnline: Boolean = true,
    val createName: String = "",
    val createMoveDate: String? = null,
    val rosterDraftItems: List<RosterDraftItem> = emptyList(),
    val rosterNameInput: String = "",
    val rosterInitialsInput: String = "",
    val joinCodeInput: String = "",
    val pendingRosterClaim: PendingRosterClaim? = null,
    val isSubmitting: Boolean = false,
    @param:StringRes val createNameErrorRes: Int? = null,
    @param:StringRes val rosterErrorRes: Int? = null,
    @param:StringRes val joinCodeErrorRes: Int? = null,
    @param:StringRes val bannerErrorRes: Int? = null,
)

class ChooseMoveViewModel(
    private val functionsClient: FunctionsClient,
    networkMonitor: NetworkMonitor,
    private val onSelectMove: suspend (String) -> Unit,
    private val onSignOut: suspend () -> Unit,
    private val creatorInitialsProvider: () -> String? = { null },
    private val creatorNameProvider: () -> String? = { null },
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class Draft(
        val createName: String,
        val createMoveDate: String?,
        val rosterDraftItems: List<RosterDraftItem> = emptyList(),
        val rosterNameInput: String = "",
        val rosterInitialsInput: String = "",
        val rosterInitialsManuallyEdited: Boolean = false,
        val joinCodeInput: String,
        val pendingRosterClaim: PendingRosterClaim? = null,
        val isSubmitting: Boolean = false,
        val createNameErrorRes: Int? = null,
        val rosterErrorRes: Int? = null,
        val joinCodeErrorRes: Int? = null,
        val bannerErrorRes: Int? = null,
    )

    private val movesFlow = MutableStateFlow<List<MoveSummaryItem>>(emptyList())
    private val draft = MutableStateFlow(
        Draft(
            createName = savedStateHandle[KEY_CREATE_NAME] ?: "",
            createMoveDate = savedStateHandle[KEY_CREATE_DATE],
            joinCodeInput = savedStateHandle[KEY_JOIN_CODE] ?: "",
        ),
    )

    val uiState: StateFlow<ChooseMoveUiState> = combine(
        movesFlow,
        networkMonitor.isOnline,
        draft,
    ) { moves, online, form ->
        ChooseMoveUiState(
            moves = moves,
            isOnline = online,
            createName = form.createName,
            createMoveDate = form.createMoveDate,
            rosterDraftItems = form.rosterDraftItems,
            rosterNameInput = form.rosterNameInput,
            rosterInitialsInput = form.rosterInitialsInput,
            joinCodeInput = form.joinCodeInput,
            pendingRosterClaim = form.pendingRosterClaim,
            isSubmitting = form.isSubmitting,
            createNameErrorRes = form.createNameErrorRes,
            rosterErrorRes = form.rosterErrorRes,
            joinCodeErrorRes = form.joinCodeErrorRes,
            bannerErrorRes = form.bannerErrorRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ChooseMoveUiState(
            isOnline = networkMonitor.isOnline.value,
            createName = draft.value.createName,
            createMoveDate = draft.value.createMoveDate,
            joinCodeInput = draft.value.joinCodeInput,
        ),
    )

    fun updateAvailableMoves(moves: List<MoveSummaryItem>) {
        movesFlow.value = moves
    }

    fun onCreateNameChange(value: String) {
        savedStateHandle[KEY_CREATE_NAME] = value
        draft.update { it.copy(createName = value, createNameErrorRes = null, bannerErrorRes = null) }
    }

    fun onCreateDateSelected(isoDate: String?) {
        val validDate = isoDate?.takeIf { DateMath.isValidIsoDate(it) }
        savedStateHandle[KEY_CREATE_DATE] = validDate
        draft.update { it.copy(createMoveDate = validDate) }
    }

    fun onRosterNameChange(value: String) {
        draft.update { current ->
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

    fun onRosterInitialsChange(value: String) {
        val cleaned = value.uppercase(Locale.ROOT).filter { it in 'A'..'Z' }.take(Codes.MAX_INITIALS_LENGTH)
        draft.update {
            it.copy(
                rosterInitialsInput = cleaned,
                rosterInitialsManuallyEdited = cleaned.isNotEmpty(),
                rosterErrorRes = null,
            )
        }
    }

    fun addRosterDraftMember(): Boolean {
        val current = draft.value
        val trimmedName = current.rosterNameInput.trim()
        if (trimmedName.isEmpty()) {
            draft.update { it.copy(rosterErrorRes = R.string.error_name_required) }
            return false
        }
        val cleanInitials = Codes.normaliseInitials(
            current.rosterInitialsInput.ifBlank { Codes.deriveInitials(trimmedName) },
        )
        if (cleanInitials == null) {
            draft.update { it.copy(rosterErrorRes = R.string.error_initials_letters_only) }
            return false
        }
        val ownerInitials = creatorInitialsProvider()?.let(Codes::normaliseInitials)
        val takenInitials = buildSet {
            if (ownerInitials != null) add(ownerInitials)
            current.rosterDraftItems.forEach { add(it.initials) }
        }
        if (cleanInitials in takenInitials) {
            draft.update { it.copy(rosterErrorRes = R.string.error_duplicate_initials) }
            return false
        }
        val nextColor = ColorKey.nextPersonColor(current.rosterDraftItems.map { it.color })
        val added = RosterDraftItem(
            id = Ids.newId(),
            name = trimmedName,
            initials = cleanInitials,
            color = nextColor,
        )
        draft.update {
            it.copy(
                rosterDraftItems = it.rosterDraftItems + added,
                rosterNameInput = "",
                rosterInitialsInput = "",
                rosterInitialsManuallyEdited = false,
                rosterErrorRes = null,
            )
        }
        return true
    }

    fun removeRosterDraftMember(id: String) {
        draft.update {
            it.copy(
                rosterDraftItems = it.rosterDraftItems.filterNot { item -> item.id == id },
                rosterErrorRes = null,
            )
        }
    }

    fun onJoinCodeChange(raw: String) {
        val formatted = formatLiveJoinInput(raw)
        savedStateHandle[KEY_JOIN_CODE] = formatted
        draft.update { it.copy(joinCodeInput = formatted, joinCodeErrorRes = null, bannerErrorRes = null) }
    }

    fun applyPendingSignupJoinCode(normalisedCode: String) {
        if (normalisedCode.isBlank()) return
        onJoinCodeChange(normalisedCode)
        submitJoinMove()
    }

    fun dismissRosterClaimDialog() {
        draft.update { it.copy(pendingRosterClaim = null) }
    }

    fun onClaimNewMemberNameChange(value: String) {
        val capped = value.take(60)
        draft.update { current ->
            val claim = current.pendingRosterClaim ?: return@update current
            current.copy(
                pendingRosterClaim = claim.copy(
                    newMemberName = capped,
                    newMemberErrorRes = null,
                ),
            )
        }
    }

    fun onClaimNewMemberInitialsChange(value: String) {
        val cleaned = value.uppercase(Locale.ROOT).filter { it in 'A'..'Z' }.take(Codes.MAX_INITIALS_LENGTH)
        draft.update { current ->
            val claim = current.pendingRosterClaim ?: return@update current
            current.copy(
                pendingRosterClaim = claim.copy(
                    newMemberInitials = cleaned,
                    newMemberErrorRes = null,
                ),
            )
        }
    }

    fun openExistingMove(moveId: String) {
        if (draft.value.isSubmitting) return
        viewModelScope.launch {
            onSelectMove(moveId)
        }
    }

    fun submitCreateMove() {
        val initialCurrent = draft.value
        if (initialCurrent.isSubmitting) return
        val trimmedName = initialCurrent.createName.trim()
        if (trimmedName.length !in 1..MAX_MOVE_NAME_LENGTH) {
            draft.update { it.copy(createNameErrorRes = R.string.error_move_name_invalid) }
            return
        }
        if (initialCurrent.rosterNameInput.trim().isNotEmpty()) {
            if (!addRosterDraftMember()) return
        }
        val current = draft.value
        val creatorInitials = creatorInitialsProvider()?.let(Codes::normaliseInitials)
        val rosterSpecs = current.rosterDraftItems.map { item ->
            RosterSlotSpec(
                name = item.name,
                initials = item.initials,
                color = item.color,
            )
        }

        draft.update { it.copy(isSubmitting = true, bannerErrorRes = null) }
        viewModelScope.launch {
            when (
                val res = functionsClient.createMove(
                    name = trimmedName,
                    moveDate = current.createMoveDate,
                    creatorInitials = creatorInitials,
                    roster = rosterSpecs,
                )
            ) {
                is AppResult.Success -> {
                    savedStateHandle[KEY_CREATE_NAME] = ""
                    savedStateHandle[KEY_CREATE_DATE] = null
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            createName = "",
                            createMoveDate = null,
                            rosterDraftItems = emptyList(),
                            rosterNameInput = "",
                            rosterInitialsInput = "",
                        )
                    }
                    onSelectMove(res.value.moveId)
                }
                is AppResult.Failure -> {
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            bannerErrorRes = mapFunctionErrorToRes(res.error),
                        )
                    }
                }
            }
        }
    }

    fun submitJoinMove() {
        val current = draft.value
        if (current.isSubmitting) return
        val normalised = Codes.normalise(current.joinCodeInput, Codes.JOIN_CODE_LENGTH)
        if (normalised == null) {
            draft.update { it.copy(joinCodeErrorRes = R.string.error_join_code_format) }
            return
        }

        draft.update { it.copy(isSubmitting = true, bannerErrorRes = null) }
        viewModelScope.launch {
            when (val inspected = functionsClient.inspectJoinCode(normalised)) {
                is AppResult.Success -> {
                    val info = inspected.value
                    if (info.alreadyJoinedRole != null) {
                        savedStateHandle[KEY_JOIN_CODE] = ""
                        draft.update { it.copy(isSubmitting = false, joinCodeInput = "") }
                        onSelectMove(info.moveId)
                        return@launch
                    }
                    when (info.codeType) {
                        JoinCodeType.MEMBER_ROSTER -> {
                            val defaultName = creatorNameProvider()?.trim().orEmpty()
                            val defaultInit = creatorInitialsProvider()?.let(Codes::normaliseInitials)
                                ?: defaultName.takeIf { it.isNotEmpty() }?.let { Codes.deriveInitials(it) }
                                ?: ""
                            draft.update {
                                it.copy(
                                    isSubmitting = false,
                                    pendingRosterClaim = PendingRosterClaim(
                                        normalisedCode = normalised,
                                        moveName = info.moveName,
                                        options = info.unclaimedRoster,
                                        takenMemberInitials = info.takenMemberInitials,
                                        suggestedInitials = defaultInit,
                                        newMemberName = defaultName,
                                        newMemberInitials = defaultInit,
                                    ),
                                )
                            }
                        }
                        JoinCodeType.HELPER -> {
                            completeJoinMoveCall(normalised, rosterId = null)
                        }
                    }
                }
                is AppResult.Failure -> {
                    val isCodeError = inspected.error == FunctionError.INVALID_OR_EXPIRED_CODE
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            joinCodeErrorRes = if (isCodeError) R.string.error_join_code_invalid else null,
                            bannerErrorRes = if (!isCodeError) mapFunctionErrorToRes(inspected.error) else null,
                        )
                    }
                }
            }
        }
    }

    fun claimRosterMember(rosterId: String) {
        val claim = draft.value.pendingRosterClaim ?: return
        if (draft.value.isSubmitting) return
        draft.update { it.copy(isSubmitting = true, bannerErrorRes = null) }
        viewModelScope.launch {
            completeJoinMoveCall(claim.normalisedCode, rosterId = rosterId)
        }
    }

    fun confirmJoinAsNewMember() {
        val claim = draft.value.pendingRosterClaim ?: return
        if (draft.value.isSubmitting) return
        val cleanName = claim.newMemberName.trim()
        if (cleanName.length !in 1..60) {
            draft.update {
                it.copy(pendingRosterClaim = claim.copy(newMemberErrorRes = R.string.error_name_required))
            }
            return
        }
        val cleanInit = Codes.normaliseInitials(
            claim.newMemberInitials.ifBlank { Codes.deriveInitials(cleanName) },
        )
        if (cleanInit == null) {
            draft.update {
                it.copy(pendingRosterClaim = claim.copy(newMemberErrorRes = R.string.error_initials_letters_only))
            }
            return
        }
        if (claim.takenMemberInitials.any { it.equals(cleanInit, ignoreCase = true) }) {
            draft.update {
                it.copy(pendingRosterClaim = claim.copy(newMemberErrorRes = R.string.error_member_initials_taken))
            }
            return
        }

        draft.update { it.copy(isSubmitting = true, bannerErrorRes = null) }
        viewModelScope.launch {
            completeJoinMoveCall(
                normalised = claim.normalisedCode,
                rosterId = null,
                joinAsNewMember = true,
                memberName = cleanName,
                memberInitials = cleanInit,
            )
        }
    }

    private suspend fun completeJoinMoveCall(
        normalised: String,
        rosterId: String?,
        joinAsNewMember: Boolean = false,
        memberName: String? = null,
        memberInitials: String? = null,
    ) {
        when (
            val res = functionsClient.joinMove(
                normalisedCode = normalised,
                rosterId = rosterId,
                joinAsNewMember = joinAsNewMember,
                memberName = memberName,
                memberInitials = memberInitials,
            )
        ) {
            is AppResult.Success -> {
                savedStateHandle[KEY_JOIN_CODE] = ""
                draft.update { it.copy(isSubmitting = false, joinCodeInput = "", pendingRosterClaim = null) }
                onSelectMove(res.value)
            }
            is AppResult.Failure -> {
                if (res.error == FunctionError.ALREADY_EXISTS && draft.value.pendingRosterClaim != null) {
                    draft.update { current ->
                        current.copy(
                            isSubmitting = false,
                            pendingRosterClaim = current.pendingRosterClaim?.copy(
                                newMemberErrorRes = R.string.error_member_initials_taken,
                            ),
                        )
                    }
                } else {
                    val isCodeError = res.error == FunctionError.INVALID_OR_EXPIRED_CODE
                    draft.update {
                        it.copy(
                            isSubmitting = false,
                            pendingRosterClaim = null,
                            joinCodeErrorRes = if (isCodeError) R.string.error_join_code_invalid else null,
                            bannerErrorRes = if (!isCodeError) mapFunctionErrorToRes(res.error) else null,
                        )
                    }
                }
            }
        }
    }

    fun signOut() {
        if (draft.value.isSubmitting) return
        draft.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            onSignOut()
            draft.update { it.copy(isSubmitting = false) }
        }
    }

    companion object {
        private const val KEY_CREATE_NAME = "choose_create_name"
        private const val KEY_CREATE_DATE = "choose_create_date"
        private const val KEY_JOIN_CODE = "choose_join_code"
        const val MAX_MOVE_NAME_LENGTH = 80

        internal fun formatLiveJoinInput(raw: String): String {
            val cleaned = buildString {
                for (ch in raw.uppercase(Locale.ROOT)) {
                    when {
                        ch == ' ' || ch == '-' -> Unit
                        ch == 'O' -> append('0')
                        ch == 'I' || ch == 'L' -> append('1')
                        ch.isLetterOrDigit() -> append(ch)
                    }
                    if (length == Codes.JOIN_CODE_LENGTH) break
                }
            }
            return if (cleaned.length > 5) {
                "${cleaned.substring(0, 5)}-${cleaned.substring(5)}"
            } else {
                cleaned
            }
        }

        @StringRes
        internal fun mapFunctionErrorToRes(error: FunctionError): Int = when (error) {
            FunctionError.OFFLINE -> R.string.error_network_required
            FunctionError.INVALID_ARGUMENT -> R.string.error_move_name_invalid
            FunctionError.INVALID_OR_EXPIRED_CODE -> R.string.error_join_code_invalid
            FunctionError.RESOURCE_EXHAUSTED -> R.string.error_move_limit_reached
            FunctionError.MOVE_FULL_OR_PRECONDITION -> R.string.error_move_full
            FunctionError.OWNER_CANNOT_LEAVE -> R.string.error_owner_cannot_leave
            FunctionError.REAUTH_REQUIRED -> R.string.error_auth_reauth_required
            FunctionError.ALREADY_EXISTS -> R.string.error_member_initials_taken
            FunctionError.PERMISSION_DENIED,
            FunctionError.UNAUTHENTICATED,
            FunctionError.NOT_CONFIGURED,
            FunctionError.UNKNOWN,
            -> R.string.error_function_generic
        }

        fun factory(
            functionsClient: FunctionsClient,
            networkMonitor: NetworkMonitor,
            onSelectMove: suspend (String) -> Unit,
            onSignOut: suspend () -> Unit,
            creatorInitialsProvider: () -> String? = { null },
            creatorNameProvider: () -> String? = { null },
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return ChooseMoveViewModel(
                    functionsClient = functionsClient,
                    networkMonitor = networkMonitor,
                    onSelectMove = onSelectMove,
                    onSignOut = onSignOut,
                    creatorInitialsProvider = creatorInitialsProvider,
                    creatorNameProvider = creatorNameProvider,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
