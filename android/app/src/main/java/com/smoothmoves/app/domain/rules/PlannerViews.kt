package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class PlannerDateBucket {
    OVERDUE,
    TODAY,
    THIS_WEEK,
    NEXT_TWO_WEEKS,
    LATER,
    NO_DATE,
    DONE,
}

data class PhaseTaskGroup(
    val phaseId: PhaseId,
    val tasks: List<Task>,
    val doneCount: Int,
    val totalCount: Int,
)

object PlannerViews {
    private const val THIS_WEEK_MAX_DAYS = 7L
    private const val NEXT_TWO_WEEKS_MAX_DAYS = 21L

    fun bucketForTask(
        task: Task,
        today: LocalDate,
    ): PlannerDateBucket {
        if (task.status == TaskStatus.DONE) {
            return PlannerDateBucket.DONE
        }
        val due = DateMath.parseDate(task.dueDate) ?: return PlannerDateBucket.NO_DATE
        val deltaDays = ChronoUnit.DAYS.between(today, due)
        return when {
            deltaDays < 0L -> PlannerDateBucket.OVERDUE
            deltaDays == 0L -> PlannerDateBucket.TODAY
            deltaDays <= THIS_WEEK_MAX_DAYS -> PlannerDateBucket.THIS_WEEK
            deltaDays <= NEXT_TWO_WEEKS_MAX_DAYS -> PlannerDateBucket.NEXT_TWO_WEEKS
            else -> PlannerDateBucket.LATER
        }
    }

    fun groupByDateBucket(
        tasks: List<Task>,
        clock: Clock,
    ): Map<PlannerDateBucket, List<Task>> {
        val today = clock.today()
        val grouped = tasks.groupBy { bucketForTask(it, today) }
        return PlannerDateBucket.entries.associateWith { bucket ->
            val items = grouped[bucket].orEmpty()
            items.sortedWith(
                compareBy<Task>({ it.dueDate ?: "" }, { it.phaseId.order }, { it.title.lowercase() }),
            )
        }
    }

    fun groupByPhase(tasks: List<Task>): List<PhaseTaskGroup> {
        val byPhase = tasks.groupBy { it.phaseId }
        return PhaseId.ORDERED_PHASES.map { phase ->
            val phaseTasks = byPhase[phase].orEmpty()
            PhaseTaskGroup(
                phaseId = phase,
                tasks = phaseTasks,
                doneCount = phaseTasks.count { it.status == TaskStatus.DONE },
                totalCount = phaseTasks.size,
            )
        }
    }
}
