package com.smoothmoves.app.feature.boxes

import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.feature.dashboard.DashboardViewModel
import com.smoothmoves.app.feature.labels.GeneratedLabelSheet
import com.smoothmoves.app.feature.labels.LabelPdfExporter
import com.smoothmoves.app.feature.labels.LabelsViewModel
import com.smoothmoves.app.feature.people.PeopleSpacesViewModel
import com.smoothmoves.app.feature.scan.ScanFeedbackBanner
import com.smoothmoves.app.feature.scan.ScanMode
import com.smoothmoves.app.feature.scan.ScanViewModel
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BoxesAndScanViewModelTest {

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
    fun V_BOX_01_forwardByOneCallsRepositoryOnceWhileSkipAndBackwardRequireConfirmation() = runTest(testDispatcher) {
        val initialBox = Box(
            id = "box-1",
            shortCode = "JK-01",
            name = "Kitchen 3",
            items = listOf("Plates"),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(initialBox))
        val vm = BoxDetailViewModel(
            moveId = "move-1",
            boxId = "box-1",
            currentUid = "uid-me",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            memberRepository = FakeMemberRepository(),
            onBoxDeletedNavigateBack = {},
        )

        // Forward-by-one (PACKED -> LOADED) executes immediately with 1 batch call
        vm.requestStatusChange(BoxStatus.LOADED)
        assertEquals(1, boxRepo.changeBoxStatusCallCount)
        assertNull(vm.uiState.value.pendingStatusJump)
        assertEquals(BoxStatus.LOADED, vm.uiState.value.box?.status)
        assertEquals(1, vm.uiState.value.history.size)
        assertEquals(BoxStatus.LOADED, vm.uiState.value.history.first().toStatus)

        // Skipping ahead (LOADED -> UNPACKED) requires confirmation first
        vm.requestStatusChange(BoxStatus.UNPACKED)
        assertEquals(1, boxRepo.changeBoxStatusCallCount)
        assertEquals(
            PendingStatusJump(fromStatus = BoxStatus.LOADED, toStatus = BoxStatus.UNPACKED),
            vm.uiState.value.pendingStatusJump,
        )
        assertEquals(BoxStatus.LOADED, vm.uiState.value.box?.status)

        vm.confirmStatusJump()
        assertEquals(2, boxRepo.changeBoxStatusCallCount)
        assertNull(vm.uiState.value.pendingStatusJump)
        assertEquals(BoxStatus.UNPACKED, vm.uiState.value.box?.status)

        // Going backward (UNPACKED -> PACKED) also requires confirmation first
        vm.requestStatusChange(BoxStatus.PACKED)
        assertEquals(2, boxRepo.changeBoxStatusCallCount)
        assertEquals(
            PendingStatusJump(fromStatus = BoxStatus.UNPACKED, toStatus = BoxStatus.PACKED),
            vm.uiState.value.pendingStatusJump,
        )
    }

    @Test
    fun V_BOX_02_undoAppliesReverseStatusChangeWithUndoSourceAndPreservesBothHistoryEntries() = runTest(testDispatcher) {
        val initialBox = Box(
            id = "box-undo",
            shortCode = "AL-02",
            name = "Books",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(initialBox))
        val vm = BoxDetailViewModel(
            moveId = "move-1",
            boxId = "box-undo",
            currentUid = "uid-me",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            memberRepository = FakeMemberRepository(),
            onBoxDeletedNavigateBack = {},
        )

        vm.requestStatusChange(BoxStatus.LOADED)
        assertEquals(BoxStatus.LOADED, vm.uiState.value.box?.status)
        assertNotNull(vm.uiState.value.pendingUndo)

        vm.undoPendingAction()
        assertEquals(BoxStatus.PACKED, vm.uiState.value.box?.status)
        assertNull(vm.uiState.value.pendingUndo)
        assertEquals(2, vm.uiState.value.history.size)
        val undoEntry = vm.uiState.value.history[0]
        val tapEntry = vm.uiState.value.history[1]
        assertEquals(ActivitySource.UNDO, undoEntry.source)
        assertEquals(BoxStatus.LOADED, undoEntry.fromStatus)
        assertEquals(BoxStatus.PACKED, undoEntry.toStatus)
        assertEquals(ActivitySource.TAP, tapEntry.source)
        assertEquals(BoxStatus.PACKED, tapEntry.fromStatus)
        assertEquals(BoxStatus.LOADED, tapEntry.toStatus)
    }

    @Test
    fun V_BOX_03_quickScanUnnamedPreparedBoxPromptsForNameAndSavesWithPackedStatus() = runTest(testDispatcher) {
        val unnamedPrepared = Box(
            id = "box-prep",
            shortCode = "JK-01",
            name = "",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PREPARED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val clock = FakeClock()
        val boxRepo = FakeBoxRepository(listOf(unnamedPrepared))
        val scanVm = ScanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = clock,
            boxRepository = boxRepo,
            onOpenBox = {},
        )
        scanVm.setMode(ScanMode.MOVE_FORWARD)

        scanVm.onBarcodeDetected("SM1-JK-01")
        assertNotNull("Unnamed PREPARED box must prompt for a name", scanVm.uiState.value.unnamedBoxPromptTarget)
        assertEquals(0, boxRepo.changeBoxStatusCallCount)
        assertEquals(BoxStatus.PREPARED, boxRepo.boxesFlow.value.single().status)

        scanVm.onUnnamedBoxNameChange("Pantry Jars")
        scanVm.confirmUnnamedBoxAdvance()

        assertNull(scanVm.uiState.value.unnamedBoxPromptTarget)
        assertEquals(1, boxRepo.changeBoxStatusCallCount)
        val updated = boxRepo.boxesFlow.value.single()
        assertEquals("Pantry Jars", updated.name)
        assertEquals(BoxStatus.PACKED, updated.status)
        val entry = boxRepo.activityFlow.value.first()
        assertEquals(ActivitySource.SCAN, entry.source)
        assertEquals(BoxStatus.PACKED, entry.toStatus)
    }

    @Test
    fun S1_03_and_S1_04_scannerDebouncesSamePayloadFor1500msAndRejectsNonSmoothMovesQr() = runTest(testDispatcher) {
        val box = Box(
            id = "box-scan",
            shortCode = "JK-01",
            name = "Hall Closet",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val clock = FakeClock()
        val boxRepo = FakeBoxRepository(listOf(box))
        var openedId: String? = null
        val scanVm = ScanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = clock,
            boxRepository = boxRepo,
            onOpenBox = { openedId = it },
        )
        scanVm.setMode(ScanMode.MOVE_FORWARD)

        // Same QR held in view for < 1.5 s produces only ONE advance (PACKED -> LOADED)
        scanVm.onBarcodeDetected("SM1-JK-01")
        clock.advanceMillis(500L)
        scanVm.onBarcodeDetected("SM1-JK-01")
        clock.advanceMillis(900L)
        scanVm.onBarcodeDetected("SM1-JK-01")
        assertEquals(1, boxRepo.changeBoxStatusCallCount)
        assertEquals(BoxStatus.LOADED, boxRepo.boxesFlow.value.single().status)

        // Non-Smooth-Moves QR is accepted immediately (different payload) and rejected cleanly
        scanVm.onBarcodeDetected("https://example.com")
        val errorBanner = scanVm.uiState.value.feedbackBanner as? ScanFeedbackBanner.ErrorMessage
        assertNotNull(errorBanner)
        assertEquals(R.string.error_qr_not_smooth_moves, errorBanner?.messageRes)
        assertEquals(1, boxRepo.changeBoxStatusCallCount)
        assertNull(openedId)

        // Undo from ScanViewModel applies reverse with source = UNDO
        scanVm.undoLastScanAdvance()
        assertEquals(BoxStatus.PACKED, boxRepo.boxesFlow.value.single().status)
        assertEquals(ActivitySource.UNDO, boxRepo.activityFlow.value.first().source)
    }

    @Test
    fun S4_05_and_S1_05_statusRepairRuleAnd120DistinctLabelBatchCreation() = runTest(testDispatcher) {
        // S4.5: Divergent box status is repaired to latest ActivityEntry.toStatus
        val staleBox = Box(
            id = "box-stale",
            shortCode = "JK-01",
            name = "Stale Box",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val latestActivity = ActivityEntry(
            id = "act-latest",
            boxId = "box-stale",
            boxLabel = "Stale Box (JK-01)",
            fromStatus = BoxStatus.LOADED,
            toStatus = BoxStatus.DELIVERED,
            source = ActivitySource.SCAN,
            at = Instant.parse("2027-02-01T10:00:00Z"),
            by = "uid-other",
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(staleBox), listOf(latestActivity))
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Our Move", "uid-me", "2027-03-15", "USD", null, 2, 1, 3, sampleProvenance),
            )
        }
        val dashboardVm = DashboardViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(),
            moveRepository = moveRepo,
            memberRepository = FakeMemberRepository(),
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            taskRepository = FakeTaskRepository(),
            budgetRepository = FakeBudgetRepository(),
        )
        assertEquals(1, boxRepo.repairBoxStatusCallCount)
        assertEquals(BoxStatus.DELIVERED, boxRepo.boxesFlow.value.single().status)
        assertEquals(1, dashboardVm.uiState.value.totalBoxesCount)

        // S1.5: Creating 120 labels at once produces 120 distinct PREPARED boxes and 14 PDF pages (9 labels/page)
        val batchRepo = FakeBoxRepository()
        val fakeExporter = LabelPdfExporter { labels, _ ->
            Result.success(
                GeneratedLabelSheet(
                    shareUriString = "content://com.smoothmoves.app.debug.fileprovider/labels/sheet.pdf",
                    pageCount = LabelSheetLayout.pageCount(labels.size),
                    labelCount = labels.size,
                ),
            )
        }
        val labelsVm = LabelsViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            boxRepository = batchRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            labelPdfExporter = fakeExporter,
            onBoxQuickCreated = {},
            userInitialsFallback = "JK",
        )
        assertEquals("9", labelsVm.uiState.value.labelCountInput)
        labelsVm.onCountInputChange("120")
        assertEquals(14, labelsVm.uiState.value.pagePreviewCount)
        assertEquals("JK-01", labelsVm.uiState.value.nextCodePreview)
        labelsVm.submitGenerateLabelsAndPdf()

        assertEquals(120, batchRepo.boxesFlow.value.size)
        assertEquals(120, batchRepo.boxesFlow.value.map { it.shortCode }.toSet().size)
        assertEquals("JK-01", batchRepo.boxesFlow.value.first().shortCode)
        assertEquals("JK-120", batchRepo.boxesFlow.value.last().shortCode)
        assertTrue(batchRepo.boxesFlow.value.all { it.status == BoxStatus.PREPARED && it.printedAt != null })
        assertEquals(14, labelsVm.uiState.value.generatedSheet?.pageCount)

        // V-CON-01: All F3 & F4 ViewModels construct cleanly with fakes and zero Firebase classes
        val peopleVm = PeopleSpacesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            boxRepository = batchRepo,
            taskRepository = FakeTaskRepository(),
        )
        val boxesVm = BoxesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            boxRepository = batchRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            onOpenBox = {},
        )
        assertEquals(120, boxesVm.uiState.value.allBoxesCount)
        assertTrue(peopleVm.uiState.value.visiblePeople.isEmpty())
    }
}
