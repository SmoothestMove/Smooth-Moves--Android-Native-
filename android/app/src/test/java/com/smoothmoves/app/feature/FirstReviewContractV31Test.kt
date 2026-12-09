package com.smoothmoves.app.feature

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.data.session.InspectedJoinCode
import com.smoothmoves.app.data.session.UnclaimedRosterOption
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.feature.auth.AuthMode
import com.smoothmoves.app.feature.auth.AuthRoute
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.boxes.BoxesViewModel
import com.smoothmoves.app.feature.dashboard.DashboardCriticalEvent
import com.smoothmoves.app.feature.dashboard.DashboardRoute
import com.smoothmoves.app.feature.dashboard.DashboardViewModel
import com.smoothmoves.app.feature.moves.ChooseMoveViewModel
import com.smoothmoves.app.feature.moves.MoveSettingsViewModel
import com.smoothmoves.app.feature.people.PeopleSpacesRoute
import com.smoothmoves.app.feature.people.PeopleSpacesViewModel
import com.smoothmoves.app.feature.plan.PlanViewModel
import com.smoothmoves.app.feature.scan.ScanMode
import com.smoothmoves.app.feature.scan.ScanViewModel
import com.smoothmoves.app.testutil.FakeAuthRepository
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeFunctionsClient
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeSpaceRepository
import com.smoothmoves.app.testutil.FakeTaskRepository
import com.smoothmoves.app.ui.navigation.SmoothMovesNavHost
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
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirstReviewContractV31Test {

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
    fun reviewFinding_authGoogleButtonPasswordVisibilityAndRequiredInitials() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository()
        val functions = FakeFunctionsClient()
        val network = FakeNetworkMonitor(initialOnline = true)
        val authVm = AuthViewModel(authRepo, functions, network)

        composeRule.setContent {
            SmoothMovesTheme {
                AuthRoute(viewModel = authVm)
            }
        }

        // Google sign-in button and Show password toggle render cleanly
        composeRule.onNodeWithText("Continue with Google").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show password").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(authVm.uiState.value.isPasswordVisible)
        composeRule.onNodeWithContentDescription("Hide password").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(authVm.uiState.value.isPasswordVisible)

        // Create Account auto-derives initials from display name and sends initials to backend
        authVm.setMode(AuthMode.CREATE_ACCOUNT)
        authVm.onDisplayNameChange("Justin K")
        assertEquals("JK", authVm.uiState.value.initials)

        // Manual override to custom 3-letter initials works and submits cleanly
        authVm.onInitialsChange("jkm")
        assertEquals("JKM", authVm.uiState.value.initials)
        authVm.onEmailChange("justin@example.com")
        authVm.onPasswordChange("StrongPass123!")
        authVm.submitEmailForm()

        assertEquals("Justin K", functions.lastUpdatedName)
        assertEquals("JKM", functions.lastUpdatedInitials)
    }

    @Test
    fun reviewFinding_memberRosterCreationRosterClaimingAndDualJoinCodes() = runTest(testDispatcher) {
        val functions = FakeFunctionsClient()
        val network = FakeNetworkMonitor(initialOnline = true)
        var selectedMoveId: String? = null

        val chooseVm = ChooseMoveViewModel(
            functionsClient = functions,
            networkMonitor = network,
            onSelectMove = { selectedMoveId = it },
            onSignOut = {},
            creatorInitialsProvider = { "JK" },
        )

        // Owner creates a move with a Member Roster; duplicate owner initials are blocked
        chooseVm.onCreateNameChange("Family House Move")
        chooseVm.onRosterNameChange("Jordan King")
        assertEquals("JK", chooseVm.uiState.value.rosterInitialsInput)
        assertFalse(chooseVm.addRosterDraftMember())
        assertEquals(R.string.error_duplicate_initials, chooseVm.uiState.value.rosterErrorRes)

        chooseVm.onRosterInitialsChange("AL")
        chooseVm.onRosterNameChange("Alex Lee")
        assertTrue(chooseVm.addRosterDraftMember())
        assertEquals(1, chooseVm.uiState.value.rosterDraftItems.size)

        chooseVm.submitCreateMove()
        assertEquals("JK", functions.lastCreatedInitials)
        assertEquals(1, functions.lastCreatedRoster.size)
        assertEquals("AL", functions.lastCreatedRoster.single().initials)
        assertEquals("move-new", selectedMoveId)

        // Co-manager enters Member Move Code -> inspectJoinCode opens Roster Claim picker -> claims slot
        selectedMoveId = null
        functions.inspectJoinCodeResult = AppResult.Success(
            InspectedJoinCode(
                moveId = "move-new",
                moveName = "Family House Move",
                codeType = JoinCodeType.MEMBER_ROSTER,
                alreadyJoinedRole = null,
                unclaimedRoster = listOf(
                    UnclaimedRosterOption(
                        rosterId = "roster-al",
                        name = "Alex Lee",
                        initials = "AL",
                        color = ColorKey.BLUE,
                    ),
                ),
            ),
        )
        functions.joinMoveResult = AppResult.Success("move-new")

        chooseVm.onJoinCodeChange("M8N3R-P5Y2C")
        chooseVm.submitJoinMove()
        assertNull("Must wait for user to claim their roster slot", selectedMoveId)
        assertNotNull(chooseVm.uiState.value.pendingRosterClaim)

        chooseVm.claimRosterMember("roster-al")
        assertEquals("M8N3RP5Y2C", functions.lastJoinedNormalisedCode)
        assertEquals("roster-al", functions.lastJoinedRosterId)
        assertEquals("move-new", selectedMoveId)

        // MoveSettingsViewModel exposes and rotates Member Move Code and Helper Join Code independently
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-new" to Move("move-new", "Family House Move", "uid-owner", null, "USD", null, 2, 1, 3, sampleProvenance),
            )
            joinCodesByMoveId.value = mapOf(
                "move-new" to JoinCodeInfo(
                    code = "K7M2QD4X9B",
                    expiresAt = Instant.parse("2027-04-01T00:00:00Z"),
                    createdAt = Instant.EPOCH,
                    memberCode = "M8N3RP5Y2C",
                    memberCodeExpiresAt = Instant.parse("2027-04-01T00:00:00Z"),
                    helperCode = "K7M2QD4X9B",
                    helperCodeExpiresAt = Instant.parse("2027-04-01T00:00:00Z"),
                ),
            )
        }
        val settingsVm = MoveSettingsViewModel(
            moveId = "move-new",
            currentUid = "uid-owner",
            initialRole = MoveRole.OWNER,
            hasMultipleMoves = false,
            moveRepository = moveRepo,
            memberRepository = FakeMemberRepository(),
            functionsClient = functions,
            networkMonitor = network,
            onSwitchMove = {},
            onMoveExited = {},
        )
        assertEquals("M8N3R-P5Y2C", settingsVm.uiState.value.formattedMemberCode)
        assertEquals("K7M2Q-D4X9B", settingsVm.uiState.value.formattedHelperCode)

        functions.rotateCodeResult = AppResult.Success("ZZZZZZZZZZ")
        settingsVm.requestRotateJoinCode(JoinCodeType.HELPER)
        settingsVm.confirmRotateJoinCode()
        assertEquals(JoinCodeType.HELPER, functions.lastRotatedCodeType)
        assertEquals("M8N3R-P5Y2C", settingsVm.uiState.value.formattedMemberCode)
        assertEquals("ZZZZZ-ZZZZZ", settingsVm.uiState.value.formattedHelperCode)
    }

    @Test
    fun reviewFinding_helperRoleHidesBudgetScopesAssignedItemsAndAllowsQrScan() = runTest(testDispatcher) {
        // 1. Navigation shell hides Budget tab and People & Spaces action for Helpers
        composeRule.setContent {
            SmoothMovesTheme {
                SmoothMovesNavHost(role = MoveRole.HELPER)
            }
        }
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Boxes").assertIsDisplayed()
        composeRule.onNodeWithText("Scan").assertIsDisplayed()
        composeRule.onNodeWithText("Plan").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Budget").fetchSemanticsNodes().size)
        assertEquals(
            0,
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasContentDescription("People and spaces"),
            ).fetchSemanticsNodes().size,
        )

        // 2. Helper ViewModels scope boxes/tasks to linkedPersonId and never attach Budget listeners
        val helperPerson = Person(
            id = "p-helper",
            name = "Sam Helper",
            initials = "SH",
            color = ColorKey.TEAL,
            linkedUid = "uid-helper",
            archivedAt = null,
            provenance = sampleProvenance,
            roleKind = PersonRoleKind.HELPER,
        )
        val ownerPerson = Person(
            id = "p-owner",
            name = "Justin Owner",
            initials = "JK",
            color = ColorKey.BLUE,
            linkedUid = "uid-owner",
            archivedAt = null,
            provenance = sampleProvenance,
            roleKind = PersonRoleKind.MEMBER,
        )
        val assignedBox = Box("b-assigned", "SH-01", "Garage Tools", emptyList(), "", BoxStatus.PACKED, helperPerson.id, null, null, sampleProvenance)
        val unassignedBox = Box("b-owner", "JK-01", "Master Closet", emptyList(), "", BoxStatus.PACKED, ownerPerson.id, null, null, sampleProvenance)

        val assignedTask = Task(
            id = "t-assigned",
            phaseId = PhaseId.MOVE_DAY,
            title = "Load garage boxes",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.HIGH,
            dueOffsetDays = 0,
            dueDate = "2027-03-15",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = helperPerson.id,
            subtasks = listOf(Subtask("st-1", "Tape tool chest", done = false)),
            templateKey = null,
            doneAt = null,
            provenance = sampleProvenance,
        )
        val ownerTask = assignedTask.copy(id = "t-owner", title = "Close escrow", assignedPersonId = ownerPerson.id)

        val personRepo = FakePersonRepository(listOf(ownerPerson, helperPerson))
        val boxRepo = FakeBoxRepository(listOf(assignedBox, unassignedBox))
        val taskRepo = FakeTaskRepository(listOf(assignedTask, ownerTask))
        val budgetRepo = FakeBudgetRepository()
        val moveRepo = FakeMoveRepository()
        val clock = FakeClock(LocalDate.of(2027, 3, 10))
        val network = FakeNetworkMonitor(true)

        val helperDashboardVm = DashboardViewModel(
            moveId = "m1",
            currentUid = "uid-helper",
            clock = clock,
            moveRepository = moveRepo,
            memberRepository = FakeMemberRepository(),
            boxRepository = boxRepo,
            personRepository = personRepo,
            spaceRepository = FakeSpaceRepository(),
            taskRepository = taskRepo,
            budgetRepository = budgetRepo,
            role = MoveRole.HELPER,
        )
        assertEquals("Helper must never subscribe to categories", 0, budgetRepo.observeCategoriesCount)
        assertEquals("Helper must never subscribe to expenses", 0, budgetRepo.observeExpensesCount)
        assertEquals(1, helperDashboardVm.uiState.value.totalBoxesCount)
        assertEquals(1, helperDashboardVm.uiState.value.nextTasks.size)

        val helperBoxesVm = BoxesViewModel(
            moveId = "m1",
            currentUid = "uid-helper",
            boxRepository = boxRepo,
            personRepository = personRepo,
            spaceRepository = FakeSpaceRepository(),
            onOpenBox = {},
            role = MoveRole.HELPER,
        )
        assertEquals(listOf("b-assigned"), helperBoxesVm.uiState.value.visibleBoxes.map { it.box.id })

        val helperPlanVm = PlanViewModel(
            moveId = "m1",
            currentUid = "uid-helper",
            clock = clock,
            moveRepository = moveRepo,
            taskRepository = taskRepo,
            personRepository = personRepo,
            networkMonitor = network,
            role = MoveRole.HELPER,
        )
        assertEquals(1, helperPlanVm.uiState.value.allTasksCount)
        helperPlanVm.openEditTaskForm(assignedTask)
        val editedDraft = helperPlanVm.uiState.value.openFormDraft!!
            .withTitle("Attempted Tamper Title")
            .withToggledSubtask("st-1")
            .copy(status = TaskStatus.IN_PROGRESS)
        helperPlanVm.updateFormDraft(editedDraft)
        helperPlanVm.saveTaskForm()

        val savedTask = taskRepo.tasksFlow.value.first { it.id == "t-assigned" }
        assertEquals("Helper save must not alter task title", "Load garage boxes", savedTask.title)
        assertEquals(TaskStatus.IN_PROGRESS, savedTask.status)
        assertTrue(savedTask.subtasks.single().done)

        // 3. Helper CAN scan any box QR code (including JK-01) to advance its status
        val scanVm = ScanViewModel(
            moveId = "m1",
            currentUid = "uid-helper",
            clock = clock,
            boxRepository = boxRepo,
            onOpenBox = {},
        )
        scanVm.setMode(ScanMode.MOVE_FORWARD)
        scanVm.onBarcodeDetected("SM1-JK-01")
        assertEquals(BoxStatus.LOADED, boxRepo.boxesFlow.value.first { it.id == "b-owner" }.status)
    }

    @Test
    fun reviewFinding_uniqueSpaceIconsAndMembersVsHelpersSeparation() = runTest(testDispatcher) {
        val kitchen = Space(
            id = "spc-kitchen",
            name = "Kitchen",
            kind = SpaceKind.ROOM,
            color = ColorKey.BLUE,
            archivedAt = null,
            provenance = sampleProvenance,
            icon = SpaceIcon.KITCHEN.storageKey,
        )
        val memberPerson = Person(
            id = "p-mem",
            name = "Alex CoManager",
            initials = "AC",
            color = ColorKey.BLUE,
            linkedUid = "uid-owner",
            archivedAt = null,
            provenance = sampleProvenance,
            roleKind = PersonRoleKind.MEMBER,
        )
        val helperPerson = Person(
            id = "p-hlp",
            name = "Casey Friend",
            initials = "CF",
            color = ColorKey.GREEN,
            linkedUid = null,
            archivedAt = null,
            provenance = sampleProvenance,
            roleKind = PersonRoleKind.HELPER,
        )

        val spaceRepo = FakeSpaceRepository(listOf(kitchen))
        val personRepo = FakePersonRepository(listOf(helperPerson, memberPerson))
        val vm = PeopleSpacesViewModel(
            moveId = "m1",
            currentUid = "uid-owner",
            personRepository = personRepo,
            spaceRepository = spaceRepo,
            boxRepository = FakeBoxRepository(),
            taskRepository = FakeTaskRepository(),
        )

        // Adding a space auto-suggests matching unused icon ("Home Office" -> OFFICE)
        vm.openAddSpace()
        vm.updateSpaceDraft(
            vm.uiState.value.spaceDraft!!.withUpdatedName("Home Office", vm.uiState.value.takenSpaceIcons),
        )
        assertEquals(SpaceIcon.OFFICE, vm.uiState.value.spaceDraft?.icon)

        // Attempting to pick an already-taken active icon (KITCHEN) fails validation
        vm.updateSpaceDraft(vm.uiState.value.spaceDraft!!.withSelectedIcon(SpaceIcon.KITCHEN))
        vm.saveSpaceForm()
        assertEquals(R.string.error_space_icon_taken, vm.uiState.value.spaceDraft?.iconErrorRes)
        assertEquals(1, spaceRepo.spacesFlow.value.size)

        // Picking unique OFFICE icon succeeds
        vm.updateSpaceDraft(vm.uiState.value.spaceDraft!!.withSelectedIcon(SpaceIcon.OFFICE))
        vm.saveSpaceForm()
        assertNull(vm.uiState.value.spaceDraft)
        assertEquals(2, spaceRepo.spacesFlow.value.size)
        assertEquals(
            setOf(SpaceIcon.KITCHEN.storageKey, SpaceIcon.OFFICE.storageKey),
            spaceRepo.spacesFlow.value.map { it.icon }.toSet(),
        )

        // People tab separates Members (co-managers) and Helpers
        composeRule.setContent {
            SmoothMovesTheme {
                PeopleSpacesRoute(viewModel = vm)
            }
        }
        composeRule.onNodeWithText("Members (co-managers)").assertIsDisplayed()
        composeRule.onNodeWithText("Helpers").assertIsDisplayed()
    }

    @Test
    fun reviewFinding_dashboardRecentActivityCappedAt5WithPinnedCriticalAlerts() = runTest(testDispatcher) {
        val clock = FakeClock(LocalDate.of(2027, 3, 10))
        val boxes = (1..8).map { i ->
            Box("b-$i", "JK-0$i", "Box $i", emptyList(), "", BoxStatus.PACKED, null, null, null, sampleProvenance)
        }
        val eightEntries = (1..8).map { i ->
            ActivityEntry(
                id = "act-$i",
                boxId = "b-$i",
                boxLabel = "Box $i (JK-0$i)",
                fromStatus = BoxStatus.PREPARED,
                toStatus = BoxStatus.PACKED,
                source = ActivitySource.TAP,
                at = Instant.parse("2027-03-10T0${i}:00:00Z"),
                by = "uid-owner",
                provenance = sampleProvenance,
            )
        }.reversed()

        val overdueTask = Task(
            id = "t-overdue",
            phaseId = PhaseId.LOGISTICS,
            title = "Book moving elevator",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.CRITICAL,
            dueOffsetDays = -14,
            dueDate = "2027-03-01",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = null,
            doneAt = null,
            provenance = sampleProvenance,
        )

        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "m1" to Move("m1", "City Condo Move", "uid-owner", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val boxRepo = FakeBoxRepository(boxes, eightEntries)
        val dashboardVm = DashboardViewModel(
            moveId = "m1",
            currentUid = "uid-owner",
            clock = clock,
            moveRepository = moveRepo,
            memberRepository = FakeMemberRepository().apply {
                membersByMoveId.value = mapOf(
                    "m1" to listOf(Member("uid-owner", MoveRole.OWNER, "Justin", Instant.EPOCH, null, "JK")),
                )
            },
            boxRepository = boxRepo,
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            taskRepository = FakeTaskRepository(listOf(overdueTask)),
            budgetRepository = FakeBudgetRepository(),
        )

        // Changing move date records a critical MOVE_DATE_CHANGED event without evicting box feed
        dashboardVm.onMoveDateSelected("2027-03-20")

        val state = dashboardVm.uiState.value
        assertEquals("Standard box activity must be capped at 5 concise items", 5, state.recentActivity.size)
        assertEquals(2, state.criticalEvents.size)
        assertTrue(state.criticalEvents.any { it is DashboardCriticalEvent.MoveDateChanged })
        assertTrue(state.criticalEvents.any { it is DashboardCriticalEvent.OverdueTask })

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

        composeRule.onNodeWithText("Move date changed: 2027-03-15 → 2027-03-20").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Overdue task: Book moving elevator (due 2027-03-01)").performScrollTo().assertIsDisplayed()
    }
}
