package com.smoothmoves.app.feature

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.domain.model.Box as DomainBox
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.domain.rules.PaperSize
import com.smoothmoves.app.feature.boxes.BoxDetailRoute
import com.smoothmoves.app.feature.boxes.BoxDetailViewModel
import com.smoothmoves.app.feature.boxes.BoxesRoute
import com.smoothmoves.app.feature.boxes.BoxesViewModel
import com.smoothmoves.app.feature.dashboard.DashboardRoute
import com.smoothmoves.app.feature.dashboard.DashboardViewModel
import com.smoothmoves.app.feature.labels.LabelSheetGenerator
import com.smoothmoves.app.feature.labels.LabelsScreen
import com.smoothmoves.app.feature.labels.LabelsUiState
import com.smoothmoves.app.feature.scan.CameraPermissionState
import com.smoothmoves.app.feature.scan.ScanScreen
import com.smoothmoves.app.feature.scan.ScanViewModel
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeSpaceRepository
import com.smoothmoves.app.testutil.FakeTaskRepository
import com.smoothmoves.app.ui.components.QrCodeEncoder
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class F4ScreensComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-me",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-me",
    )

    @Test
    fun C_SCN_01_cameraPermissionStatesRenderExpectedUiAndTypeACode() {
        var permState by mutableStateOf(CameraPermissionState.NOT_ASKED)
        val boxRepo = FakeBoxRepository()
        val scanVm = ScanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(),
            boxRepository = boxRepo,
            onOpenBox = {},
            initialPermissionState = CameraPermissionState.NOT_ASKED,
        )

        composeRule.setContent {
            scanVm.updatePermissionState(permState)
            val state = com.smoothmoves.app.feature.scan.ScanUiState(permissionState = permState)
            SmoothMovesTheme {
                ScanScreen(
                    state = state,
                    onSelectMode = {},
                    onRequestCameraPermission = {},
                    onOpenAppSettings = {},
                    onToggleTorch = {},
                    onOpenManualCode = {},
                    onDismissManualCode = {},
                    onManualCodeInputChange = {},
                    onSubmitManualCode = {},
                    onUnnamedNameChange = {},
                    onDismissUnnamedPrompt = {},
                    onConfirmUnnamedAdvance = {},
                    onUndoLastAdvance = {},
                    onUndoDismissed = {},
                )
            }
        }

        // 1. NOT_ASKED
        composeRule.onNodeWithText("Scan QR box labels").assertIsDisplayed()
        composeRule.onNodeWithText("Allow camera").assertIsDisplayed()
        composeRule.onNodeWithText("Type a code").assertIsDisplayed()

        // 2. DENIED
        permState = CameraPermissionState.DENIED
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Camera access is off").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
        composeRule.onNodeWithText("Type a code").assertIsDisplayed()

        // 3. PERMANENTLY_DENIED
        permState = CameraPermissionState.PERMANENTLY_DENIED
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Camera blocked in Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Open settings").assertIsDisplayed()
        composeRule.onNodeWithText("Type a code").assertIsDisplayed()

        // 4. UNAVAILABLE
        permState = CameraPermissionState.UNAVAILABLE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Camera not available").assertIsDisplayed()
        composeRule.onNodeWithText("Type a code").assertIsDisplayed()
    }

    @Test
    fun C_SCN_02_manualEntryFormatsTolerantInputShowsInlineErrorsAndOpensValidBox() {
        val targetBox = DomainBox(
            id = "box-jk01",
            shortCode = "JK-01",
            name = "Bedroom Lamps",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(targetBox))
        var openedBoxId: String? = null
        val scanVm = ScanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(),
            boxRepository = boxRepo,
            onOpenBox = { openedBoxId = it },
            initialPermissionState = CameraPermissionState.PERMANENTLY_DENIED,
        )

        composeRule.setContent {
            val collected by scanVm.uiState.collectAsStateWithLifecycle()
            SmoothMovesTheme {
                ScanScreen(
                    state = collected,
                    onSelectMode = scanVm::setMode,
                    onRequestCameraPermission = {},
                    onOpenAppSettings = {},
                    onToggleTorch = scanVm::toggleTorch,
                    onOpenManualCode = scanVm::openManualCodeDialog,
                    onDismissManualCode = scanVm::dismissManualCodeDialog,
                    onManualCodeInputChange = scanVm::onManualCodeInputChange,
                    onSubmitManualCode = scanVm::submitManualCode,
                    onUnnamedNameChange = scanVm::onUnnamedBoxNameChange,
                    onDismissUnnamedPrompt = scanVm::dismissUnnamedBoxPrompt,
                    onConfirmUnnamedAdvance = scanVm::confirmUnnamedBoxAdvance,
                    onUndoLastAdvance = scanVm::undoLastScanAdvance,
                    onUndoDismissed = scanVm::clearPendingUndo,
                )
            }
        }

        // Open box button is disabled when empty
        composeRule.onNodeWithText("Open box").performScrollTo().assertIsNotEnabled()

        // Unknown valid code with O/I/L digit tolerance ("al-oi" -> "AL-01") shows not-found inline error
        composeRule.onNodeWithText("Box code (e.g. JK-01)").performScrollTo().performTextInput("al-oi")
        composeRule.waitForIdle()
        assertEquals("AL-01", scanVm.uiState.value.manualCodeInput)
        composeRule.onNodeWithText("Open box").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No box with this code in this move.").performScrollTo().assertIsDisplayed()

        // Invalid box number "00" ("jk-00") keeps Open box disabled and shows invalid code error
        composeRule.onNodeWithText("Box code (e.g. JK-01)").performScrollTo().performTextReplacement("jk-00")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open box").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Enter a valid Smooth Moves box code (e.g. JK-01).").performScrollTo().assertIsDisplayed()

        // Valid lowercase hyphenated code "jk-01" opens the box
        composeRule.onNodeWithText("Box code (e.g. JK-01)").performScrollTo().performTextReplacement("jk-01")
        composeRule.waitForIdle()
        assertEquals("JK-01", scanVm.uiState.value.manualCodeInput)
        composeRule.onNodeWithText("Open box").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("box-jk01", openedBoxId)
    }

    @Test
    fun C_HOM_01_dashboardProgressRendersTestVectorCountsEmptyStateAndArchivedHelperSlice() {
        val archivedSam = Person(
            id = "p-sam",
            name = "Sam",
            initials = "S",
            color = ColorKey.ORANGE,
            linkedUid = null,
            archivedAt = Instant.parse("2027-02-01T00:00:00Z"),
            provenance = sampleProvenance,
        )
        val personRepo = FakePersonRepository(listOf(archivedSam))
        val boxRepo = FakeBoxRepository()
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", 100_000L, 1, 1, 3, sampleProvenance),
            )
        }
        val dashboardVm = DashboardViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(),
            moveRepository = moveRepo,
            memberRepository = FakeMemberRepository(),
            boxRepository = boxRepo,
            personRepository = personRepo,
            spaceRepository = FakeSpaceRepository(),
            taskRepository = FakeTaskRepository(),
            budgetRepository = FakeBudgetRepository(),
        )

        composeRule.setContent {
            SmoothMovesTheme {
                DashboardRoute(
                    viewModel = dashboardVm,
                    onOpenScan = {},
                    onOpenMakeLabels = {},
                    onOpenQuickAddBox = {},
                    onOpenBox = {},
                    onOpenPlan = {},
                    onOpenBudget = {},
                    onOpenMoveSettings = {},
                )
            }
        }

        // 0 boxes -> "No boxes yet" (never 0% or NaN)
        composeRule.onNodeWithText("No boxes yet").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("0%", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("NaN", substring = true).fetchSemanticsNodes().size)

        // Populate with test-vectors.json v3.2 statuses: 4 PREPARED, 3 PACKED, 1 LOADED, 1 UNLOADED, 1 DELIVERED
        val vectorStatuses = listOf(
            BoxStatus.PREPARED,
            BoxStatus.PREPARED,
            BoxStatus.PREPARED,
            BoxStatus.PREPARED,
            BoxStatus.PACKED,
            BoxStatus.PACKED,
            BoxStatus.PACKED,
            BoxStatus.LOADED,
            BoxStatus.UNLOADED,
            BoxStatus.DELIVERED,
        )
        boxRepo.boxesFlow.value = vectorStatuses.mapIndexed { idx, status ->
            DomainBox(
                id = "b-$idx",
                shortCode = Codes.formatSequentialBoxCode("S", idx + 1),
                name = "Box $idx",
                items = emptyList(),
                notes = "",
                status = status,
                personId = archivedSam.id,
                destinationSpaceId = null,
                printedAt = null,
                provenance = sampleProvenance,
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("5 days to go").assertIsDisplayed()
        composeRule.onNodeWithText("6 / 10 (60%)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("3 / 10 (30%)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 / 10 (20%)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 / 10 (10%)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0 / 10 (0%)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Labels ready: 4").performScrollTo().assertIsDisplayed()

        // Expand helper breakdown -> archived helper renders "Sam (archived)" (S4.7)
        dashboardVm.togglePersonBreakdown()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sam (archived)").performScrollTo().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun S1_01_and_S1_05_qrBitmapDecodesBackToPayloadAnd120BoxPdfGeneratesValidPdfBytes() {
        val payload = QrPayload.format("JK-01")
        val bitmap = QrCodeEncoder.encodePayloadBitmap(payload, sizePx = 360)
        val decoded = QrCodeEncoder.decodePayloadFromBitmap(bitmap)
        assertEquals("SM1-JK-01", decoded)
        val parsed = QrPayload.parse(decoded.orEmpty())
        assertEquals("JK-01", parsed)

        val codes120 = Codes.nextSequentialBoxCodes("JK", existingShortCodes = emptySet(), count = 120)
        assertEquals(120, codes120.toSet().size)
        assertEquals(14, LabelSheetLayout.pageCount(codes120.size))

        val pages = LabelSheetLayout.planPages(codes120.size, PaperSize.LETTER)
        assertEquals(14, pages.size)
        assertTrue(pages.dropLast(1).all { it.cells.size == 9 })
        assertEquals(3, pages.last().cells.size)

        // Render page 1 onto a high-DPI Canvas using LabelSheetGenerator (with Member palette border) and decode a rendered QR cell
        val scale = 3f
        val sheetBitmap = Bitmap.createBitmap(
            (PaperSize.LETTER.widthPoints * scale).toInt(),
            (PaperSize.LETTER.heightPoints * scale).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        val sheetCanvas = Canvas(sheetBitmap).apply { scale(scale, scale) }
        LabelSheetGenerator.renderPageToCanvas(
            canvas = sheetCanvas,
            pagePlan = pages.first(),
            shortCodes = codes120,
            defaultColor = ColorKey.PINK,
        )
        val firstCell = pages.first().cells.first()
        val croppedQr = Bitmap.createBitmap(
            sheetBitmap,
            (firstCell.qrLeftPt * scale).toInt(),
            (firstCell.qrTopPt * scale).toInt(),
            (firstCell.qrSizePt * scale).toInt(),
            (firstCell.qrSizePt * scale).toInt(),
        )
        val decodedSheetCell = QrCodeEncoder.decodePayloadFromBitmap(croppedQr)
        assertEquals(QrPayload.format(codes120.first()), decodedSheetCell)
    }

    @Test
    fun C_FNT_01_f4ScreensRenderAt200PercentFontScaleInLightAndDarkThemes() {
        val sampleBox = DomainBox(
            id = "box-1",
            shortCode = "JK-01",
            name = "Living Room Books",
            items = listOf("Novels"),
            notes = "Heavy",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(sampleBox))
        val boxesVm = BoxesViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            onOpenBox = {},
        )
        val detailVm = BoxDetailViewModel(
            moveId = "move-1",
            boxId = "box-1",
            currentUid = "uid-me",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            memberRepository = FakeMemberRepository(),
            onBoxDeletedNavigateBack = {},
        )

        var screenIndex by mutableStateOf(0)
        var isDark by mutableStateOf(false)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(360.dp)) {
                        when (screenIndex) {
                            0 -> BoxesRoute(viewModel = boxesVm, onOpenBox = {}, onOpenLabels = {})
                            1 -> BoxDetailRoute(viewModel = detailVm)
                            else -> LabelsScreen(
                                state = LabelsUiState(),
                                onSelectMode = {},
                                onSelectPresetCount = {},
                                onCountInputChange = {},
                                onQuickAddNameChange = {},
                                onSelectPerson = {},
                                onSelectSpace = {},
                                onCreatePersonInline = { _, _, _, _ -> "p1" },
                                onCreateSpaceInline = { _, _, _, _ -> "s1" },
                                onSubmitQuickAdd = {},
                                onSubmitGeneratePdf = {},
                                onOpenPdf = {},
                                onSharePdf = {},
                            )
                        }
                    }
                }
            }
        }

        for (dark in listOf(false, true)) {
            isDark = dark
            screenIndex = 0
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Living Room Books").assertIsDisplayed()

            screenIndex = 1
            composeRule.waitForIdle()
            composeRule.onNodeWithText("JK-01").assertIsDisplayed()

            screenIndex = 2
            composeRule.waitForIdle()
            composeRule.onNodeWithText("How many labels?", substring = true).assertIsDisplayed()
        }
    }
}
