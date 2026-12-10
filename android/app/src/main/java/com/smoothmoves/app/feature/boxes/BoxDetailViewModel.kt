package com.smoothmoves.app.feature.boxes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.repo.BoxFieldUpdates
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.StatusRules
import com.smoothmoves.app.domain.rules.StatusTransition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingStatusJump(
    val fromStatus: BoxStatus,
    val toStatus: BoxStatus,
)

data class BoxDetailUiState(
    val role: MoveRole = MoveRole.MEMBER,
    val box: Box? = null,
    val isBoxLoaded: Boolean = false,
    val isDuplicateShortCode: Boolean = false,
    val editedName: String = "",
    val editedNotes: String = "",
    val editedStagingLocation: String = "",
    val editedDestinationLocation: String = "",
    val contentsPhotoBase64: String? = null,
    val newItemInput: String = "",
    val people: List<Person> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val membersByUid: Map<String, Member> = emptyMap(),
    val history: List<ActivityEntry> = emptyList(),
    val pendingStatusJump: PendingStatusJump? = null,
    val showNamePromptForAdvance: Boolean = false,
    val advanceNameInput: String = "",
    val showReplaceDuplicateConfirm: Boolean = false,
    val pendingUndo: BoxesUndoAction? = null,
) {
    val isHelper: Boolean
        get() = role.isHelper

    val isFirstScanSetup: Boolean
        get() = !role.isHelper && box?.status == BoxStatus.PREPARED
}

