package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.flow.Flow

data class TaskFieldUpdates(
    val phaseId: PhaseId? = null,
    val title: String? = null,
    val description: String? = null,
    val status: TaskStatus? = null,
    val priority: TaskPriority? = null,
    val dueDate: String? = null,
    val updateDueDate: Boolean = false,
    val dueSource: DueSource? = null,
    val assignedPersonId: String? = null,
    val updateAssignedPersonId: Boolean = false,
    val subtasks: List<Subtask>? = null,
)

interface TaskRepository {
    fun observeTasks(moveId: String): Flow<List<Task>>

    fun createTask(
        moveId: String,
        taskId: String,
        phaseId: PhaseId,
        title: String,
        description: String,
        status: TaskStatus,
        priority: TaskPriority,
        dueOffsetDays: Int?,
        dueDate: String?,
        dueSource: DueSource,
        assignedPersonId: String?,
        subtasks: List<Subtask>,
        actorUid: String,
    )

    fun updateTask(
        moveId: String,
        taskId: String,
        updates: TaskFieldUpdates,
        actorUid: String,
    )

    fun applyDateUpdatesBatch(
        moveId: String,
        updates: List<TaskDueUpdate>,
        dueSourceOverride: DueSource? = null,
        actorUid: String,
    )

    fun deleteTask(
        moveId: String,
        taskId: String,
    )

    fun recreateTask(
        moveId: String,
        task: Task,
        actorUid: String,
    )
}
