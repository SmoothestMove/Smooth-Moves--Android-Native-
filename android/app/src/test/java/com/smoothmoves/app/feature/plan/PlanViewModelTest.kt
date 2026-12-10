package com.smoothmoves.app.feature.plan

import android.os.Parcel
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeTaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlanViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-me",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-me",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun V_TSK_01_settingDateByHandSetsManualDueSourceAndUseScheduleRestoresTemplate() = runTest(testDispatcher) {
        val templateTask = Task(
            id = "tpl-book_movers",
            phaseId = PhaseId.LOGISTICS,
            title = "Book moving company",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.HIGH,
            dueOffsetDays = -42,
            dueDate = "2027-02-01",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = "book_movers",
            doneAt = null,
            provenance = sampleProvenance,
        )
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val taskRepo = FakeTaskRepository(listOf(templateTask))
        val vm = PlanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            taskRepository = taskRepo,
            personRepository = FakePersonRepository(),
            networkMonitor = FakeNetworkMonitor(true),
        )

        // Edit template task's due date by hand -> becomes MANUAL
        vm.openEditTaskForm(taskRepo.tasksFlow.value.single())
        val manualDraft = vm.uiState.value.openFormDraft!!.withManualDueDate("2027-02-10")
        vm.updateFormDraft(manualDraft)
        vm.saveTaskForm()

        val afterManual = taskRepo.tasksFlow.value.single()
        assertEquals(DueSource.MANUAL, afterManual.dueSource)
        assertEquals("2027-02-10", afterManual.dueDate)

        // Changing moveDate to 2027-03-22 leaves MANUAL task untouched (S5.3)
        vm.onMoveDateSelected("2027-03-22")
        assertNull(vm.uiState.value.pendingDateRecompute)
        assertEquals("2027-02-10", taskRepo.tasksFlow.value.single().dueDate)

        // Re-open task and choose "Use move-date schedule" -> restores TEMPLATE with 2027-03-22 - 42d = 2027-02-08
        vm.openEditTaskForm(taskRepo.tasksFlow.value.single())
        val scheduledDraft = vm.uiState.value.openFormDraft!!.withUseMoveSchedule("2027-03-22")
        vm.updateFormDraft(scheduledDraft)
        vm.saveTaskForm()

        val afterRestore = taskRepo.tasksFlow.value.single()
        assertEquals(DueSource.TEMPLATE, afterRestore.dueSource)
        assertEquals("2027-02-08", afterRestore.dueDate)
    }

    @Test
    fun V_TSK_02_subtasksWithDelimitersAndEmojiRoundTripThroughBundleAndRepository() = runTest(testDispatcher) {
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val taskRepo = FakeTaskRepository()
        val vm = PlanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(),
            moveRepository = moveRepo,
            taskRepository = taskRepo,
            personRepository = FakePersonRepository(),
            networkMonitor = FakeNetworkMonitor(true),
        )

        val hostileSubtask1 = "Pack plates, bowls, & mugs || shelf #1"
        val hostileSubtask2 = "Label ##FRAGILE## 📦🚚✅, no commas split!"

        vm.openAddTaskForm()
        var draft = vm.uiState.value.openFormDraft!!.withTitle("Kitchen Fragiles")
            .copy(newSubtaskInput = hostileSubtask1)
            .withAddedSubtask()
        draft = draft.copy(newSubtaskInput = hostileSubtask2)
            .withAddedSubtask()
        draft = draft.withToggledSubtask(draft.subtasks.first().id)

        // Round-trip through real Android Parcel to verify process-death Bundle persistence (G11, S5.5, S5.6)
        val bundle = draft.toBundle()
        val parcel = Parcel.obtain()
        val unparceled: TaskFormDraft
        try {
            bundle.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            val restoredBundle = parcel.readBundle(TaskFormDraft::class.java.classLoader)!!
            unparceled = TaskFormDraft.fromBundle(restoredBundle)
        } finally {
            parcel.recycle()
        }
        assertEquals(2, unparceled.subtasks.size)
        assertEquals(hostileSubtask1, unparceled.subtasks[0].title)
        assertTrue(unparceled.subtasks[0].done)
        assertEquals(hostileSubtask2, unparceled.subtasks[1].title)

        vm.updateFormDraft(unparceled)
        vm.saveTaskForm()

        val savedTask = taskRepo.tasksFlow.value.single()
        assertNull("User-created tasks must have no templateKey", savedTask.templateKey)
        assertEquals(2, savedTask.subtasks.size)
        assertEquals(hostileSubtask1, savedTask.subtasks[0].title)
        assertTrue(savedTask.subtasks[0].done)
        assertEquals(hostileSubtask2, savedTask.subtasks[1].title)
    }

    @Test
    fun S5_02_and_S5_08_recomputePromptCatchUp30OverdueTasksAndUndoRestorePreviousDates() = runTest(testDispatcher) {
        val thirtyOverdueTemplateTasks = (1..30).map { idx ->
            val offset = -(25 + (idx % 20))
            val dueIso = com.smoothmoves.app.core.DateMath.computeDueDate("2027-03-15", offset)
            Task(
                id = "tpl-$idx",
                phaseId = PhaseId.PACKING,
                title = "Template task $idx",
                description = "",
                status = TaskStatus.TODO,
                priority = TaskPriority.MEDIUM,
                dueOffsetDays = offset,
                dueDate = dueIso,
                dueSource = DueSource.TEMPLATE,
                assignedPersonId = null,
                subtasks = emptyList(),
                templateKey = "key_$idx",
                doneAt = null,
                provenance = sampleProvenance,
            )
        }
        val manualTask = Task(
            id = "manual-1",
            phaseId = PhaseId.ADMIN,
            title = "Manual appointment",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.HIGH,
            dueOffsetDays = -14,
            dueDate = "2027-02-15",
            dueSource = DueSource.MANUAL,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = null,
            doneAt = null,
            provenance = sampleProvenance,
        )
        val doneTask = Task(
            id = "done-1",
            phaseId = PhaseId.SUPPLIES,
            title = "Completed task",
            description = "",
            status = TaskStatus.DONE,
            priority = TaskPriority.LOW,
            dueOffsetDays = -45,
            dueDate = "2027-01-29",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = "done_key",
            doneAt = Instant.parse("2027-01-30T00:00:00Z"),
            provenance = sampleProvenance,
        )

        val originalDatesById = thirtyOverdueTemplateTasks.associate { it.id to it.dueDate }
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val taskRepo = FakeTaskRepository(thirtyOverdueTemplateTasks + manualTask + doneTask)
        val clock = FakeClock(LocalDate.of(2027, 3, 10))
        val vm = PlanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = clock,
            moveRepository = moveRepo,
            taskRepository = taskRepo,
            personRepository = FakePersonRepository(),
            networkMonitor = FakeNetworkMonitor(true),
        )

        // S5.8: 30 overdue template tasks trigger Catch up banner
        assertTrue(vm.uiState.value.showCatchUpBanner)
        assertEquals(30, vm.uiState.value.catchUpEligibleCount)

        vm.requestCatchUp()
        assertTrue(vm.uiState.value.showCatchUpConfirm)
        vm.confirmCatchUp()

        val afterCatchUp = taskRepo.tasksFlow.value.associateBy { it.id }
        thirtyOverdueTemplateTasks.forEach { t ->
            assertEquals("2027-03-10", afterCatchUp.getValue(t.id).dueDate)
            assertEquals(DueSource.TEMPLATE, afterCatchUp.getValue(t.id).dueSource)
        }
        assertEquals("2027-02-15", afterCatchUp.getValue("manual-1").dueDate)
        assertEquals("2027-01-29", afterCatchUp.getValue("done-1").dueDate)

        // Undo Catch up restores all 30 original dates
        vm.undoPendingAction()
        val afterUndoCatchUp = taskRepo.tasksFlow.value.associateBy { it.id }
        originalDatesById.forEach { (id, origDate) ->
            assertEquals(origDate, afterUndoCatchUp.getValue(id).dueDate)
        }

        // S5.2: Changing moveDate to 2027-03-22 prompts "Update 30 task dates?" and leaves MANUAL/DONE untouched
        vm.onMoveDateSelected("2027-03-22")
        assertNotNull(vm.uiState.value.pendingDateRecompute)
        assertEquals(30, vm.uiState.value.pendingDateRecompute?.count)
        vm.confirmRecomputeTaskDates()

        val afterRecompute = taskRepo.tasksFlow.value.associateBy { it.id }
        thirtyOverdueTemplateTasks.forEach { t ->
            val expectedShifted = com.smoothmoves.app.core.DateMath.computeDueDate("2027-03-22", t.dueOffsetDays!!)
            assertEquals(expectedShifted, afterRecompute.getValue(t.id).dueDate)
        }
        assertEquals("2027-02-15", afterRecompute.getValue("manual-1").dueDate)
        assertEquals("2027-01-29", afterRecompute.getValue("done-1").dueDate)

        // Applying the same moveDate again is an idempotent no-op
        vm.onMoveDateSelected("2027-03-22")
        assertNull(vm.uiState.value.pendingDateRecompute)
    }
}