class BoxDetailViewModel(
    private val moveId: String,
    private val boxId: String,
    private val currentUid: String,
    private val boxRepository: BoxRepository,
    private val personRepository: PersonRepository,
    private val spaceRepository: SpaceRepository,
    memberRepository: MemberRepository,
    private val onBoxDeletedNavigateBack: () -> Unit,
    private val role: MoveRole = MoveRole.MEMBER,
) : ViewModel() {

    private data class LocalEditState(
        val editedName: String? = null,
        val editedNotes: String? = null,
        val editedStagingLocation: String? = null,
        val editedDestinationLocation: String? = null,
        val newItemInput: String = "",
        val pendingStatusJump: PendingStatusJump? = null,
        val showNamePromptForAdvance: Boolean = false,
        val advanceNameInput: String = "",
        val showReplaceDuplicateConfirm: Boolean = false,
        val pendingUndo: BoxesUndoAction? = null,
    )

    private val localEdit = MutableStateFlow(LocalEditState())
    private val allBoxesCache = MutableStateFlow<List<Box>>(emptyList())
    private var lastRepairedActivityId: String? = null

    val uiState: StateFlow<BoxDetailUiState> = combine(
        boxRepository.observeBoxes(moveId),
        boxRepository.observeBoxActivity(moveId, boxId),
        personRepository.observePeople(moveId),
        spaceRepository.observeSpaces(moveId),
        combine(
            memberRepository.observeMembers(moveId),
            boxRepository.observeBoxContentsPhoto(moveId, boxId),
            localEdit,
        ) { m, photo, l -> Triple(m, photo, l) },
    ) { boxes, history, people, spaces, (members, contentsPhoto, local) ->
        allBoxesCache.value = boxes
        val box = boxes.firstOrNull { it.id == boxId }

        if (box != null) {
            val latestEntry = history.firstOrNull()
            val repairTarget = StatusRules.repairTargetStatus(box, latestEntry)
            if (repairTarget != null && latestEntry?.id != lastRepairedActivityId) {
                lastRepairedActivityId = latestEntry?.id
                boxRepository.repairBoxStatus(moveId, box.id, repairTarget, currentUid)
            }
        }

        BoxDetailUiState(
            role = role,
            box = box,
            isBoxLoaded = true,
            isDuplicateShortCode = !role.isHelper && box != null && BoxLookupRules.isLaterDuplicate(box, boxes),
            editedName = local.editedName ?: box?.name.orEmpty(),
            editedNotes = local.editedNotes ?: box?.notes.orEmpty(),
            editedStagingLocation = local.editedStagingLocation ?: box?.stagingLocation.orEmpty(),
            editedDestinationLocation = local.editedDestinationLocation ?: box?.destinationLocation.orEmpty(),
            contentsPhotoBase64 = contentsPhoto,
            newItemInput = local.newItemInput,
            people = people,
            spaces = spaces,
            membersByUid = members.associateBy { it.uid },
            history = history,
            pendingStatusJump = local.pendingStatusJump,
            showNamePromptForAdvance = local.showNamePromptForAdvance,
            advanceNameInput = local.advanceNameInput,
            showReplaceDuplicateConfirm = local.showReplaceDuplicateConfirm,
            pendingUndo = local.pendingUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BoxDetailUiState(role = role),
    )

    fun onNameChange(value: String) {
        localEdit.update { it.copy(editedName = value.take(Box.MAX_NAME_LENGTH)) }
    }

    fun onNotesChange(value: String) {
        localEdit.update { it.copy(editedNotes = value.take(Box.MAX_NOTES_LENGTH)) }
    }

    fun onStagingLocationChange(value: String) {
        localEdit.update { it.copy(editedStagingLocation = value.take(Box.MAX_LOCATION_LENGTH)) }
    }

    fun onDestinationLocationChange(value: String) {
        localEdit.update { it.copy(editedDestinationLocation = value.take(Box.MAX_LOCATION_LENGTH)) }
    }

    fun saveNameAndNotes() {
        if (role.isHelper) return
        val currentState = uiState.value
        val currentBox = currentState.box ?: return
        val newName = currentState.editedName.trim()
        if (currentBox.status != BoxStatus.PREPARED && newName.isEmpty()) return
        val newNotes = currentState.editedNotes
        val newStaging = currentState.editedStagingLocation.trim()
        val newDestination = currentState.editedDestinationLocation.trim()
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(
                name = newName,
                notes = newNotes,
                stagingLocation = newStaging,
                destinationLocation = newDestination,
            ),
            actorUid = currentUid,
        )
        localEdit.update {
            it.copy(
                editedName = newName,
                editedNotes = newNotes,
                editedStagingLocation = newStaging,
                editedDestinationLocation = newDestination,
            )
        }
    }

    fun saveFirstScanAndPack() {
        if (role.isHelper) return
        val currentState = uiState.value
        val currentBox = currentState.box ?: return
        val newName = currentState.editedName.trim()
        if (newName.isEmpty()) {
            localEdit.update { it.copy(showNamePromptForAdvance = true, advanceNameInput = "") }
            return
        }
        val newNotes = currentState.editedNotes
        val newStaging = currentState.editedStagingLocation.trim()
        val newDestination = currentState.editedDestinationLocation.trim()
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(
                name = newName,
                notes = newNotes,
                stagingLocation = newStaging,
                destinationLocation = newDestination,
            ),
            actorUid = currentUid,
        )
        localEdit.update {
            it.copy(
                editedName = newName,
                editedNotes = newNotes,
                editedStagingLocation = newStaging,
                editedDestinationLocation = newDestination,
            )
        }
        if (currentBox.status == BoxStatus.PREPARED) {
            commitStatusChange(currentBox, BoxStatus.PACKED, optionalName = newName)
        }
    }

    fun saveBoxExteriorIcon(base64: String) {
        if (role.isHelper || base64.isBlank()) return
        val currentBox = uiState.value.box ?: return
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(
                boxIconBase64 = base64.take(Box.MAX_ICON_BASE64_LENGTH),
                updateBoxIcon = true,
            ),
            actorUid = currentUid,
        )
    }

    fun removeBoxExteriorIcon() {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(
                boxIconBase64 = null,
                updateBoxIcon = true,
            ),
            actorUid = currentUid,
        )
    }

    fun saveBoxContentsPhoto(base64: String) {
        if (role.isHelper || base64.isBlank()) return
        val currentBox = uiState.value.box ?: return
        boxRepository.saveBoxContentsPhoto(
            moveId = moveId,
            boxId = currentBox.id,
            imageBase64 = base64.take(Box.MAX_CONTENTS_PHOTO_BASE64_LENGTH),
            actorUid = currentUid,
        )
    }

    fun removeBoxContentsPhoto() {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        boxRepository.deleteBoxContentsPhoto(
            moveId = moveId,
            boxId = currentBox.id,
            actorUid = currentUid,
        )
    }

    fun selectPerson(personId: String?) {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(personId = personId, updatePersonId = true),
            actorUid = currentUid,
        )
    }

    fun selectSpace(spaceId: String?) {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(destinationSpaceId = spaceId, updateDestinationSpaceId = true),
            actorUid = currentUid,
        )
    }

    fun createPersonInline(name: String, initials: String, color: ColorKey, linkToMe: Boolean): String {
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
        selectPerson(newId)
        return newId
    }

    fun createSpaceInline(
        name: String,
        kind: SpaceKind,
        color: ColorKey,
        icon: String = SpaceIcon.OTHER_ROOM.storageKey,
    ): String {
        val newId = Ids.newId()
        spaceRepository.createSpace(
            moveId = moveId,
            spaceId = newId,
            name = name,
            kind = kind,
            color = color,
            icon = icon,
            actorUid = currentUid,
        )
        selectSpace(newId)
        return newId
    }

    fun onNewItemInputChange(value: String) {
        localEdit.update { it.copy(newItemInput = value.take(Box.MAX_ITEM_LENGTH)) }
    }

    fun addItem() {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        val itemText = localEdit.value.newItemInput.trim()
        if (itemText.isEmpty() || currentBox.items.size >= Box.MAX_ITEMS_COUNT) return
        val updatedItems = currentBox.items + itemText
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(items = updatedItems),
            actorUid = currentUid,
        )
        localEdit.update { it.copy(newItemInput = "") }
    }

    fun removeItemAt(index: Int) {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        if (index !in currentBox.items.indices) return
        val updatedItems = currentBox.items.filterIndexed { idx, _ -> idx != index }
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(items = updatedItems),
            actorUid = currentUid,
        )
    }

    fun requestStatusChange(targetStatus: BoxStatus) {
        val currentBox = uiState.value.box ?: return
        when (val evaluation = StatusRules.evaluateTransition(currentBox.status, targetStatus)) {
            is StatusTransition.Immediate -> {
                if (StatusRules.requiresNamePromptOnAdvance(currentBox)) {
                    localEdit.update {
                        it.copy(showNamePromptForAdvance = true, advanceNameInput = "")
                    }
                } else {
                    commitStatusChange(currentBox, evaluation.to, optionalName = null)
                }
            }
            is StatusTransition.RequiresConfirmation -> {
                localEdit.update {
                    it.copy(
                        pendingStatusJump = PendingStatusJump(
                            fromStatus = evaluation.from,
                            toStatus = evaluation.to,
                        ),
                    )
                }
            }
            StatusTransition.NoChange, StatusTransition.InvalidTarget -> Unit
        }
    }

    fun dismissStatusJumpConfirmation() {
        localEdit.update { it.copy(pendingStatusJump = null) }
    }

    fun confirmStatusJump() {
        val jump = localEdit.value.pendingStatusJump ?: return
        val currentBox = uiState.value.box ?: return
        localEdit.update { it.copy(pendingStatusJump = null) }
        commitStatusChange(currentBox, jump.toStatus, optionalName = null)
    }

    fun onAdvanceNameInputChange(value: String) {
        localEdit.update { it.copy(advanceNameInput = value.take(Box.MAX_NAME_LENGTH)) }
    }

    fun dismissAdvanceNamePrompt() {
        localEdit.update { it.copy(showNamePromptForAdvance = false, advanceNameInput = "") }
    }

    fun confirmAdvanceWithName() {
        val currentBox = uiState.value.box ?: return
        val typedName = localEdit.value.advanceNameInput.trim()
        if (typedName.isEmpty()) return
        localEdit.update { it.copy(showNamePromptForAdvance = false, advanceNameInput = "", editedName = typedName) }
        commitStatusChange(currentBox, BoxStatus.PACKED, optionalName = typedName)
    }

    private fun commitStatusChange(
        box: Box,
        targetStatus: BoxStatus,
        optionalName: String?,
    ) {
        val effectiveLabel = if (!optionalName.isNullOrBlank()) {
            "$optionalName (${box.formattedShortCode})"
        } else {
            box.activityLabel
        }
        boxRepository.changeBoxStatus(
            moveId = moveId,
            boxId = box.id,
            activityEntryId = Ids.newId(),
            boxLabel = effectiveLabel,
            fromStatus = box.status,
            toStatus = targetStatus,
            source = ActivitySource.TAP,
            optionalNewName = optionalName,
            actorUid = currentUid,
        )
        localEdit.update {
            it.copy(
                pendingUndo = BoxesUndoAction.StatusAdvanced(
                    eventId = Ids.newId(),
                    boxId = box.id,
                    boxDisplayLabel = effectiveLabel,
                    previousStatus = box.status,
                    appliedStatus = targetStatus,
                ),
            )
        }
    }

    fun undoPendingAction() {
        when (val undo = localEdit.value.pendingUndo) {
            is BoxesUndoAction.StatusAdvanced -> {
                boxRepository.changeBoxStatus(
                    moveId = moveId,
                    boxId = undo.boxId,
                    activityEntryId = Ids.newId(),
                    boxLabel = undo.boxDisplayLabel,
                    fromStatus = undo.appliedStatus,
                    toStatus = undo.previousStatus,
                    source = ActivitySource.UNDO,
                    actorUid = currentUid,
                )
            }
            is BoxesUndoAction.BoxDeleted -> {
                boxRepository.recreateBox(moveId = moveId, box = undo.deletedBox, actorUid = currentUid)
            }
            null -> Unit
        }
        localEdit.update { it.copy(pendingUndo = null) }
    }

    fun clearPendingUndo() {
        localEdit.update { it.copy(pendingUndo = null) }
    }

    fun requestReplaceDuplicateCode() {
        localEdit.update { it.copy(showReplaceDuplicateConfirm = true) }
    }

    fun dismissReplaceDuplicateCode() {
        localEdit.update { it.copy(showReplaceDuplicateConfirm = false) }
    }

    fun confirmReplaceDuplicateCode() {
        if (role.isHelper) return
        val currentState = uiState.value
        val currentBox = currentState.box ?: return
        val existing = allBoxesCache.value.map { it.shortCode }.toSet()
        val assignedPerson = currentBox.personId?.let { id -> currentState.people.firstOrNull { it.id == id } }
        val codePrefix = currentBox.shortCode.substringBefore('-', "")
        val currentMember = currentState.membersByUid[currentUid]
        val resolvedInitials = listOfNotNull(
            assignedPerson?.initials,
            codePrefix.takeIf { it.isNotEmpty() },
            currentMember?.initials,
            currentMember?.displayName?.let(Codes::deriveInitials),
        ).firstNotNullOfOrNull(Codes::normaliseInitials) ?: "SM"
        val freshCode = Codes.nextSequentialBoxCode(resolvedInitials, existing)
        localEdit.update { it.copy(showReplaceDuplicateConfirm = false) }
        boxRepository.updateBox(
            moveId = moveId,
            boxId = currentBox.id,
            updates = BoxFieldUpdates(shortCodeReplacement = freshCode),
            actorUid = currentUid,
        )
    }

    fun deleteBox() {
        if (role.isHelper) return
        val currentBox = uiState.value.box ?: return
        boxRepository.deleteBox(moveId = moveId, boxId = currentBox.id)
        viewModelScope.launch {
            onBoxDeletedNavigateBack()
        }
    }

    companion object {
        fun factory(
            moveId: String,
            boxId: String,
            currentUid: String,
            boxRepository: BoxRepository,
            personRepository: PersonRepository,
            spaceRepository: SpaceRepository,
            memberRepository: MemberRepository,
            onBoxDeletedNavigateBack: () -> Unit,
            role: MoveRole = MoveRole.MEMBER,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BoxDetailViewModel(
                    moveId = moveId,
                    boxId = boxId,
                    currentUid = currentUid,
                    boxRepository = boxRepository,
                    personRepository = personRepository,
                    spaceRepository = spaceRepository,
                    memberRepository = memberRepository,
                    onBoxDeletedNavigateBack = onBoxDeletedNavigateBack,
                    role = role,
                ) as T
            }
        }
    }
}
