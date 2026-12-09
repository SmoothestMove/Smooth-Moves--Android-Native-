package com.smoothmoves.app.feature.people

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.SpaceUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class PeopleSpacesTab {
    PEOPLE,
    SPACES,
}

data class PersonRowItem(
    val person: Person,
    val assignedBoxCount: Int,
    val assignedTaskCount: Int,
    val isLinkedToCurrentUser: Boolean,
)

data class SpaceRowItem(
    val space: Space,
    val assignedBoxCount: Int,
)

sealed interface ArchiveUndoEvent {
    val eventId: String
    val displayName: String

    data class PersonArchived(
        override val eventId: String,
        val personId: String,
        override val displayName: String,
    ) : ArchiveUndoEvent

    data class SpaceArchived(
        override val eventId: String,
        val spaceId: String,
        override val displayName: String,
    ) : ArchiveUndoEvent
}

data class PeopleSpacesUiState(
    val selectedTab: PeopleSpacesTab = PeopleSpacesTab.PEOPLE,
    val showArchived: Boolean = false,
    val allPeople: List<Person> = emptyList(),
    val allSpaces: List<Space> = emptyList(),
    val visiblePeople: List<PersonRowItem> = emptyList(),
    val visibleSpaces: List<SpaceRowItem> = emptyList(),
    val personDraft: PersonFormDraft? = null,
    val spaceDraft: SpaceFormDraft? = null,
    val pendingArchiveUndo: ArchiveUndoEvent? = null,
) {
    val hasDuplicatePersonNameWarning: Boolean
        get() {
            val draft = personDraft ?: return false
            val candidate = draft.name.trim()
            if (candidate.isEmpty()) return false
            return allPeople.any {
                it.id != draft.editingPersonId && it.name.equals(candidate, ignoreCase = true)
            }
        }

    val hasDuplicateSpaceNameWarning: Boolean
        get() {
            val draft = spaceDraft ?: return false
            val candidate = draft.name.trim()
            if (candidate.isEmpty()) return false
            return allSpaces.any {
                it.id != draft.editingSpaceId && it.name.equals(candidate, ignoreCase = true)
            }
        }

    val takenSpaceIcons: Set<String>
        get() {
            val editingId = spaceDraft?.editingSpaceId
            return allSpaces
                .filter { !it.isArchived && it.id != editingId }
                .map { it.icon }
                .toSet()
        }
}

class PeopleSpacesViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val personRepository: PersonRepository,
    private val spaceRepository: SpaceRepository,
    boxRepository: BoxRepository,
    taskRepository: TaskRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class UiLocalState(
        val selectedTab: PeopleSpacesTab,
        val showArchived: Boolean,
        val personDraft: PersonFormDraft?,
        val spaceDraft: SpaceFormDraft?,
        val pendingArchiveUndo: ArchiveUndoEvent? = null,
    )

    private val localState = MutableStateFlow(
        UiLocalState(
            selectedTab = savedStateHandle.get<String>(KEY_TAB)
                ?.let { runCatching { PeopleSpacesTab.valueOf(it) }.getOrNull() }
                ?: PeopleSpacesTab.PEOPLE,
            showArchived = savedStateHandle[KEY_SHOW_ARCHIVED] ?: false,
            personDraft = restorePersonDraft(savedStateHandle),
            spaceDraft = restoreSpaceDraft(savedStateHandle),
        ),
    )

    val uiState: StateFlow<PeopleSpacesUiState> = combine(
        personRepository.observePeople(moveId),
        spaceRepository.observeSpaces(moveId),
        boxRepository.observeBoxes(moveId),
        taskRepository.observeTasks(moveId),
        localState,
    ) { people, spaces, boxes, tasks, local ->
        val boxCountsByPerson = boxes.groupingBy { it.personId }.eachCount()
        val boxCountsBySpace = boxes.groupingBy { it.destinationSpaceId }.eachCount()
        val taskCountsByPerson = tasks.groupingBy { it.assignedPersonId }.eachCount()

        val filteredPeople = people
            .filter { local.showArchived || !it.isArchived }
            .sortedWith(
                compareBy<Person>(
                    { it.isArchived },
                    { !it.isMemberRole },
                    { it.name.lowercase() },
                ),
            )
            .map { person ->
                PersonRowItem(
                    person = person,
                    assignedBoxCount = boxCountsByPerson[person.id] ?: 0,
                    assignedTaskCount = taskCountsByPerson[person.id] ?: 0,
                    isLinkedToCurrentUser = person.linkedUid == currentUid,
                )
            }

        val filteredSpaces = spaces
            .filter { local.showArchived || !it.isArchived }
            .sortedWith(compareBy<Space>({ it.isArchived }, { it.name.lowercase() }))
            .map { space ->
                SpaceRowItem(
                    space = space,
                    assignedBoxCount = boxCountsBySpace[space.id] ?: 0,
                )
            }

        PeopleSpacesUiState(
            selectedTab = local.selectedTab,
            showArchived = local.showArchived,
            allPeople = people,
            allSpaces = spaces,
            visiblePeople = filteredPeople,
            visibleSpaces = filteredSpaces,
            personDraft = local.personDraft,
            spaceDraft = local.spaceDraft,
            pendingArchiveUndo = local.pendingArchiveUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PeopleSpacesUiState(
            selectedTab = localState.value.selectedTab,
            showArchived = localState.value.showArchived,
            personDraft = localState.value.personDraft,
            spaceDraft = localState.value.spaceDraft,
        ),
    )

    fun selectTab(tab: PeopleSpacesTab) {
        savedStateHandle[KEY_TAB] = tab.name
        localState.update { it.copy(selectedTab = tab) }
    }

    fun setShowArchived(show: Boolean) {
        savedStateHandle[KEY_SHOW_ARCHIVED] = show
        localState.update { it.copy(showArchived = show) }
    }

    fun openAddPerson() {
        val draft = PersonFormDraft.forNewPerson(uiState.value.allPeople)
        persistPersonDraft(draft)
        localState.update { it.copy(personDraft = draft) }
    }

    fun openEditPerson(person: Person) {
        val draft = PersonFormDraft.forExistingPerson(person, currentUid)
        persistPersonDraft(draft)
        localState.update { it.copy(personDraft = draft) }
    }

    fun updatePersonDraft(draft: PersonFormDraft) {
        persistPersonDraft(draft)
        localState.update { it.copy(personDraft = draft) }
    }

    fun dismissPersonForm() {
        persistPersonDraft(null)
        localState.update { it.copy(personDraft = null) }
    }

    fun savePersonForm() {
        val currentDraft = localState.value.personDraft ?: return
        val checked = currentDraft.validated()
        if (checked.hasValidationErrors) {
            persistPersonDraft(checked)
            localState.update { it.copy(personDraft = checked) }
            return
        }

        val targetLinkedUid = if (checked.isLinkedToMe) currentUid else null
        if (checked.isLinkedToMe) {
            uiState.value.allPeople
                .filter { it.linkedUid == currentUid && it.id != checked.editingPersonId }
                .forEach { previousLinked ->
                    personRepository.updatePerson(
                        moveId = moveId,
                        personId = previousLinked.id,
                        updates = PersonUpdates(linkedUid = null, updateLinkedUid = true),
                        actorUid = currentUid,
                    )
                }
        }

        val existingId = checked.editingPersonId
        if (existingId == null) {
            personRepository.createPerson(
                moveId = moveId,
                personId = Ids.newId(),
                name = checked.name.trim(),
                initials = checked.initials.trim(),
                color = checked.color,
                roleKind = checked.roleKind,
                linkedUid = targetLinkedUid,
                actorUid = currentUid,
            )
        } else {
            val previousPerson = uiState.value.allPeople.firstOrNull { it.id == existingId }
            val shouldUpdateLink = checked.isLinkedToMe || previousPerson?.linkedUid == currentUid
            personRepository.updatePerson(
                moveId = moveId,
                personId = existingId,
                updates = PersonUpdates(
                    name = checked.name.trim(),
                    initials = checked.initials.trim(),
                    color = checked.color,
                    roleKind = checked.roleKind,
                    linkedUid = if (checked.isLinkedToMe) currentUid else null,
                    updateLinkedUid = shouldUpdateLink,
                ),
                actorUid = currentUid,
            )
        }

        persistPersonDraft(null)
        localState.update { it.copy(personDraft = null) }
    }

    fun openAddSpace() {
        val draft = SpaceFormDraft.forNewSpace(uiState.value.allSpaces)
        persistSpaceDraft(draft)
        localState.update { it.copy(spaceDraft = draft) }
    }

    fun openEditSpace(space: Space) {
        val draft = SpaceFormDraft.forExistingSpace(space)
        persistSpaceDraft(draft)
        localState.update { it.copy(spaceDraft = draft) }
    }

    fun updateSpaceDraft(draft: SpaceFormDraft) {
        persistSpaceDraft(draft)
        localState.update { it.copy(spaceDraft = draft) }
    }

    fun dismissSpaceForm() {
        persistSpaceDraft(null)
        localState.update { it.copy(spaceDraft = null) }
    }

    fun saveSpaceForm() {
        val currentDraft = localState.value.spaceDraft ?: return
        val takenIcons = uiState.value.allSpaces
            .filter { !it.isArchived && it.id != currentDraft.editingSpaceId }
            .map { it.icon }
            .toSet()
        val checked = currentDraft.validated(takenIcons)
        if (checked.hasValidationErrors) {
            persistSpaceDraft(checked)
            localState.update { it.copy(spaceDraft = checked) }
            return
        }

        val existingId = checked.editingSpaceId
        if (existingId == null) {
            spaceRepository.createSpace(
                moveId = moveId,
                spaceId = Ids.newId(),
                name = checked.name.trim(),
                kind = checked.kind,
                color = checked.color,
                icon = checked.icon.storageKey,
                actorUid = currentUid,
            )
        } else {
            spaceRepository.updateSpace(
                moveId = moveId,
                spaceId = existingId,
                updates = SpaceUpdates(
                    name = checked.name.trim(),
                    kind = checked.kind,
                    color = checked.color,
                    icon = checked.icon.storageKey,
                ),
                actorUid = currentUid,
            )
        }

        persistSpaceDraft(null)
        localState.update { it.copy(spaceDraft = null) }
    }

    fun archivePerson(person: Person) {
        personRepository.archivePerson(moveId = moveId, personId = person.id, actorUid = currentUid)
        localState.update {
            it.copy(
                pendingArchiveUndo = ArchiveUndoEvent.PersonArchived(
                    eventId = Ids.newId(),
                    personId = person.id,
                    displayName = person.name,
                ),
            )
        }
    }

    fun restorePerson(personId: String) {
        personRepository.restorePerson(moveId = moveId, personId = personId, actorUid = currentUid)
    }

    fun archiveSpace(space: Space) {
        spaceRepository.archiveSpace(moveId = moveId, spaceId = space.id, actorUid = currentUid)
        localState.update {
            it.copy(
                pendingArchiveUndo = ArchiveUndoEvent.SpaceArchived(
                    eventId = Ids.newId(),
                    spaceId = space.id,
                    displayName = space.name,
                ),
            )
        }
    }

    fun restoreSpace(spaceId: String) {
        spaceRepository.restoreSpace(moveId = moveId, spaceId = spaceId, actorUid = currentUid)
    }

    fun undoPendingArchive() {
        when (val undo = localState.value.pendingArchiveUndo) {
            is ArchiveUndoEvent.PersonArchived -> restorePerson(undo.personId)
            is ArchiveUndoEvent.SpaceArchived -> restoreSpace(undo.spaceId)
            null -> Unit
        }
        localState.update { it.copy(pendingArchiveUndo = null) }
    }

    fun clearPendingArchiveUndo() {
        localState.update { it.copy(pendingArchiveUndo = null) }
    }

    private fun persistPersonDraft(draft: PersonFormDraft?) {
        savedStateHandle[KEY_PERSON_OPEN] = draft != null
        savedStateHandle[KEY_PERSON_ID] = draft?.editingPersonId
        savedStateHandle[KEY_PERSON_NAME] = draft?.name
        savedStateHandle[KEY_PERSON_INITIALS] = draft?.initials
        savedStateHandle[KEY_PERSON_MANUAL_INIT] = draft?.initialsManuallyEdited
        savedStateHandle[KEY_PERSON_COLOR] = draft?.color?.name
        savedStateHandle[KEY_PERSON_ROLE] = draft?.roleKind?.name
        savedStateHandle[KEY_PERSON_ME] = draft?.isLinkedToMe
    }

    private fun persistSpaceDraft(draft: SpaceFormDraft?) {
        savedStateHandle[KEY_SPACE_OPEN] = draft != null
        savedStateHandle[KEY_SPACE_ID] = draft?.editingSpaceId
        savedStateHandle[KEY_SPACE_NAME] = draft?.name
        savedStateHandle[KEY_SPACE_KIND] = draft?.kind?.name
        savedStateHandle[KEY_SPACE_COLOR] = draft?.color?.name
        savedStateHandle[KEY_SPACE_ICON] = draft?.icon?.storageKey
        savedStateHandle[KEY_SPACE_ICON_MANUAL] = draft?.iconManuallySelected
    }

    companion object {
        private const val KEY_TAB = "ppl_tab"
        private const val KEY_SHOW_ARCHIVED = "ppl_show_archived"

        private const val KEY_PERSON_OPEN = "ppl_p_open"
        private const val KEY_PERSON_ID = "ppl_p_id"
        private const val KEY_PERSON_NAME = "ppl_p_name"
        private const val KEY_PERSON_INITIALS = "ppl_p_initials"
        private const val KEY_PERSON_MANUAL_INIT = "ppl_p_manual_init"
        private const val KEY_PERSON_COLOR = "ppl_p_color"
        private const val KEY_PERSON_ROLE = "ppl_p_role"
        private const val KEY_PERSON_ME = "ppl_p_me"

        private const val KEY_SPACE_OPEN = "ppl_s_open"
        private const val KEY_SPACE_ID = "ppl_s_id"
        private const val KEY_SPACE_NAME = "ppl_s_name"
        private const val KEY_SPACE_KIND = "ppl_s_kind"
        private const val KEY_SPACE_COLOR = "ppl_s_color"
        private const val KEY_SPACE_ICON = "ppl_s_icon"
        private const val KEY_SPACE_ICON_MANUAL = "ppl_s_icon_manual"

        private fun restorePersonDraft(handle: SavedStateHandle): PersonFormDraft? {
            if (handle.get<Boolean>(KEY_PERSON_OPEN) != true) return null
            return PersonFormDraft(
                editingPersonId = handle[KEY_PERSON_ID],
                name = handle[KEY_PERSON_NAME] ?: "",
                initials = handle[KEY_PERSON_INITIALS] ?: "",
                initialsManuallyEdited = handle[KEY_PERSON_MANUAL_INIT] ?: false,
                color = ColorKey.fromStorage(handle[KEY_PERSON_COLOR]).let { if (it.isStorable) it else ColorKey.ORANGE },
                roleKind = PersonRoleKind.fromStorage(handle[KEY_PERSON_ROLE]).let { if (it.isStorable) it else PersonRoleKind.HELPER },
                isLinkedToMe = handle[KEY_PERSON_ME] ?: false,
            )
        }

        private fun restoreSpaceDraft(handle: SavedStateHandle): SpaceFormDraft? {
            if (handle.get<Boolean>(KEY_SPACE_OPEN) != true) return null
            return SpaceFormDraft(
                editingSpaceId = handle[KEY_SPACE_ID],
                name = handle[KEY_SPACE_NAME] ?: "",
                kind = SpaceKind.fromStorage(handle[KEY_SPACE_KIND]).let { if (it.isStorable) it else SpaceKind.ROOM },
                color = ColorKey.fromStorage(handle[KEY_SPACE_COLOR]).let { if (it.isStorable) it else ColorKey.BLUE },
                icon = SpaceIcon.fromStorage(handle[KEY_SPACE_ICON]),
                iconManuallySelected = handle[KEY_SPACE_ICON_MANUAL] ?: false,
            )
        }

        fun factory(
            moveId: String,
            currentUid: String,
            personRepository: PersonRepository,
            spaceRepository: SpaceRepository,
            boxRepository: BoxRepository,
            taskRepository: TaskRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return PeopleSpacesViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    personRepository = personRepository,
                    spaceRepository = spaceRepository,
                    boxRepository = boxRepository,
                    taskRepository = taskRepository,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
