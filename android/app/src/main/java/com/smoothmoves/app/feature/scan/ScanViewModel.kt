package com.smoothmoves.app.feature.scan

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.core.ScanDebouncer
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.StatusRules
import com.smoothmoves.app.feature.boxes.BoxLookupRules
import com.smoothmoves.app.feature.boxes.BoxesUndoAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class ScanMode {
    LOOK_UP,
    MOVE_FORWARD,
}

enum class CameraPermissionState {
    NOT_ASKED,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED,
    UNAVAILABLE,
}

sealed interface ScanFeedbackBanner {
    val eventId: String

    data class Advanced(
        override val eventId: String,
        val boxDisplayLabel: String,
        val newStatus: BoxStatus,
    ) : ScanFeedbackBanner

    data class AlreadyUnpacked(
        override val eventId: String,
        val boxDisplayLabel: String,
    ) : ScanFeedbackBanner

    data class ErrorMessage(
        override val eventId: String,
        @param:StringRes val messageRes: Int,
    ) : ScanFeedbackBanner
}

data class ScanUiState(
    val mode: ScanMode = ScanMode.LOOK_UP,
    val permissionState: CameraPermissionState = CameraPermissionState.NOT_ASKED,
    val isTorchAvailable: Boolean = false,
    val isTorchEnabled: Boolean = false,
    val showManualCodeDialog: Boolean = false,
    val manualCodeInput: String = "",
    @param:StringRes val manualCodeErrorRes: Int? = null,
    val feedbackBanner: ScanFeedbackBanner? = null,
    val hapticEventCount: Int = 0,
    val unnamedBoxPromptTarget: Box? = null,
    val unnamedBoxNameInput: String = "",
    val pendingUndo: BoxesUndoAction.StatusAdvanced? = null,
)

