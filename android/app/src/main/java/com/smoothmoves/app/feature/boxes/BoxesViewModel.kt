package com.smoothmoves.app.feature.boxes

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.StatusRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant

enum class BoxSortOrder {
    NEWEST,
    NAME,
}

object BoxLookupRules {
    private val boxAgeComparator = compareBy<Box>(
        { it.provenance.createdAt ?: Instant.MAX },
        { it.id },
    )

    fun findPreferredByShortCode(boxes: List<Box>, normalisedShortCode: String): Box? =
        boxes.filter { it.shortCode == normalisedShortCode }
            .minWithOrNull(boxAgeComparator)

    fun isLaterDuplicate(box: Box, allBoxes: List<Box>): Boolean {
        val matches = allBoxes.filter { it.shortCode == box.shortCode }
        if (matches.size <= 1) return false
        val primary = matches.minWithOrNull(boxAgeComparator) ?: return false
        return primary.id != box.id
    }
}

sealed interface BoxesUndoAction {
    val eventId: String
    val boxDisplayLabel: String

    data class StatusAdvanced(
        override val eventId: String,
        val boxId: String,
        override val boxDisplayLabel: String,
        val previousStatus: BoxStatus,
        val appliedStatus: BoxStatus,
    ) : BoxesUndoAction

    data class BoxDeleted(
        override val eventId: String,
        val deletedBox: Box,
        override val boxDisplayLabel: String,
    ) : BoxesUndoAction
}

data class BoxRowItem(
    val box: Box,
    val person: Person?,
    val space: Space?,
    val nextStatus: BoxStatus?,
)

data class BoxesUiState(
    val role: MoveRole = MoveRole.MEMBER,
    val allBoxesCount: Int = 0,
    val visibleBoxes: List<BoxRowItem> = emptyList(),
    val people: List<Person> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val searchQuery: String = "",
    val statusFilter: BoxStatus? = null,
    val personFilterId: String? = null,
    val spaceFilterId: String? = null,
    val sortOrder: BoxSortOrder = BoxSortOrder.NEWEST,
    val showManualCodeDialog: Boolean = false,
    val manualCodeInput: String = "",
    @param:StringRes val manualCodeErrorRes: Int? = null,
    val unnamedBoxPromptTarget: Box? = null,
    val unnamedBoxNameInput: String = "",
    val pendingUndo: BoxesUndoAction? = null,
) {
    val isHelper: Boolean
        get() = role.isHelper

    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            statusFilter != null ||
            personFilterId != null ||
            spaceFilterId != null
}

class BoxesViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val boxRepository: BoxRepository,
    personRepository: PersonRepository,
    spaceRepository: SpaceRepository,
    private val onOpenBox: (String) -> Unit,
    private val role: MoveRole = MoveRole.MEMBER,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class FilterDraft(
        val searchQuery: String,
        val statusFilter: BoxStatus?,
        val personFilterId: String?,
        val spaceFilterId: String?,
        val sortOrder: BoxSortOrder,
        val showManualCodeDialog: Boolean = false,
        val manualCodeInput: String = "",
        val manualCodeErrorRes: Int? = null,
        val unnamedBoxPromptTarget: Box? = null,
        val unnamedBoxNameInput: String = "",
        val pendingUndo: BoxesUndoAction? = null,
    )

    private val filterState = MutableStateFlow(
        FilterDraft(
            searchQuery = savedStateHandle[KEY_SEARCH] ?: "",
            statusFilter = savedStateHandle.get<String>(KEY_STATUS)
                ?.let { BoxStatus.fromStorage(it).takeIf { s -> s.isStorable } },
            personFilterId = savedStateHandle[KEY_PERSON],
            spaceFilterId = savedStateHandle[KEY_SPACE],
            sortOrder = savedStateHandle.get<String>(KEY_SORT)
                ?.let { runCatching { BoxSortOrder.valueOf(it) }.getOrNull() }
                ?: BoxSortOrder.NEWEST,
        ),
    )

    private val latestAllBoxes = MutableStateFlow<List<Box>>(emptyList())

    val uiState: StateFlow<BoxesUiState> = combine(
        boxRepository.observeBoxes(moveId),
        personRepository.observePeople(moveId),
        spaceRepository.observeSpaces(moveId),
        filterState,
    ) { boxes, people, spaces, f ->
        latestAllBoxes.value = boxes
        val peopleById = people.associateBy { it.id }
        val spacesById = spaces.associateBy { it.id }
        val linkedMe = people.firstOrNull { it.linkedUid == currentUid }
        val roleScopedBoxes = if (role.isHelper) {
            boxes.filter { linkedMe != null && it.personId == linkedMe.id }
        } else {
            boxes
        }

        val queryTrimmed = f.searchQuery.trim().lowercase()
        val queryCodeClean = f.searchQuery.uppercase().replace("-", "").replace(" ", "")

        val filtered = roleScopedBoxes.filter { box ->
            val matchesQuery = queryTrimmed.isEmpty() ||
                box.name.lowercase().contains(queryTrimmed) ||
                box.shortCode.replace("-", "").contains(queryCodeClean) ||
                box.formattedShortCode.lowercase().contains(queryTrimmed)
            val matchesStatus = f.statusFilter == null || box.status == f.statusFilter
            val matchesPerson = role.isHelper || f.personFilterId == null || box.personId == f.personFilterId
            val matchesSpace = f.spaceFilterId == null || box.destinationSpaceId == f.spaceFilterId
            matchesQuery && matchesStatus && matchesPerson && matchesSpace
        }

        val sorted = when (f.sortOrder) {
            BoxSortOrder.NEWEST -> filtered.sortedWith(
                compareByDescending<Box> { it.provenance.createdAt ?: Instant.EPOCH }
                    .thenBy { it.shortCode },
            )
            BoxSortOrder.NAME -> filtered.sortedWith(
                compareBy<Box>({ it.name.isBlank() }, { it.name.lowercase() }, { it.shortCode }),
            )
        }

        val rows = sorted.map { box ->
            BoxRowItem(
                box = box,
                person = box.personId?.let { peopleById[it] },
                space = box.destinationSpaceId?.let { spacesById[it] },
                nextStatus = StatusRules.nextStep(box.status),
            )
        }

        BoxesUiState(
            role = role,
            allBoxesCount = roleScopedBoxes.size,
            visibleBoxes = rows,
            people = people,
            spaces = spaces,
            searchQuery = f.searchQuery,
            statusFilter = f.statusFilter,
            personFilterId = f.personFilterId,
            spaceFilterId = f.spaceFilterId,
            sortOrder = f.sortOrder,
            showManualCodeDialog = f.showManualCodeDialog,
            manualCodeInput = f.manualCodeInput,
            manualCodeErrorRes = f.manualCodeErrorRes,
            unnamedBoxPromptTarget = f.unnamedBoxPromptTarget,
            unnamedBoxNameInput = f.unnamedBoxNameInput,
            pendingUndo = f.pendingUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BoxesUiState(role = role),
    )

    fun onSearchQueryChange(query: String) {
        savedStateHandle[KEY_SEARCH] = query
        filterState.update { it.copy(searchQuery = query) }
    }

    fun onStatusFilterChange(status: BoxStatus?) {
        savedStateHandle[KEY_STATUS] = status?.name
        filterState.update { it.copy(statusFilter = status) }
    }

    fun onPersonFilterChange(personId: String?) {
        savedStateHandle[KEY_PERSON] = personId
        filterState.update { it.copy(personFilterId = personId) }
    }

    fun onSpaceFilterChange(spaceId: String?) {
        savedStateHandle[KEY_SPACE] = spaceId
        filterState.update { it.copy(spaceFilterId = spaceId) }
    }

    fun toggleSortOrder() {
        val next = if (filterState.value.sortOrder == BoxSortOrder.NEWEST) {
            BoxSortOrder.NAME
        } else {
            BoxSortOrder.NEWEST
        }
        savedStateHandle[KEY_SORT] = next.name
        filterState.update { it.copy(sortOrder = next) }
    }

    fun clearFilters() {
        onSearchQueryChange("")
        onStatusFilterChange(null)
        onPersonFilterChange(null)
        onSpaceFilterChange(null)
    }

    fun openFindByCodeDialog() {
        filterState.update {
            it.copy(showManualCodeDialog = true, manualCodeInput = "", manualCodeErrorRes = null)
        }
    }

    fun dismissFindByCodeDialog() {
        filterState.update { it.copy(showManualCodeDialog = false, manualCodeErrorRes = null) }
    }

    fun onManualCodeInputChange(value: String) {
        filterState.update { it.copy(manualCodeInput = value, manualCodeErrorRes = null) }
    }

    fun submitFindByCode(normalisedCode: String) {
        val match = BoxLookupRules.findPreferredByShortCode(latestAllBoxes.value, normalisedCode)
        if (match == null) {
            filterState.update { it.copy(manualCodeErrorRes = R.string.error_box_code_not_found) }
        } else {
            filterState.update { it.copy(showManualCodeDialog = false, manualCodeInput = "") }
            onOpenBox(match.id)
        }
    }

    fun advanceBoxOneStep(box: Box) {
        val next = StatusRules.nextStep(box.status) ?: return
        if (StatusRules.requiresNamePromptOnAdvance(box)) {
            filterState.update {
                it.copy(unnamedBoxPromptTarget = box, unnamedBoxNameInput = "")
            }
            return
        }
        performStatusAdvance(box = box, target = next, optionalName = null)
    }

    fun onUnnamedBoxNameChange(value: String) {
        filterState.update { it.copy(unnamedBoxNameInput = value.take(Box.MAX_NAME_LENGTH)) }
    }

    fun dismissUnnamedBoxPrompt() {
        filterState.update { it.copy(unnamedBoxPromptTarget = null, unnamedBoxNameInput = "") }
    }

    fun confirmUnnamedBoxAdvance() {
        val box = filterState.value.unnamedBoxPromptTarget ?: return
        val typedName = filterState.value.unnamedBoxNameInput.trim()
        if (typedName.isEmpty()) return
        filterState.update { it.copy(unnamedBoxPromptTarget = null, unnamedBoxNameInput = "") }
        performStatusAdvance(box = box, target = BoxStatus.PACKED, optionalName = typedName)
    }

    private fun performStatusAdvance(
        box: Box,
        target: BoxStatus,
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
            toStatus = target,
            source = ActivitySource.TAP,
            optionalNewName = optionalName,
            actorUid = currentUid,
        )
        filterState.update {
            it.copy(
                pendingUndo = BoxesUndoAction.StatusAdvanced(
                    eventId = Ids.newId(),
                    boxId = box.id,
                    boxDisplayLabel = effectiveLabel,
                    previousStatus = box.status,
                    appliedStatus = target,
                ),
            )
        }
    }

    fun deleteBox(box: Box) {
        if (role.isHelper) return
        boxRepository.deleteBox(moveId = moveId, boxId = box.id)
        filterState.update {
            it.copy(
                pendingUndo = BoxesUndoAction.BoxDeleted(
                    eventId = Ids.newId(),
                    deletedBox = box,
                    boxDisplayLabel = box.activityLabel,
                ),
            )
        }
    }

    fun undoPendingAction() {
        when (val undo = filterState.value.pendingUndo) {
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
                boxRepository.recreateBox(
                    moveId = moveId,
                    box = undo.deletedBox,
                    actorUid = currentUid,
                )
            }
            null -> Unit
        }
        filterState.update { it.copy(pendingUndo = null) }
    }

    fun clearPendingUndo() {
        filterState.update { it.copy(pendingUndo = null) }
    }

    companion object {
        private const val KEY_SEARCH = "boxes_search"
        private const val KEY_STATUS = "boxes_status"
        private const val KEY_PERSON = "boxes_person"
        private const val KEY_SPACE = "boxes_space"
        private const val KEY_SORT = "boxes_sort"

        fun factory(
            moveId: String,
            currentUid: String,
            boxRepository: BoxRepository,
            personRepository: PersonRepository,
            spaceRepository: SpaceRepository,
            onOpenBox: (String) -> Unit,
            role: MoveRole = MoveRole.MEMBER,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return BoxesViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    boxRepository = boxRepository,
                    personRepository = personRepository,
                    spaceRepository = spaceRepository,
                    onOpenBox = onOpenBox,
                    role = role,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
