package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.Box
import java.util.Locale

enum class BoxStatus(val stepIndex: Int?) {
    PREPARED(0),
    PACKED(1),
    LOADED(2),
    UNLOADED(3),
    DELIVERED(4),
    UNPACKED(5),
    UNKNOWN(null),
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN BoxStatus to storage" }
        return name
    }

    fun isAtOrPast(milestone: BoxStatus): Boolean {
        val currentStep = stepIndex ?: return false
        val targetStep = milestone.stepIndex ?: return false
        return currentStep >= targetStep
    }

    companion object {
        val PIPELINE: List<BoxStatus> = listOf(
            PREPARED,
            PACKED,
            LOADED,
            UNLOADED,
            DELIVERED,
            UNPACKED,
        )

        fun fromStorage(raw: String?): BoxStatus {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return PIPELINE.firstOrNull { it.name == normalized } ?: UNKNOWN
        }
    }
}

sealed interface StatusTransition {
    data class Immediate(val from: BoxStatus, val to: BoxStatus) : StatusTransition
    data class RequiresConfirmation(val from: BoxStatus, val to: BoxStatus) : StatusTransition
    data object NoChange : StatusTransition
    data object InvalidTarget : StatusTransition

    val requiresConfirmation: Boolean
        get() = this is RequiresConfirmation
}

object StatusRules {
    fun nextStep(current: BoxStatus): BoxStatus? = when (current) {
        BoxStatus.PREPARED -> BoxStatus.PACKED
        BoxStatus.PACKED -> BoxStatus.LOADED
        BoxStatus.LOADED -> BoxStatus.UNLOADED
        BoxStatus.UNLOADED -> BoxStatus.DELIVERED
        BoxStatus.DELIVERED -> BoxStatus.UNPACKED
        BoxStatus.UNPACKED, BoxStatus.UNKNOWN -> null
    }

    fun evaluateTransition(from: BoxStatus, to: BoxStatus): StatusTransition {
        if (!to.isStorable) return StatusTransition.InvalidTarget
        if (from == to) return StatusTransition.NoChange

        val fromStep = from.stepIndex
        val toStep = to.stepIndex ?: return StatusTransition.InvalidTarget
        if (fromStep == null) {
            return StatusTransition.RequiresConfirmation(from, to)
        }
        return if (toStep == fromStep + 1) {
            StatusTransition.Immediate(from, to)
        } else {
            StatusTransition.RequiresConfirmation(from, to)
        }
    }

    fun requiresNamePromptOnAdvance(box: Box): Boolean =
        box.status == BoxStatus.PREPARED && box.name.isBlank()

    fun repairTargetStatus(box: Box, latestActivity: ActivityEntry?): BoxStatus? {
        val target = latestActivity?.toStatus ?: return null
        if (!target.isStorable) return null
        return if (box.status != target) target else null
    }
}
