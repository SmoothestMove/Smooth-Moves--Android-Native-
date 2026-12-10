package com.smoothmoves.app.domain

import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.MoveCountdown
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.PlannerDateBucket
import com.smoothmoves.app.domain.rules.PlannerDates
import com.smoothmoves.app.domain.rules.PlannerViews
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.TestJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DateAndPlannerRulesTest {

    private val vectors: Map<String, Any?> = TestJson.loadResourceObject("test-vectors.json")
    private val template: Map<String, Any?> = TestJson.loadResourceObject("planner-template.v1.json")
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-a",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-a",
    )

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_DATE_01_computeDueDatePassesAllVectorsIncludingLeapDayAndYearBoundary() {
        val cases = vectors["dueDates"] as List<Map<String, Any?>>
        assertTrue(cases.isNotEmpty())

        cases.forEach { entry ->
            val moveDate = entry["moveDate"] as String
            val offsetDays = (entry["offsetDays"] as Long).toInt()
            val expected = entry["expected"] as String
            val actual = DateMath.computeDueDate(moveDate, offsetDays)
            assertEquals("moveDate=$moveDate offset=$offsetDays", expected, actual)
        }
    }

    @Test
    fun U_DATE_02_plannerDatesRecomputeUpdatesOnlyTemplateNotDoneTasksIsIdempotentAndClearsOnNull() {
        val tTemplateOpen = sampleTask(
            id = "tpl-open",
            dueOffsetDays = -42,
            dueDate = "2027-02-01",
            dueSource = DueSource.TEMPLATE,
            status = TaskStatus.TODO,
        )
        val tTemplateInProgress = sampleTask(
            id = "tpl-in-progress",
            dueOffsetDays = 7,
            dueDate = "2027-03-22",
            dueSource = DueSource.TEMPLATE,
            status = TaskStatus.IN_PROGRESS,
        )
        val tTemplateDone = sampleTask(
            id = "tpl-done",
            dueOffsetDays = -14,
            dueDate = "2027-03-01",
            dueSource = DueSource.TEMPLATE,
            status = TaskStatus.DONE,
        )
        val tManual = sampleTask(
            id = "tpl-manual",
            dueOffsetDays = -7,
            dueDate = "2027-03-10",
            dueSource = DueSource.MANUAL,
            status = TaskStatus.TODO,
        )
        val tNone = sampleTask(
            id = "tpl-none",
            dueOffsetDays = null,
            dueDate = null,
            dueSource = DueSource.NONE,
            status = TaskStatus.TODO,
        )

        val initial = listOf(tTemplateOpen, tTemplateInProgress, tTemplateDone, tManual, tNone)

        // Move date shifted +7 days from 2027-03-15 -> 2027-03-22
        val firstRun = PlannerDates.recompute(initial, "2027-03-22")
        assertEquals(2, firstRun.changedCount)
        val byId = firstRun.updatedTasks.associateBy { it.id }
        assertEquals("2027-02-08", byId.getValue("tpl-open").dueDate)
        assertEquals("2027-03-29", byId.getValue("tpl-in-progress").dueDate)
        assertEquals("2027-03-01", byId.getValue("tpl-done").dueDate)
        assertEquals("2027-03-10", byId.getValue("tpl-manual").dueDate)
        assertNull(byId.getValue("tpl-none").dueDate)

        // Applying again with the same move date is an exact no-op (Contract §7 & invariant 5)
        val secondRun = PlannerDates.recompute(firstRun.updatedTasks, "2027-03-22")
        assertEquals(0, secondRun.changedCount)
        assertTrue(secondRun.updates.isEmpty())

        // Clearing the move date nulls TEMPLATE not-done task dates while leaving MANUAL and DONE untouched
        val clearedRun = PlannerDates.recompute(firstRun.updatedTasks, null)
        assertEquals(2, clearedRun.changedCount)
        val clearedById = clearedRun.updatedTasks.associateBy { it.id }
        assertNull(clearedById.getValue("tpl-open").dueDate)
        assertNull(clearedById.getValue("tpl-in-progress").dueDate)
        assertEquals("2027-03-01", clearedById.getValue("tpl-done").dueDate)
        assertEquals("2027-03-10", clearedById.getValue("tpl-manual").dueDate)

        // Chunking check (> 500 updates splits into <= 500 chunks)
        val manyTasks = (1..520).map { idx ->
            sampleTask(
                id = "tpl-$idx",
                dueOffsetDays = -1,
                dueDate = null,
                dueSource = DueSource.TEMPLATE,
                status = TaskStatus.TODO,
            )
        }
        val chunked = PlannerDates.recompute(manyTasks, "2027-03-15")
        assertEquals(520, chunked.changedCount)
        assertEquals(2, chunked.batchChunks.size)
        assertEquals(500, chunked.batchChunks[0].size)
        assertEquals(20, chunked.batchChunks[1].size)
    }

    @Test
    fun U_DATE_03_plannerViewsBucketBoundariesWithInjectedToday() {
        val clock = FakeClock(currentDate = LocalDate.of(2027, 3, 10))
        val tasks = listOf(
            sampleTask("overdue-1", dueDate = "2027-03-09"),
            sampleTask("today-0", dueDate = "2027-03-10"),
            sampleTask("week-start", dueDate = "2027-03-11"), // +1
            sampleTask("week-end", dueDate = "2027-03-17"), // +7
            sampleTask("next2w-start", dueDate = "2027-03-18"), // +8
            sampleTask("next2w-end", dueDate = "2027-03-31"), // +21
            sampleTask("later-start", dueDate = "2027-04-01"), // +22
            sampleTask("no-date", dueDate = null, dueSource = DueSource.NONE, dueOffsetDays = null),
            sampleTask("done-overdue", dueDate = "2027-03-01", status = TaskStatus.DONE),
        )

        val buckets = PlannerViews.groupByDateBucket(tasks, clock)
        assertEquals(listOf("overdue-1"), buckets.getValue(PlannerDateBucket.OVERDUE).map { it.id })
        assertEquals(listOf("today-0"), buckets.getValue(PlannerDateBucket.TODAY).map { it.id })
        assertEquals(listOf("week-start", "week-end"), buckets.getValue(PlannerDateBucket.THIS_WEEK).map { it.id })
        assertEquals(listOf("next2w-start", "next2w-end"), buckets.getValue(PlannerDateBucket.NEXT_TWO_WEEKS).map { it.id })
        assertEquals(listOf("later-start"), buckets.getValue(PlannerDateBucket.LATER).map { it.id })
        assertEquals(listOf("no-date"), buckets.getValue(PlannerDateBucket.NO_DATE).map { it.id })
        assertEquals(listOf("done-overdue"), buckets.getValue(PlannerDateBucket.DONE).map { it.id })
    }

    @Test
    fun U_DATE_04_countdownUsesInjectedClock() {
        val clock = FakeClock(currentDate = LocalDate.of(2027, 3, 10))
        assertEquals(MoveCountdown.DaysUntil(5L), DateMath.countdown(clock, "2027-03-15"))

        clock.advanceDays(5L)
        assertEquals(MoveCountdown.MoveDay, DateMath.countdown(clock, "2027-03-15"))

        clock.advanceDays(3L)
        assertEquals(MoveCountdown.DaysSince(3L), DateMath.countdown(clock, "2027-03-15"))

        assertEquals(MoveCountdown.Unset, DateMath.countdown(clock, null))
    }

    @Test
    fun U_DATE_05_catchUpMovesOnlyOverdueTemplateTasksToTodayAndReturnsPreviousDates() {
        val tasks = listOf(
            sampleTask("tpl-overdue-1", dueDate = "2027-03-01", dueSource = DueSource.TEMPLATE, status = TaskStatus.TODO),
            sampleTask("tpl-overdue-2", dueDate = "2027-03-09", dueSource = DueSource.TEMPLATE, status = TaskStatus.IN_PROGRESS),
            sampleTask("tpl-today", dueDate = "2027-03-10", dueSource = DueSource.TEMPLATE, status = TaskStatus.TODO),
            sampleTask("tpl-future", dueDate = "2027-03-15", dueSource = DueSource.TEMPLATE, status = TaskStatus.TODO),
            sampleTask("manual-overdue", dueDate = "2027-03-01", dueSource = DueSource.MANUAL, status = TaskStatus.TODO),
            sampleTask("done-overdue", dueDate = "2027-03-01", dueSource = DueSource.TEMPLATE, status = TaskStatus.DONE),
        )

        val result = PlannerDates.catchUp(tasks, todayIso = "2027-03-10")
        assertEquals(2, result.movedCount)
        assertEquals(
            mapOf(
                "tpl-overdue-1" to "2027-03-01",
                "tpl-overdue-2" to "2027-03-09",
            ),
            result.previousDatesByTaskId,
        )

        val updatedById = result.updatedTasks.associateBy { it.id }
        assertEquals("2027-03-10", updatedById.getValue("tpl-overdue-1").dueDate)
        assertEquals(DueSource.TEMPLATE, updatedById.getValue("tpl-overdue-1").dueSource)
        assertEquals("2027-03-10", updatedById.getValue("tpl-overdue-2").dueDate)
        assertEquals(DueSource.TEMPLATE, updatedById.getValue("tpl-overdue-2").dueSource)
        assertEquals("2027-03-01", updatedById.getValue("manual-overdue").dueDate)
        assertEquals("2027-03-01", updatedById.getValue("done-overdue").dueDate)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun Contract_phasesMatchSharedPlannerTemplateAndSubtasksPreserveDelimiters() {
        val templatePhases = template["phases"] as List<Map<String, Any?>>
        assertEquals(11, templatePhases.size)
        assertEquals(11, PhaseId.ORDERED_PHASES.size)

        templatePhases.forEachIndexed { idx, jsonPhase ->
            val phase = PhaseId.ORDERED_PHASES[idx]
            assertEquals(jsonPhase["id"] as String, phase.storageId)
            assertEquals((jsonPhase["order"] as Long).toInt(), phase.order)
            assertEquals((jsonPhase["windowStartDays"] as Long?)?.toInt(), phase.windowStartDays)
            assertEquals((jsonPhase["windowEndDays"] as Long?)?.toInt(), phase.windowEndDays)
        }

        val hostileTitle = "Buy tape, labels || markers ## fragile 📦✨"
        val subtask = Subtask(id = "00000000-0000-4000-8000-000000000099", title = hostileTitle, done = false)
        assertEquals(hostileTitle, subtask.title)
    }

    private fun sampleTask(
        id: String,
        dueOffsetDays: Int? = -5,
        dueDate: String?,
        dueSource: DueSource = DueSource.TEMPLATE,
        status: TaskStatus = TaskStatus.TODO,
    ): Task = Task(
        id = id,
        phaseId = PhaseId.PACKING,
        title = "Task $id",
        description = "",
        status = status,
        priority = TaskPriority.MEDIUM,
        dueOffsetDays = dueOffsetDays,
        dueDate = dueDate,
        dueSource = dueSource,
        assignedPersonId = null,
        subtasks = emptyList(),
        templateKey = id.removePrefix("tpl-"),
        doneAt = if (status == TaskStatus.DONE) Instant.parse("2027-03-01T10:00:00Z") else null,
        provenance = sampleProvenance,
    )
}
