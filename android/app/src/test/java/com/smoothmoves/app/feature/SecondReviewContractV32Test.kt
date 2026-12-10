package com.smoothmoves.app.feature

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.data.session.AppSession
import com.smoothmoves.app.data.session.AuthState
import com.smoothmoves.app.data.session.AuthUser
import com.smoothmoves.app.data.session.InspectedJoinCode
import com.smoothmoves.app.data.session.SessionCoordinator
import com.smoothmoves.app.data.session.SyncStatusMonitor
import com.smoothmoves.app.data.session.UnclaimedRosterOption
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.BudgetPresetCalculator
import com.smoothmoves.app.domain.rules.BudgetPresetMode
import com.smoothmoves.app.domain.rules.LabelSheetLayout
import com.smoothmoves.app.domain.rules.MoveDistancePreset
import com.smoothmoves.app.domain.rules.PaperSize
import com.smoothmoves.app.feature.auth.AuthMode
import com.smoothmoves.app.feature.auth.AuthRoute
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.boxes.BoxDetailRoute
import com.smoothmoves.app.feature.boxes.BoxDetailViewModel
import com.smoothmoves.app.feature.boxes.BoxesRoute
import com.smoothmoves.app.feature.boxes.BoxesViewModel
import com.smoothmoves.app.feature.budget.BudgetRoute
import com.smoothmoves.app.feature.budget.BudgetViewModel
import com.smoothmoves.app.feature.labels.GeneratedLabelSheet
import com.smoothmoves.app.feature.labels.LabelPdfExporter
import com.smoothmoves.app.feature.labels.LabelSheetGenerator
import com.smoothmoves.app.feature.labels.LabelsScreen
import com.smoothmoves.app.feature.labels.LabelsViewModel
import com.smoothmoves.app.feature.labels.PrintableBoxLabel
import com.smoothmoves.app.testutil.FakeAuthRepository
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeCacheCleaner
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeFunctionsClient
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeSessionStore
import com.smoothmoves.app.testutil.FakeSpaceRepository
import com.smoothmoves.app.ui.components.BoxPhotoCodec
import com.smoothmoves.app.ui.components.QrCodeEncoder
import com.smoothmoves.app.ui.theme.PaletteSwatch
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecondReviewContractV32Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-owner",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-owner",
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
    fun reviewFinding1_signupWithMoveCodeHoldsAuthSessionConfirmsMemberAndEntersMoveDirectly() = runTest(testDispatcher) {
        val network = FakeNetworkMonitor(initialOnline = true)
        val sessionStore = FakeSessionStore()
        val authRepo = FakeAuthRepository()
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-family" to Move(
                    id = "move-family",
                    name = "Family House Move",
                    ownerUid = "uid-owner",
                    moveDate = "2027-05-01",
                    currency = "USD",
                    budgetTotalMinor = null,
                    memberCount = 2,
                    templateVersion = 1,
                    schemaVersion = 3,
                    provenance = sampleProvenance,
                ),
            )
        }
        val functions = FakeFunctionsClient().apply {
            inspectJoinCodeResult = AppResult.Success(
                InspectedJoinCode(
                    moveId = "move-family",
                    moveName = "Family House Move",
                    codeType = JoinCodeType.MEMBER_ROSTER,
                    alreadyJoinedRole = null,
                    unclaimedRoster = listOf(
                        UnclaimedRosterOption(
                            rosterId = "roster-sam",
                            name = "Sam Carter",
                            initials = "SC",
                            color = ColorKey.TEAL,
                        ),
                    ),
                    takenMemberInitials = listOf("JK"),
                ),
            )
            joinMoveResult = AppResult.Success("move-family")
        }

        val syncMonitor = SyncStatusMonitor(
            networkMonitor = network,
            sessionStore = sessionStore,
            appScope = backgroundScope,
        )
        val coordinator = SessionCoordinator(
            authRepository = authRepo,
            sessionStore = sessionStore,
            moveRepository = moveRepo,
            syncStatusMonitor = syncMonitor,
            cacheCleaner = FakeCacheCleaner(),
            appScope = backgroundScope,
        )

        val observedSessions = mutableListOf<AppSession>()
        val authVm = AuthViewModel(
            authRepository = authRepo,
            functionsClient = functions,
            networkMonitor = network,
            onSelectMove = { moveId ->
                // Simulate Firestore moveRef written by joinMove before selecting active move
                moveRepo.moveRefsByUid.value = mapOf(
                    "uid-created" to listOf(
                        MoveRef(
                            moveId = moveId,
                            role = MoveRole.MEMBER,
                            joinedAt = Instant.now(),
                        ),
                    ),
                )
                coordinator.selectMove(moveId)
            },
            onPendingJoinCode = {},
            onSetSignupJoinHold = coordinator::setSignupJoinHold,
        )

        authVm.setMode(AuthMode.CREATE_ACCOUNT)
        authVm.onDisplayNameChange("Alex Lee")
        assertEquals("AL", authVm.uiState.value.initials)
        authVm.onOptionalMoveCodeChange("M8N3R-P5Y2C")
        authVm.onEmailChange("alex@example.com")
        authVm.onPasswordChange("StrongPass123!")

        authVm.submitEmailForm()
        observedSessions += coordinator.session.value

        // Must hold on SignedOut (AuthScreen) while MemberIdentityConfirmDialog is open — NEVER ChoosingMove!
        assertEquals(AppSession.SignedOut, coordinator.session.value)
        assertFalse(observedSessions.any { it is AppSession.ChoosingMove })
        val pendingClaim = authVm.uiState.value.pendingMemberClaim
        assertNotNull("Expected MemberIdentityConfirmDialog state after sign-up with Member Move Code", pendingClaim)
        assertEquals("Family House Move", pendingClaim?.moveName)
        assertEquals("Alex Lee", pendingClaim?.newMemberName)
        assertEquals("AL", pendingClaim?.newMemberInitials)

        composeRule.setContent {
            SmoothMovesTheme {
                AuthRoute(viewModel = authVm)
            }
        }
        composeRule.onNodeWithText("Confirm which member you are").assertIsDisplayed()
        composeRule.onNodeWithText("Sam Carter (SC)").assertIsDisplayed()

        // Join as a new Member using sign-up identity ("Alex Lee" / "AL") since Alex wasn't pre-added to roster
        authVm.confirmSignupJoinAsNewMember()
        observedSessions += coordinator.session.value

        assertNull(authVm.uiState.value.pendingMemberClaim)
        assertTrue(functions.lastJoinAsNewMember)
        assertEquals("Alex Lee", functions.lastJoinedMemberName)
        assertEquals("AL", functions.lastJoinedMemberInitials)
        assertFalse("Must never bounce through ChoosingMove", observedSessions.any { it is AppSession.ChoosingMove })
        val activeSession = coordinator.session.value
        assertTrue("Expected direct transition into AppSession.InMove, got $activeSession", activeSession is AppSession.InMove)
        assertEquals("move-family", (activeSession as AppSession.InMove).activeMoveId)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun reviewFinding2_unloadedStatusFirstScanBoxPhotosAndStagingDestinationLocations() = runTest(testDispatcher) {
        val preparedBox = Box(
            id = "box-jk01",
            shortCode = "JK-01",
            name = "",
            items = emptyList(),
            notes = "",
            status = BoxStatus.PREPARED,
            personId = null,
            destinationSpaceId = null,
            printedAt = Instant.parse("2027-01-01T00:00:00Z"),
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(preparedBox))
        val detailVm = BoxDetailViewModel(
            moveId = "move-1",
            boxId = "box-jk01",
            currentUid = "uid-owner",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            memberRepository = FakeMemberRepository(),
            onBoxDeletedNavigateBack = {},
        )

        assertTrue("PREPARED box must activate first-scan setup guidance", detailVm.uiState.value.isFirstScanSetup)

        // Encode exterior box icon and contents photo via BoxPhotoCodec
        val rawIconBitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(40, 120, 200))
        }
        val rawContentsBitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(200, 140, 60))
        }
        val iconBase64 = BoxPhotoCodec.encodeExteriorIconBase64(rawIconBitmap)
        val contentsBase64 = BoxPhotoCodec.encodeContentsPhotoBase64(rawContentsBitmap)
        assertTrue(iconBase64.isNotBlank() && iconBase64.length <= Box.MAX_ICON_BASE64_LENGTH)
        assertTrue(contentsBase64.isNotBlank() && contentsBase64.length <= Box.MAX_CONTENTS_PHOTO_BASE64_LENGTH)
        assertNotNull(BoxPhotoCodec.decodeImageBitmap(iconBase64))
        assertNotNull(BoxPhotoCodec.decodeImageBitmap(contentsBase64))

        // First-scan setup: set exterior icon, contents photo, name, staging location, destination location, and pack
        detailVm.saveBoxExteriorIcon(iconBase64)
        detailVm.saveBoxContentsPhoto(contentsBase64)
        detailVm.onNameChange("Coffee Bar Gear")
        detailVm.onStagingLocationChange("Front hallway by door")
        detailVm.onDestinationLocationChange("Kitchen island counter")
        detailVm.saveFirstScanAndPack()

        val afterPack = boxRepo.boxesFlow.value.single()
        assertEquals(BoxStatus.PACKED, afterPack.status)
        assertEquals("Coffee Bar Gear", afterPack.name)
        assertEquals("Front hallway by door", afterPack.stagingLocation)
        assertEquals("Kitchen island counter", afterPack.destinationLocation)
        assertEquals(iconBase64, afterPack.boxIconBase64)
        assertTrue(afterPack.hasContentsPhoto)
        assertEquals(contentsBase64, detailVm.uiState.value.contentsPhotoBase64)
        assertFalse(detailVm.uiState.value.isFirstScanSetup)

        // Step through full 6-status pipeline including UNLOADED without confirmation prompts
        detailVm.requestStatusChange(BoxStatus.LOADED)
        assertEquals(BoxStatus.LOADED, detailVm.uiState.value.box?.status)
        assertNull(detailVm.uiState.value.pendingStatusJump)

        detailVm.requestStatusChange(BoxStatus.UNLOADED)
        assertEquals(BoxStatus.UNLOADED, detailVm.uiState.value.box?.status)
        assertNull(detailVm.uiState.value.pendingStatusJump)

        detailVm.requestStatusChange(BoxStatus.DELIVERED)
        assertEquals(BoxStatus.DELIVERED, detailVm.uiState.value.box?.status)

        detailVm.requestStatusChange(BoxStatus.UNPACKED)
        assertEquals(BoxStatus.UNPACKED, detailVm.uiState.value.box?.status)

        // Verify BoxesScreen and BoxDetailScreen render Unloaded status, custom exterior icon, and locations cleanly
        detailVm.requestStatusChange(BoxStatus.UNLOADED)
        detailVm.confirmStatusJump()
        assertEquals(BoxStatus.UNLOADED, detailVm.uiState.value.box?.status)

        val boxesVm = BoxesViewModel(
            moveId = "move-1",
            currentUid = "uid-owner",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            onOpenBox = {},
        )

        var showDetail by mutableStateOf(false)
        composeRule.setContent {
            SmoothMovesTheme {
                if (!showDetail) {
                    BoxesRoute(viewModel = boxesVm, onOpenBox = {}, onOpenLabels = {})
                } else {
                    BoxDetailRoute(viewModel = detailVm)
                }
            }
        }
        composeRule.onNodeWithText("Coffee Bar Gear").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Unloaded").fetchSemanticsNodes().size >= 2)

        showDetail = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Staging location (before loading)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Destination location (off truck)").performScrollTo().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun reviewFinding3_printableLabelsInSetsOf9WithMemberPaletteColorBorderAndMeasurements2Geometry() = runTest(testDispatcher) {
        val memberPerson = Person(
            id = "p-justin",
            name = "Justin K",
            initials = "JK",
            color = ColorKey.PINK,
            linkedUid = "uid-owner",
            archivedAt = null,
            provenance = sampleProvenance,
            roleKind = PersonRoleKind.MEMBER,
        )
        val boxRepo = FakeBoxRepository()
        var exportedLabels: List<PrintableBoxLabel> = emptyList()
        val exporter = LabelPdfExporter { labels, _ ->
            exportedLabels = labels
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
            currentUid = "uid-owner",
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(listOf(memberPerson)),
            spaceRepository = FakeSpaceRepository(),
            labelPdfExporter = exporter,
            onBoxQuickCreated = {},
            userInitialsFallback = "JK",
        )

        // Default count is 9 (1 full 3x3 page) and uses Member's palette color (PINK)
        assertEquals("9", labelsVm.uiState.value.labelCountInput)
        assertEquals(1, labelsVm.uiState.value.pagePreviewCount)
        assertEquals(ColorKey.PINK, labelsVm.uiState.value.resolvedMemberColor)

        labelsVm.submitGenerateLabelsAndPdf()
        assertEquals(9, exportedLabels.size)
        assertTrue(exportedLabels.all { it.colorKey == ColorKey.PINK })
        assertEquals(1, labelsVm.uiState.value.generatedSheet?.pageCount)

        // Render 9 labels on US Letter canvas and verify Member palette color border + scannable QR code
        val pagePlan = LabelSheetLayout.planPages(9, PaperSize.LETTER).single()
        assertEquals(9, pagePlan.cells.size)
        val scale = 2f
        val bitmap = Bitmap.createBitmap(
            (PaperSize.LETTER.widthPoints * scale).toInt(),
            (PaperSize.LETTER.heightPoints * scale).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap).apply { scale(scale, scale) }
        LabelSheetGenerator.renderColoredPageToCanvas(
            canvas = canvas,
            pagePlan = pagePlan,
            labels = exportedLabels,
        )

        val cell0 = pagePlan.cells.first()
        // Sample inside top-left colored border band (3pt inside cell left/top, outside white QR square)
        val borderSampleX = ((cell0.leftPt + 3f) * scale).toInt()
        val borderSampleY = ((cell0.topPt + 3f) * scale).toInt()
        assertEquals(PaletteSwatch.PINK.argbInt, bitmap.getPixel(borderSampleX, borderSampleY))

        // Crop inner 2.32in x 2.32in QR square and verify it decodes back to SM1-JK-01
        val qrCrop = Bitmap.createBitmap(
            bitmap,
            (cell0.qrLeftPt * scale).toInt(),
            (cell0.qrTopPt * scale).toInt(),
            (cell0.qrSizePt * scale).toInt(),
            (cell0.qrSizePt * scale).toInt(),
        )
        assertEquals(QrPayload.format("JK-01"), QrCodeEncoder.decodePayloadFromBitmap(qrCrop))

        // Compose preset chips show 9, 18, 27
        composeRule.setContent {
            val labelsState by labelsVm.uiState.collectAsStateWithLifecycle()
            SmoothMovesTheme {
                LabelsScreen(
                    state = labelsState,
                    onSelectMode = labelsVm::setMode,
                    onSelectPresetCount = labelsVm::selectPresetCount,
                    onCountInputChange = labelsVm::onCountInputChange,
                    onQuickAddNameChange = labelsVm::onQuickAddNameChange,
                    onSelectPerson = labelsVm::selectPerson,
                    onSelectSpace = labelsVm::selectSpace,
                    onCreatePersonInline = { _, _, _, _ -> "p1" },
                    onCreateSpaceInline = { _, _, _, _ -> "s1" },
                    onSubmitQuickAdd = labelsVm::submitQuickAddBox,
                    onSubmitGeneratePdf = labelsVm::submitGenerateLabelsAndPdf,
                    onOpenPdf = {},
                    onSharePdf = {},
                )
            }
        }
        composeRule.onAllNodes(hasText("9") and hasClickAction())[0].assertIsDisplayed()
        composeRule.onNode(hasText("18") and hasClickAction()).assertIsDisplayed()
        composeRule.onNode(hasText("27") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun reviewFinding4_budgetPresetsBlankAndCalculatedShortAndLongDistance() = runTest(testDispatcher) {
        // 1. Pure integer math verification across Short-distance and Long-distance presets
        for (distance in listOf(MoveDistancePreset.SHORT_DISTANCE, MoveDistancePreset.LONG_DISTANCE)) {
            for (totalMinor in listOf(500_000L, 1_234_567L, 100L, 1L)) {
                val allocations = BudgetPresetCalculator.calculateAllocations(
                    budgetTotalMinor = totalMinor,
                    presetMode = BudgetPresetMode.CALCULATED,
                    distancePreset = distance,
                )
                assertEquals(6, allocations.size)
                assertEquals(
                    "Planned category allocations must sum to 100% of totalMinor ($totalMinor) for $distance",
                    totalMinor,
                    allocations.sumOf { it.plannedMinor },
                )
                if (totalMinor >= 100_000L) {
                    allocations.forEach { alloc ->
                        val minAllowedMinor = (totalMinor * alloc.minPercent) / 100L
                        val maxAllowedMinor = (totalMinor * alloc.maxPercent) / 100L
                        assertTrue(
                            "${alloc.spec.defaultName} (${alloc.plannedMinor}) must fall within [${alloc.minPercent}%, ${alloc.maxPercent}%] of $totalMinor",
                            alloc.plannedMinor in minAllowedMinor..maxAllowedMinor,
                        )
                    }
                }
            }
        }

        // 2. BudgetViewModel Blank vs Calculated preset application
        val seededCategories = BudgetPresetCalculator.DEFAULT_SPECS.map { spec ->
            Category(
                id = spec.categoryId,
                name = spec.defaultName,
                plannedMinor = 0L,
                color = spec.color,
                icon = spec.iconKey,
                systemKey = spec.systemKey,
                provenance = sampleProvenance,
            )
        }
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Cross-State Move", "uid-owner", "2027-06-01", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val budgetRepo = FakeBudgetRepository(initialCategories = seededCategories)
        val budgetVm = BudgetViewModel(
            moveId = "move-1",
            currentUid = "uid-owner",
            clock = FakeClock(LocalDate.of(2027, 5, 1)),
            moveRepository = moveRepo,
            budgetRepository = budgetRepo,
            networkMonitor = FakeNetworkMonitor(true),
            localeProvider = { Locale.US },
        )

        // Blank preset keeps category planned amounts at $0.00
        budgetVm.openSetTotalBudgetDialog()
        budgetVm.onTotalBudgetInputChange("4000.00")
        budgetVm.onBudgetPresetModeChange(BudgetPresetMode.BLANK)
        budgetVm.saveTotalBudget()
        assertEquals(400_000L, moveRepo.movesById.value["move-1"]?.budgetTotalMinor)
        assertEquals(0L, budgetRepo.categoriesFlow.value.sumOf { it.plannedMinor })

        // Calculated + Long-distance preset predefines all 6 categories summing to $10,000.00 (1_000_000 minor)
        budgetVm.openSetTotalBudgetDialog()
        budgetVm.onTotalBudgetInputChange("10000.00")
        budgetVm.onBudgetPresetModeChange(BudgetPresetMode.CALCULATED)
        budgetVm.onMoveDistancePresetChange(MoveDistancePreset.LONG_DISTANCE)
        assertEquals(6, budgetVm.uiState.value.calculatedPreviewAllocations.size)
        assertEquals(1_000_000L, budgetVm.uiState.value.calculatedPreviewAllocations.sumOf { it.plannedMinor })

        composeRule.setContent {
            SmoothMovesTheme {
                BudgetRoute(viewModel = budgetVm)
            }
        }
        composeRule.onNodeWithText("Blank").assertIsDisplayed()
        composeRule.onNodeWithText("Calculated").assertIsDisplayed()
        composeRule.onNodeWithText("Long distance (cross-state)", substring = true).assertIsDisplayed()

        budgetVm.saveTotalBudget()
        assertEquals(1_000_000L, moveRepo.movesById.value["move-1"]?.budgetTotalMinor)
        assertEquals(1_000_000L, budgetRepo.categoriesFlow.value.sumOf { it.plannedMinor })
        val transportationCat = budgetRepo.categoriesFlow.value.first { it.id == "cat-transportation" }
        assertTrue(transportationCat.plannedMinor in 650_000L..850_000L)
    }

    @Test
    fun googleSignIn_fallbackAndSignupMoveCodeSucceedWithoutFalseNotConfiguredBanner() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository()
        val functions = FakeFunctionsClient().apply {
            inspectJoinCodeResult = AppResult.Success(
                InspectedJoinCode(
                    moveId = "move-google",
                    moveName = "Google OAuth Move",
                    codeType = JoinCodeType.MEMBER_ROSTER,
                    alreadyJoinedRole = null,
                    unclaimedRoster = emptyList(),
                    takenMemberInitials = listOf("JK"),
                ),
            )
            joinMoveResult = AppResult.Success("move-google")
        }
        var holdActive = false
        var selectedMove: String? = null
        val authVm = AuthViewModel(
            authRepository = authRepo,
            functionsClient = functions,
            networkMonitor = FakeNetworkMonitor(true),
            onSelectMove = { selectedMove = it },
            onSetSignupJoinHold = { holdActive = it },
        )

        authVm.setMode(AuthMode.CREATE_ACCOUNT)
        authVm.onOptionalMoveCodeChange("M8N3R-P5Y2C")
        authVm.launchGoogleSignIn {
            val googleUser = AuthUser(
                uid = "uid-google",
                email = "taylor@gmail.com",
                displayName = "Taylor Reed",
                usesPasswordProvider = false,
            )
            authRepo.authState.value = AuthState.SignedIn(googleUser)
            AppResult.Success(googleUser)
        }

        assertNull(authVm.uiState.value.bannerMessageRes)
        assertTrue(holdActive)
        assertEquals("Taylor Reed", functions.lastUpdatedName)
        assertEquals("TR", functions.lastUpdatedInitials)
        assertNotNull(authVm.uiState.value.pendingMemberClaim)

        authVm.confirmSignupJoinAsNewMember()
        assertFalse(holdActive)
        assertEquals("move-google", selectedMove)
    }
}
