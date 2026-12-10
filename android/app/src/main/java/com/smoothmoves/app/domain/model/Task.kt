package com.smoothmoves.app.domain.model

import java.time.Instant

data class Task(
    val id: String,
    val phaseId: PhaseId,
    val title: String,
    val description: String,
    val status: TaskStatus,
    val priority: TaskPriority,
    val dueOffsetDays: Int?,
    val dueDate: String?,
    val dueSource: DueSource,
    val assignedPersonId: String?,
    val subtasks: List<Subtask>,
    val templateKey: String?,
    val doneAt: Instant?,
    val provenance: Provenance,
) {
    val isDone: Boolean
        get() = status == TaskStatus.DONE

    companion object {
        const val MAX_TITLE_LENGTH = 120
        const val MAX_DESCRIPTION_LENGTH = 2_000
        const val MAX_SUBTASKS_COUNT = 50
    }
}
