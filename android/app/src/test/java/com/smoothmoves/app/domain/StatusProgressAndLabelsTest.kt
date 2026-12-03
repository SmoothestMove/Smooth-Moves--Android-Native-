package com.smoothmoves.app.domain

import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.BoxesProgress
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.domain.rules.MilestoneProgress
import com.smoothmoves.app.domain.rules.PaperSize
import com.smoothmoves.app.domain.rules.StatusRules
import com.smoothmoves.app.domain.rules.StatusTransition
import com.smoothmoves.app.testutil.TestJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StatusProgressAndLabelsTest {

    private val vectors: Map<String, Any?> = TestJson.loadResourceObject("test-vectors.json")
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-a",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-a",
    )

    @Test
    fun U_ST_01_statusRulesNextStepAndConfirmationRules() {
        assertEquals(BoxStatus.PACKED, StatusRules.nextStep(BoxStatus.PREPARED))
        assertEquals(BoxStatus.LOADED, StatusRules.nextStep(BoxStatus.PACKED))
        assertEquals(BoxStatus.DELIVERED, StatusRules.nextStep(BoxStatus.LOADED))
        assertEquals(BoxStatus.UNPACKED, StatusRules.nextStep(BoxStatus.DELIVERED))
        assertNull(StatusRules.nextStep(BoxStatus.UNPACKED))
        assertNull(StatusRules.nextStep(BoxStatus.UNKNOWN))

        // Forward by 1 requires no confirmation
        val forwardOne = StatusRules.evaluateTransition(BoxStatus.PACKED, BoxStatus.LOADED)
        assertTrue(forwardOne is StatusTransition.Immediate)
        assertFalse(forwardOne.requiresConfirmation)

        // Skipping forward > 1 requires confirmation
        val skipAhead = StatusRules.evaluateTransition(BoxStatus.PREPARED, BoxStatus.LOADED)
        assertTrue(skipAhead is StatusTransition.RequiresConfirmation)
        assertTrue(skipAhead.requiresConfirmation)

        // Going backward requires confirmation
        val backward = StatusRules.evaluateTransition(BoxStatus.DELIVERED, BoxStatus.PACKED)
        assertTrue(backward is StatusTransition.RequiresConfirmation)
        assertTrue(backward.requiresConfirmation)

        // Same status is a no-op
        assertEquals(StatusTransition.NoChange, StatusRules.evaluateTransition(BoxStatus.PACKED, BoxStatus.PACKED))

        // Repair rule (Contract §4)
        val outOfSyncBox = testBox("b1", BoxStatus.PACKED)
        val latestEntry = ActivityEntry(
            id = "e1",
            boxId = "b1",
            boxLabel = "Kitchen (K7M2-QD4X)",
            fromStatus = BoxStatus.PACKED,
            toStatus = BoxStatus.LOADED,
            source = ActivitySource.SCAN,
            at = Instant.parse("2027-01-02T00:00:00Z"),
            by = "uid-a",
            provenance = sampleProvenance,
        )
        assertEquals(BoxStatus.LOADED, StatusRules.repairTargetStatus(outOfSyncBox, latestEntry))
        assertNull(StatusRules.repairTargetStatus(outOfSyncBox.copy(status = BoxStatus.LOADED), latestEntry))
    }

    @Test
    fun U_ST_02_unknownStoredEnumsMapToFallbackAndAreNeverEmittedByToStorage() {
        assertEquals(BoxStatus.UNKNOWN, BoxStatus.fromStorage("CORRUPT_STATUS"))
        assertEquals(BoxStatus.UNKNOWN, BoxStatus.fromStorage(null))
        assertEquals(BoxStatus.PACKED, BoxStatus.fromStorage("packed"))

        assertEquals(MoveRole.UNKNOWN, MoveRole.fromStorage("SUPERADMIN"))
        assertEquals(ColorKey.UNKNOWN, ColorKey.fromStorage("#FF0000"))
        assertEquals(SpaceKind.UNKNOWN, SpaceKind.fromStorage("GARAGE_CUSTOM"))
        assertEquals(ActivitySource.UNKNOWN, ActivitySource.fromStorage("VOICE"))
        assertEquals(PhaseId.UNKNOWN, PhaseId.fromStorage("future_phase"))
        assertEquals(TaskStatus.UNKNOWN, TaskStatus.fromStorage("ARCHIVED"))
        assertEquals(TaskPriority.UNKNOWN, TaskPriority.fromStorage("URGENT"))
        assertEquals(DueSource.UNKNOWN, DueSource.fromStorage("AI"))

        val unwriteableCalls = listOf<() -> String>(
            { BoxStatus.UNKNOWN.toStorage() },
            { MoveRole.UNKNOWN.toStorage() },
            { ColorKey.UNKNOWN.toStorage() },
            { SpaceKind.UNKNOWN.toStorage() },
            { ActivitySource.UNKNOWN.toStorage() },
            { PhaseId.UNKNOWN.toStorage() },
            { TaskStatus.UNKNOWN.toStorage() },
            { TaskPriority.UNKNOWN.toStorage() },
            { DueSource.UNKNOWN.toStorage() },
        )
        unwriteableCalls.forEach { call ->
            val threw = runCatching { call() }.isFailure
            assertTrue("Expected UNKNOWN.toStorage() to throw", threw)
        }

        BoxStatus.PIPELINE.forEach { status ->
            assertEquals(status.name, status.toStorage())
        }
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_PRG_01_milestoneProgressMatchesVectorsIsMonotonicAndSupportsPersonAndSpaceSubsets() {
        val progressSection = vectors["progress"] as Map<String, Any?>
        val boxStatusStrings = progressSection["boxes"] as List<String>
        val expected = progressSection["expected"] as Map<String, Any?>

        val archivedPerson = Person(
            id = "p-sam",
            name = "Sam",
            initials = "S",
            color = ColorKey.ORANGE,
            linkedUid = null,
            archivedAt = Instant.parse("2027-02-01T00:00:00Z"),
            provenance = sampleProvenance,
        )
        val activeSpace = Space(
            id = "spc-kitchen",
            name = "Kitchen",
            kind = SpaceKind.ROOM,
            color = ColorKey.BLUE,
            archivedAt = null,
            provenance = sampleProvenance,
        )

        val boxes = boxStatusStrings.mapIndexed { idx, rawStatus ->
            testBox(
                id = "box-$idx",
                status = BoxStatus.fromStorage(rawStatus),
                personId = if (idx < 6) archivedPerson.id else null,
                spaceId = if (idx % 2 == 0) activeSpace.id else null,
            )
        }

        val result = MilestoneProgress.milestoneProgress(boxes) as BoxesProgress.Populated
        assertEquals((expected["planned"] as Long).toInt(), result.planned)
        assertEquals((expected["labelsReady"] as Long).toInt(), result.labelsReady)

        val expPacked = expected["packed"] as Map<String, Long>
        val expLoaded = expected["loaded"] as Map<String, Long>
        val expDelivered = expected["delivered"] as Map<String, Long>
        val expUnpacked = expected["unpacked"] as Map<String, Long>

        assertEquals(expPacked["n"]!!.toInt(), result.packed.count)
        assertEquals(expPacked["pct"]!!.toInt(), result.packed.percent)
        assertEquals(expLoaded["n"]!!.toInt(), result.loaded.count)
        assertEquals(expLoaded["pct"]!!.toInt(), result.loaded.percent)
        assertEquals(expDelivered["n"]!!.toInt(), result.delivered.count)
        assertEquals(expDelivered["pct"]!!.toInt(), result.delivered.percent)
        assertEquals(expUnpacked["n"]!!.toInt(), result.unpacked.count)
        assertEquals(expUnpacked["pct"]!!.toInt(), result.unpacked.percent)

        // Contract invariant 3: Packed >= Loaded >= Delivered >= Unpacked <= planned
        assertTrue(result.packed.count >= result.loaded.count)
        assertTrue(result.loaded.count >= result.delivered.count)
        assertTrue(result.delivered.count >= result.unpacked.count)
        assertTrue(result.packed.count <= result.planned)

        // Contract invariant 7 & S4: archived person still resolves in subset breakdown
        val personSlices = MilestoneProgress.byPerson(boxes, listOf(archivedPerson))
        assertEquals(2, personSlices.size)
        val samSlice = personSlices.first { it.person?.id == archivedPerson.id }
        assertTrue(samSlice.isArchived)
        assertEquals(6, samSlice.progress.planned)
        assertEquals(2, samSlice.progress.packed.count)
        assertEquals(33, samSlice.progress.packed.percent) // 2/6 = 33.33% -> rounded down to 33%

        val spaceSlices = MilestoneProgress.bySpace(boxes, listOf(activeSpace))
        assertEquals(2, spaceSlices.size)
        val kitchenSlice = spaceSlices.first { it.space?.id == activeSpace.id }
        assertFalse(kitchenSlice.isArchived)
        assertEquals(5, kitchenSlice.progress.planned)
    }

    @Test
    fun U_PRG_02_emptyInputYieldsEmptyProgressWithoutZeroPercentOrNaN() {
        val result = MilestoneProgress.milestoneProgress(emptyList())
        assertTrue(result is BoxesProgress.Empty)
        assertEquals(0, result.planned)
        assertEquals(0, result.labelsReady)
        assertTrue(MilestoneProgress.byPerson(emptyList(), emptyList()).isEmpty())
        assertTrue(MilestoneProgress.bySpace(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun U_LBL_01_labelSheetLayout12PerPage10PagesFor120AndStaysInsideMargins() {
        assertEquals(0, LabelSheetLayout.pageCount(0))
        assertEquals(1, LabelSheetLayout.pageCount(1))
        assertEquals(1, LabelSheetLayout.pageCount(12))
        assertEquals(2, LabelSheetLayout.pageCount(13))
        assertEquals(10, LabelSheetLayout.pageCount(120))

        listOf(PaperSize.LETTER, PaperSize.A4).forEach { paper ->
            val pages = LabelSheetLayout.planPages(120, paper)
            assertEquals(10, pages.size)
            pages.forEachIndexed { pageIndex, page ->
                assertEquals(pageIndex, page.pageIndex)
                assertEquals(12, page.cells.size)
                page.cells.forEach { cell ->
                    assertTrue(
                        "leftPt ${cell.leftPt} must be >= margin 36pt on $paper",
                        cell.leftPt >= LabelSheetLayout.MIN_MARGIN_PT - 0.01f,
                    )
                    assertTrue(
                        "topPt ${cell.topPt} must be >= margin 36pt on $paper",
                        cell.topPt >= LabelSheetLayout.MIN_MARGIN_PT - 0.01f,
                    )
                    assertTrue(
                        "rightPt ${cell.rightPt} must stay within right margin on $paper",
                        cell.rightPt <= paper.widthPoints - LabelSheetLayout.MIN_MARGIN_PT + 0.01f,
                    )
                    assertTrue(
                        "bottomPt ${cell.bottomPt} must stay within bottom margin on $paper",
                        cell.bottomPt <= paper.heightPoints - LabelSheetLayout.MIN_MARGIN_PT + 0.01f,
                    )
                }
            }
        }
    }

    private fun testBox(
        id: String,
        status: BoxStatus,
        personId: String? = null,
        spaceId: String? = null,
    ): Box = Box(
        id = id,
        shortCode = "K7M2QD4X",
        name = "Kitchen",
        items = emptyList(),
        notes = "",
        status = status,
        personId = personId,
        destinationSpaceId = spaceId,
        printedAt = null,
        provenance = sampleProvenance,
    )
}
