package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskStatus

data class TaskDueUpdate(
    val taskId: String,
    val previousDueDate: String?,
    val newDueDate: String?,
)

data class RecomputeResult(
    val updates: List<TaskDueUpdate>,
    val updatedTasks: List<Task>,
    val batchChunks: List<List<TaskDueUpdate>>,
) {
    val changedCount: Int
        get() = updates.size
}

data class CatchUpResult(
    val updates: List<TaskDueUpdate>,
    val previousDatesByTaskId: Map<String, String>,
    val updatedTasks: List<Task>,
    val batchChunks: List<List<TaskDueUpdate>>,
) {
    val movedCount: Int
        get() = updates.size
}

object PlannerDates {
    const val FIRESTORE_BATCH_LIMIT = 500

    fun recompute(
        tasks: List<Task>,
        moveDate: String?,
    ): RecomputeResult {
        if (moveDate != null) {
            require(DateMath.isValidIsoDate(moveDate)) {
                "Invalid moveDate format"
            }
        }

        val updates = mutableListOf<TaskDueUpdate>()
        val updatedTasks = tasks.map { task ->
            val offset = task.dueOffsetDays
            val eligible = task.dueSource == DueSource.TEMPLATE &&
                task.status != TaskStatus.DONE &&
                offset != null

            if (!eligible) {
                task
            } else {
                val targetDate = moveDate?.let { DateMath.computeDueDate(it, offset) }
                if (task.dueDate == targetDate) {
                    task
                } else {
                    updates += TaskDueUpdate(
                        taskId = task.id,
                        previousDueDate = task.dueDate,
                        newDueDate = targetDate,
                    )
                    task.copy(dueDate = targetDate)
                }
            }
        }

        return RecomputeResult(
            updates = updates,
            updatedTasks = updatedTasks,
            batchChunks = updates.chunked(FIRESTORE_BATCH_LIMIT),
        )
    }

    fun catchUp(
        tasks: List<Task>,
        todayIso: String,
    ): CatchUpResult {
        val today = DateMath.parseDate(todayIso)
            ?: throw IllegalArgumentException("Invalid todayIso format")

        val updates = mutableListOf<TaskDueUpdate>()
        val previousDates = linkedMapOf<String, String>()

        val updatedTasks = tasks.map { task ->
            val currentDueIso = task.dueDate
            val currentDue = DateMath.parseDate(currentDueIso)
            val isOverdueTemplate = task.dueSource == DueSource.TEMPLATE &&
                task.status != TaskStatus.DONE &&
                currentDueIso != null &&
                currentDue != null &&
                currentDue.isBefore(today)

            if (!isOverdueTemplate) {
                task
            } else {
                previousDates[task.id] = currentDueIso
                updates += TaskDueUpdate(
                    taskId = task.id,
                    previousDueDate = currentDueIso,
                    newDueDate = todayIso,
                )
                task.copy(
                    dueDate = todayIso,
                    dueSource = DueSource.TEMPLATE,
                )
            }
        }

        return CatchUpResult(
            updates = updates,
            previousDatesByTaskId = previousDates,
            updatedTasks = updatedTasks,
            batchChunks = updates.chunked(FIRESTORE_BATCH_LIMIT),
        )
    }
}
