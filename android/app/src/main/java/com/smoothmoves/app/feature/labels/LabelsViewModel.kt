package com.smoothmoves.app.feature.labels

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
import com.smoothmoves.app.data.repo.NewPreparedBoxSpec
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class LabelsMode {
    MAKE_SHEET,
    QUICK_ADD,
}

data class LabelsUiState(
    val mode: LabelsMode = LabelsMode.MAKE_SHEET,
    val labelCountInput: String = "12",
    val parsedCount: Int? = 12,
    val pagePreviewCount: Int = 1,
    val quickAddName: String = "",
    val selectedPersonId: String? = null,
    val selectedSpaceId: String? = null,
    val people: List<Person> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val isGeneratingPdf: Boolean = false,
    val generatedSheet: GeneratedLabelSheet? = null,
    @param:StringRes val countErrorRes: Int? = null,
    @param:StringRes val pdfErrorRes: Int? = null,
)

class LabelsViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val boxRepository: BoxRepository,
    private val personRepository: PersonRepository,
    private val spaceRepository: SpaceRepository,
    private val labelPdfExporter: LabelPdfExporter,
    private val onBoxQuickCreated: (String) -> Unit,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class Draft(
        val mode: LabelsMode,
        val countInput: String,
        val quickAddName: String,
        val selectedPersonId: String?,
        val selectedSpaceId: String?,
        val isGeneratingPdf: Boolean = false,
        val generatedSheet: GeneratedLabelSheet? = null,
        val countErrorRes: Int? = null,
        val pdfErrorRes: Int? = null,
    )

    private val draft = MutableStateFlow(
        Draft(
            mode = savedStateHandle.get<String>(KEY_MODE)
                ?.let { runCatching { LabelsMode.valueOf(it) }.getOrNull() }
                ?: LabelsMode.MAKE_SHEET,
            countInput = savedStateHandle[KEY_COUNT] ?: "12",
            quickAddName = savedStateHandle[KEY_QUICK_NAME] ?: "",
            selectedPersonId = savedStateHandle[KEY_PERSON],
            selectedSpaceId = savedStateHandle[KEY_SPACE],
        ),
    )

    private val knownBoxes = MutableStateFlow<List<Box>>(emptyList())

    init {
        viewModelScope.launch {
            boxRepository.observeBoxes(moveId).collect { knownBoxes.value = it }
        }
    }

    val uiState: StateFlow<LabelsUiState> = combine(
        personRepository.observePeople(moveId),
        spaceRepository.observeSpaces(moveId),
        draft,
    ) { people, spaces, d ->
        val count = d.countInput.trim().toIntOrNull()
        val validCount = count?.takeIf { it in 1..LabelSheetLayout.MAX_LABELS_PER_BATCH }
        LabelsUiState(
            mode = d.mode,
            labelCountInput = d.countInput,
            parsedCount = validCount,
            pagePreviewCount = LabelSheetLayout.pageCount(validCount ?: 0),
            quickAddName = d.quickAddName,
            selectedPersonId = d.selectedPersonId,
            selectedSpaceId = d.selectedSpaceId,
            people = people,
            spaces = spaces,
            isGeneratingPdf = d.isGeneratingPdf,
            generatedSheet = d.generatedSheet,
            countErrorRes = d.countErrorRes,
            pdfErrorRes = d.pdfErrorRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LabelsUiState(),
    )

    fun setMode(mode: LabelsMode) {
        savedStateHandle[KEY_MODE] = mode.name
        draft.update { it.copy(mode = mode, countErrorRes = null, pdfErrorRes = null) }
    }

    fun selectPresetCount(count: Int) {
        onCountInputChange(count.toString())
    }

    fun onCountInputChange(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(3)
        savedStateHandle[KEY_COUNT] = digitsOnly
        draft.update {
            it.copy(
                countInput = digitsOnly,
                countErrorRes = null,
                pdfErrorRes = null,
                generatedSheet = null,
            )
        }
    }

    fun onQuickAddNameChange(value: String) {
        val capped = value.take(Box.MAX_NAME_LENGTH)
        savedStateHandle[KEY_QUICK_NAME] = capped
        draft.update { it.copy(quickAddName = capped) }
    }

    fun selectPerson(personId: String?) {
        savedStateHandle[KEY_PERSON] = personId
        draft.update { it.copy(selectedPersonId = personId) }
    }

    fun selectSpace(spaceId: String?) {
        savedStateHandle[KEY_SPACE] = spaceId
        draft.update { it.copy(selectedSpaceId = spaceId) }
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
        selectPerson(newId)
        return newId
    }

    fun createSpaceInline(
        name: String,
        kind: SpaceKind,
        color: ColorKey,
    ): String {
        val newId = Ids.newId()
        spaceRepository.createSpace(
            moveId = moveId,
            spaceId = newId,
            name = name,
            kind = kind,
            color = color,
            actorUid = currentUid,
        )
        selectSpace(newId)
        return newId
    }

    fun submitQuickAddBox() {
        val current = draft.value
        val existingCodes = knownBoxes.value.map { it.shortCode }.toSet()
        val shortCode = Codes.newShortCode(existingCodes)
        val boxId = Ids.newId()
        val trimmedName = current.quickAddName.trim()
        val initialStatus = if (trimmedName.isNotEmpty()) BoxStatus.PACKED else BoxStatus.PREPARED

        boxRepository.createBox(
            moveId = moveId,
            boxId = boxId,
            activityEntryId = Ids.newId(),
            shortCode = shortCode,
            name = trimmedName,
            status = initialStatus,
            personId = current.selectedPersonId,
            destinationSpaceId = current.selectedSpaceId,
            source = ActivitySource.TAP,
            actorUid = currentUid,
        )

        savedStateHandle[KEY_QUICK_NAME] = ""
        draft.update { it.copy(quickAddName = "") }
        onBoxQuickCreated(boxId)
    }

    fun submitGenerateLabelsAndPdf(locale: Locale = Locale.getDefault()) {
        val current = draft.value
        if (current.isGeneratingPdf) return

        val count = current.countInput.trim().toIntOrNull()
        if (count == null || count !in 1..LabelSheetLayout.MAX_LABELS_PER_BATCH) {
            draft.update { it.copy(countErrorRes = R.string.error_labels_count_invalid) }
            return
        }

        val usedCodes = knownBoxes.value.map { it.shortCode }.toMutableSet()
        val specs = (0 until count).map {
            val freshCode = Codes.newShortCode(usedCodes)
            usedCodes += freshCode
            NewPreparedBoxSpec(
                boxId = Ids.newId(),
                activityEntryId = Ids.newId(),
                shortCode = freshCode,
                personId = current.selectedPersonId,
                destinationSpaceId = current.selectedSpaceId,
            )
        }

        boxRepository.createPreparedBoxesBatch(
            moveId = moveId,
            specs = specs,
            actorUid = currentUid,
        )

        val shortCodes = specs.map { it.shortCode }
        val boxIds = specs.map { it.boxId }
        draft.update { it.copy(isGeneratingPdf = true, pdfErrorRes = null, generatedSheet = null) }

        viewModelScope.launch {
            labelPdfExporter.generateAndExport(shortCodes, locale)
                .onSuccess { sheet ->
                    boxRepository.markBoxesPrintedBatch(
                        moveId = moveId,
                        boxIds = boxIds,
                        actorUid = currentUid,
                    )
                    draft.update {
                        it.copy(
                            isGeneratingPdf = false,
                            generatedSheet = sheet,
                            pdfErrorRes = null,
                        )
                    }
                }
                .onFailure {
                    draft.update {
                        it.copy(
                            isGeneratingPdf = false,
                            pdfErrorRes = R.string.error_labels_pdf_failed,
                        )
                    }
                }
        }
    }

    fun retryPdfForGeneratedUri(uriString: String? = null) {
        if (uriString == null) {
            submitGenerateLabelsAndPdf()
        }
    }

    companion object {
        private const val KEY_MODE = "lbl_mode"
        private const val KEY_COUNT = "lbl_count"
        private const val KEY_QUICK_NAME = "lbl_qname"
        private const val KEY_PERSON = "lbl_person"
        private const val KEY_SPACE = "lbl_space"

        fun factory(
            moveId: String,
            currentUid: String,
            boxRepository: BoxRepository,
            personRepository: PersonRepository,
            spaceRepository: SpaceRepository,
            labelPdfExporter: LabelPdfExporter,
            onBoxQuickCreated: (String) -> Unit,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return LabelsViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    boxRepository = boxRepository,
                    personRepository = personRepository,
                    spaceRepository = spaceRepository,
                    labelPdfExporter = labelPdfExporter,
                    onBoxQuickCreated = onBoxQuickCreated,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
