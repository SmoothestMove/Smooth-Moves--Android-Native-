package com.smoothmoves.app.feature.people

import androidx.lifecycle.SavedStateHandle
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.MilestoneProgress
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeSpaceRepository
import com.smoothmoves.app.testutil.FakeTaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleSpacesViewModelTest {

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
    fun V_PPL_01_archivingPersonKeeps5ReferencingBoxesResolvableAndUndoRestores() = runTest(testDispatcher) {
        val sam = Person(
            id = "p-sam",
            name = "Sam",
            initials = "S",
            color = ColorKey.ORANGE,
            linkedUid = null,
            archivedAt = null,
            provenance = sampleProvenance,
        )
        val fiveBoxes = (1..5).map { idx ->
            Box(
                id = "b-$idx",
                shortCode = "K7M2QD4$idx",
                name = "Box $idx",
                items = emptyList(),
                notes = "",
                status = BoxStatus.PACKED,
                personId = sam.id,
                destinationSpaceId = null,
                printedAt = null,
                provenance = sampleProvenance,
            )
        }
        val twoTasks = (1..2).map { idx ->
            Task(
                id = "t-$idx",
                phaseId = PhaseId.PACKING,
                title = "Task $idx",
                description = "",
                status = TaskStatus.TODO,
                priority = TaskPriority.MEDIUM,
                dueOffsetDays = -7,
                dueDate = "2027-03-08",
                dueSource = DueSource.TEMPLATE,
                assignedPersonId = sam.id,
                subtasks = emptyList(),
                templateKey = null,
                doneAt = null,
                provenance = sampleProvenance,
            )
        }

        val personRepo = FakePersonRepository(listOf(sam))
        val spaceRepo = FakeSpaceRepository()
        val boxRepo = FakeBoxRepository(fiveBoxes)
        val taskRepo = FakeTaskRepository(twoTasks)

        val vm = PeopleSpacesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            personRepository = personRepo,
            spaceRepository = spaceRepo,
            boxRepository = boxRepo,
            taskRepository = taskRepo,
        )

        // Active Sam shows 5 boxes and 2 tasks
        assertEquals(1, vm.uiState.value.visiblePeople.size)
        assertEquals(5, vm.uiState.value.visiblePeople.first().assignedBoxCount)
        assertEquals(2, vm.uiState.value.visiblePeople.first().assignedTaskCount)

        // Archive Sam (S2 Acceptance 1)
        vm.archivePerson(sam)
        assertTrue("Hidden from default active list", vm.uiState.value.visiblePeople.isEmpty())
        assertNotNull("Pending Undo event emitted", vm.uiState.value.pendingArchiveUndo)

        // All 5 boxes still resolve Sam as archived (never dangling!)
        val currentPeople = vm.uiState.value.allPeople
        val archivedSam = currentPeople.single()
        assertTrue(archivedSam.isArchived)
        val slices = MilestoneProgress.byPerson(boxRepo.boxesFlow.value, currentPeople)
        assertEquals(1, slices.size)
        assertTrue(slices.single().isArchived)
        assertEquals("Sam", slices.single().person?.name)
        assertEquals(5, slices.single().progress.planned)

        // Show archived reveals Sam
        vm.setShowArchived(true)
        assertEquals(1, vm.uiState.value.visiblePeople.size)
        assertTrue(vm.uiState.value.visiblePeople.single().person.isArchived)

        // Tapping Undo within window restores Sam to active
        vm.setShowArchived(false)
        vm.undoPendingArchive()
        assertNull(vm.uiState.value.pendingArchiveUndo)
        assertEquals(1, vm.uiState.value.visiblePeople.size)
        assertFalse(vm.uiState.value.visiblePeople.single().person.isArchived)
    }

    @Test
    fun S2_duplicateNamesDistinctUuidsColorOrderThisIsMeAndDraftRestoration() = runTest(testDispatcher) {
        // Fresh move starts with 0 people and 6 server-seeded spaces (S2 Acceptance 3)
        val sixSeededSpaces = listOf("kitchen", "living_room", "bedroom", "bathroom", "garage", "basement")
            .map { key ->
                Space(
                    id = "spc-$key",
                    name = key.replace('_', ' ').replaceFirstChar { it.uppercase() },
                    kind = SpaceKind.ROOM,
                    color = ColorKey.BLUE,
                    archivedAt = null,
                    provenance = sampleProvenance,
                )
            }

        val personRepo = FakePersonRepository(emptyList())
        val spaceRepo = FakeSpaceRepository(sixSeededSpaces)
        val savedState = SavedStateHandle()

        val vm = PeopleSpacesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            personRepository = personRepo,
            spaceRepository = spaceRepo,
            boxRepository = FakeBoxRepository(),
            taskRepository = FakeTaskRepository(),
            savedStateHandle = savedState,
        )

        assertEquals(0, vm.uiState.value.allPeople.size)
        assertEquals(6, vm.uiState.value.allSpaces.size)

        // First person "Sam" gets ORANGE and "This is me"
        vm.openAddPerson()
        assertEquals(ColorKey.ORANGE, vm.uiState.value.personDraft?.color)
        vm.updatePersonDraft(
            vm.uiState.value.personDraft!!
                .withUpdatedName("Sam")
                .copy(isLinkedToMe = true),
        )
        assertFalse(vm.uiState.value.hasDuplicatePersonNameWarning)
        vm.savePersonForm()

        val firstSam = vm.uiState.value.allPeople.single()
        assertTrue(Ids.isValidUuidV4(firstSam.id))
        assertEquals("S", firstSam.initials)
        assertEquals("uid-me", firstSam.linkedUid)

        // Second person also named "Sam" (S2 Acceptance 2): gets BLUE, triggers non-blocking warning, saves distinct UUID, transfers "This is me"
        vm.openAddPerson()
        assertEquals(ColorKey.BLUE, vm.uiState.value.personDraft?.color)
        vm.updatePersonDraft(
            vm.uiState.value.personDraft!!
                .withUpdatedName("Sam")
                .copy(isLinkedToMe = true),
        )
        assertTrue("Duplicate name warning must show on second Sam", vm.uiState.value.hasDuplicatePersonNameWarning)

        // Verify draft survives ViewModel recreation via SavedStateHandle (G23)
        val recreatedVm = PeopleSpacesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            personRepository = personRepo,
            spaceRepository = spaceRepo,
            boxRepository = FakeBoxRepository(),
            taskRepository = FakeTaskRepository(),
            savedStateHandle = savedState,
        )
        assertEquals("Sam", recreatedVm.uiState.value.personDraft?.name)
        assertTrue(recreatedVm.uiState.value.hasDuplicatePersonNameWarning)
        recreatedVm.savePersonForm()

        val allPeople = recreatedVm.uiState.value.allPeople
        assertEquals(2, allPeople.size)
        assertNotEquals(allPeople[0].id, allPeople[1].id)
        val secondSam = allPeople.first { it.id != firstSam.id }
        val updatedFirstSam = allPeople.first { it.id == firstSam.id }
        assertNull("Previous linkedUid cleared when reassigned", updatedFirstSam.linkedUid)
        assertEquals("uid-me", secondSam.linkedUid)
    }
}