class ScanViewModel(
    private val moveId: String,
    private val currentUid: String,
    clock: Clock,
    private val boxRepository: BoxRepository,
    private val onOpenBox: (String) -> Unit,
    initialPermissionState: CameraPermissionState = CameraPermissionState.NOT_ASKED,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val debouncer = ScanDebouncer(clock = clock)

    private data class LocalScanState(
        val mode: ScanMode,
        val permissionState: CameraPermissionState,
        val isTorchAvailable: Boolean = false,
        val isTorchEnabled: Boolean = false,
        val showManualCodeDialog: Boolean = false,
        val manualCodeInput: String = "",
        val manualCodeErrorRes: Int? = null,
        val feedbackBanner: ScanFeedbackBanner? = null,
        val hapticEventCount: Int = 0,
        val unnamedBoxPromptTarget: Box? = null,
        val unnamedBoxNameInput: String = "",
        val pendingUndo: BoxesUndoAction.StatusAdvanced? = null,
    )

    private val localState = MutableStateFlow(
        LocalScanState(
            mode = savedStateHandle.get<String>(KEY_SCAN_MODE)
                ?.let { runCatching { ScanMode.valueOf(it) }.getOrNull() }
                ?: ScanMode.LOOK_UP,
            permissionState = initialPermissionState,
            manualCodeInput = savedStateHandle[KEY_MANUAL_INPUT] ?: "",
        ),
    )

    private val latestBoxes = MutableStateFlow<List<Box>>(emptyList())

    val uiState: StateFlow<ScanUiState> = combine(
        boxRepository.observeBoxes(moveId),
        localState,
    ) { boxes, local ->
        latestBoxes.value = boxes
        ScanUiState(
            mode = local.mode,
            permissionState = local.permissionState,
            isTorchAvailable = local.isTorchAvailable,
            isTorchEnabled = local.isTorchEnabled,
            showManualCodeDialog = local.showManualCodeDialog,
            manualCodeInput = local.manualCodeInput,
            manualCodeErrorRes = local.manualCodeErrorRes,
            feedbackBanner = local.feedbackBanner,
            hapticEventCount = local.hapticEventCount,
            unnamedBoxPromptTarget = local.unnamedBoxPromptTarget,
            unnamedBoxNameInput = local.unnamedBoxNameInput,
            pendingUndo = local.pendingUndo,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ScanUiState(permissionState = initialPermissionState),
    )

    fun setMode(mode: ScanMode) {
        savedStateHandle[KEY_SCAN_MODE] = mode.name
        debouncer.reset()
        localState.update { it.copy(mode = mode, feedbackBanner = null) }
    }

    fun updatePermissionState(state: CameraPermissionState) {
        localState.update { current ->
            current.copy(
                permissionState = state,
                isTorchEnabled = if (state == CameraPermissionState.GRANTED) current.isTorchEnabled else false,
                isTorchAvailable = if (state == CameraPermissionState.GRANTED) current.isTorchAvailable else false,
            )
        }
    }

    fun onCameraHardwareUnavailable() {
        updatePermissionState(CameraPermissionState.UNAVAILABLE)
    }

    fun onTorchAvailabilityChanged(available: Boolean) {
        localState.update {
            it.copy(
                isTorchAvailable = available,
                isTorchEnabled = if (available) it.isTorchEnabled else false,
            )
        }
    }

    fun toggleTorch() {
        localState.update { current ->
            if (!current.isTorchAvailable) current else current.copy(isTorchEnabled = !current.isTorchEnabled)
        }
    }

    fun openManualCodeDialog() {
        localState.update {
            it.copy(showManualCodeDialog = true, manualCodeErrorRes = null)
        }
    }

    fun dismissManualCodeDialog() {
        localState.update {
            it.copy(showManualCodeDialog = false, manualCodeErrorRes = null)
        }
    }

    fun onManualCodeInputChange(formattedInput: String) {
        savedStateHandle[KEY_MANUAL_INPUT] = formattedInput
        localState.update {
            it.copy(manualCodeInput = formattedInput, manualCodeErrorRes = null)
        }
    }

    fun submitManualCode(normalisedShortCode: String) {
        val match = BoxLookupRules.findPreferredByShortCode(latestBoxes.value, normalisedShortCode)
        if (match == null) {
            localState.update {
                it.copy(manualCodeErrorRes = R.string.error_box_code_not_found)
            }
        } else {
            savedStateHandle[KEY_MANUAL_INPUT] = ""
            localState.update {
                it.copy(
                    showManualCodeDialog = false,
                    manualCodeInput = "",
                    manualCodeErrorRes = null,
                )
            }
            onOpenBox(match.id)
        }
    }

    fun onBarcodeDetected(rawPayload: String) {
        if (localState.value.unnamedBoxPromptTarget != null) return
        if (!debouncer.shouldAccept(rawPayload)) return

        val shortCode = QrPayload.parse(rawPayload)
        if (shortCode == null) {
            localState.update {
                it.copy(
                    feedbackBanner = ScanFeedbackBanner.ErrorMessage(
                        eventId = Ids.newId(),
                        messageRes = R.string.error_qr_not_smooth_moves,
                    ),
                )
            }
            return
        }

        val box = BoxLookupRules.findPreferredByShortCode(latestBoxes.value, shortCode)
        if (box == null) {
            localState.update {
                it.copy(
                    feedbackBanner = ScanFeedbackBanner.ErrorMessage(
                        eventId = Ids.newId(),
                        messageRes = R.string.error_box_code_not_found,
                    ),
                )
            }
            return
        }

        when (localState.value.mode) {
            ScanMode.LOOK_UP -> {
                localState.update {
                    it.copy(
                        hapticEventCount = it.hapticEventCount + 1,
                        feedbackBanner = null,
                    )
                }
                onOpenBox(box.id)
            }
            ScanMode.MOVE_FORWARD -> handleQuickScanAdvance(box)
        }
    }

    private fun handleQuickScanAdvance(box: Box) {
        val next = StatusRules.nextStep(box.status)
        if (next == null) {
            localState.update {
                it.copy(
                    hapticEventCount = it.hapticEventCount + 1,
                    feedbackBanner = ScanFeedbackBanner.AlreadyUnpacked(
                        eventId = Ids.newId(),
                        boxDisplayLabel = box.activityLabel,
                    ),
                )
            }
            return
        }

        if (StatusRules.requiresNamePromptOnAdvance(box)) {
            localState.update {
                it.copy(
                    hapticEventCount = it.hapticEventCount + 1,
                    unnamedBoxPromptTarget = box,
                    unnamedBoxNameInput = "",
                )
            }
            return
        }

        commitScannedAdvance(box = box, target = next, optionalName = null)
    }

    fun onUnnamedBoxNameChange(value: String) {
        localState.update { it.copy(unnamedBoxNameInput = value.take(Box.MAX_NAME_LENGTH)) }
    }

    fun dismissUnnamedBoxPrompt() {
        localState.update { it.copy(unnamedBoxPromptTarget = null, unnamedBoxNameInput = "") }
    }

    fun confirmUnnamedBoxAdvance() {
        val box = localState.value.unnamedBoxPromptTarget ?: return
        val typedName = localState.value.unnamedBoxNameInput.trim()
        if (typedName.isEmpty()) return
        localState.update { it.copy(unnamedBoxPromptTarget = null, unnamedBoxNameInput = "") }
        commitScannedAdvance(box = box, target = BoxStatus.PACKED, optionalName = typedName)
    }

    private fun commitScannedAdvance(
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
            source = ActivitySource.SCAN,
            optionalNewName = optionalName,
            actorUid = currentUid,
        )
        localState.update {
            it.copy(
                hapticEventCount = it.hapticEventCount + 1,
                feedbackBanner = ScanFeedbackBanner.Advanced(
                    eventId = Ids.newId(),
                    boxDisplayLabel = effectiveLabel,
                    newStatus = target,
                ),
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

    fun undoLastScanAdvance() {
        val undo = localState.value.pendingUndo ?: return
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
        localState.update {
            it.copy(
                pendingUndo = null,
                feedbackBanner = ScanFeedbackBanner.Advanced(
                    eventId = Ids.newId(),
                    boxDisplayLabel = undo.boxDisplayLabel,
                    newStatus = undo.previousStatus,
                ),
            )
        }
    }

    fun clearPendingUndo() {
        localState.update { it.copy(pendingUndo = null) }
    }

    companion object {
        private const val KEY_SCAN_MODE = "scan_mode"
        private const val KEY_MANUAL_INPUT = "scan_manual_code_input"

        fun factory(
            moveId: String,
            currentUid: String,
            clock: Clock,
            boxRepository: BoxRepository,
            onOpenBox: (String) -> Unit,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return ScanViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    clock = clock,
                    boxRepository = boxRepository,
                    onOpenBox = onOpenBox,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
