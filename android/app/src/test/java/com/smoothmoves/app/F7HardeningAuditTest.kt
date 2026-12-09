package com.smoothmoves.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.compose.rememberNavController
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.data.session.AuthError
import com.smoothmoves.app.data.session.AuthState
import com.smoothmoves.app.data.session.AuthUser
import com.smoothmoves.app.domain.model.Box as DomainBox
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.feature.account.AccountRoute
import com.smoothmoves.app.feature.account.AccountViewModel
import com.smoothmoves.app.feature.auth.AuthRoute
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.boxes.BoxDetailRoute
import com.smoothmoves.app.feature.boxes.BoxDetailViewModel
import com.smoothmoves.app.feature.boxes.BoxesRoute
import com.smoothmoves.app.feature.boxes.BoxesViewModel
import com.smoothmoves.app.feature.budget.BudgetRoute
import com.smoothmoves.app.feature.budget.BudgetViewModel
import com.smoothmoves.app.feature.dashboard.DashboardRoute
import com.smoothmoves.app.feature.dashboard.DashboardViewModel
import com.smoothmoves.app.feature.labels.LabelsScreen
import com.smoothmoves.app.feature.labels.LabelsUiState
import com.smoothmoves.app.feature.moves.MoveSettingsRoute
import com.smoothmoves.app.feature.moves.MoveSettingsViewModel
import com.smoothmoves.app.feature.people.PeopleSpacesRoute
import com.smoothmoves.app.feature.people.PeopleSpacesViewModel
import com.smoothmoves.app.feature.plan.PlanRoute
import com.smoothmoves.app.feature.plan.PlanViewModel
import com.smoothmoves.app.feature.scan.CameraPermissionState
import com.smoothmoves.app.feature.scan.ScanScreen
import com.smoothmoves.app.feature.scan.ScanUiState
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
import com.smoothmoves.app.ui.navigation.AppRoutes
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class F7HardeningAuditTest {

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
    fun C_A11Y_01_allScreensMeet48dpFloorAndHaveSpokenLabelsOnEveryClickableControl() {
        val fixtures = buildPopulatedFixtures()
        var activeScreen by mutableIntStateOf(0)

        composeRule.setContent {
            SmoothMovesTheme {
                when (activeScreen) {
                    0 -> AuthRoute(viewModel = fixtures.authVm)
                    1 -> DashboardRoute(
                        viewModel = fixtures.dashboardVm,
                        onOpenScan = {},
                        onOpenMakeLabels = {},
                        onOpenQuickAddBox = {},
                        onOpenBox = {},
                        onOpenPlan = {},
                        onOpenBudget = {},
                        onOpenMoveSettings = {},
                    )
                    2 -> BoxesRoute(viewModel = fixtures.boxesVm, onOpenBox = {}, onOpenLabels = {})
                    3 -> BoxDetailRoute(viewModel = fixtures.boxDetailVm)
                    4 -> LabelsScreen(
                        state = LabelsUiState(),
                        onSelectMode = {},
                        onSelectPresetCount = {},
                        onCountInputChange = {},
                        onQuickAddNameChange = {},
                        onSelectPerson = {},
                        onSelectSpace = {},
                        onCreatePersonInline = { _, _, _, _ -> "p1" },
                        onCreateSpaceInline = { _, _, _ -> "s1" },
                        onSubmitQuickAdd = {},
                        onSubmitGeneratePdf = {},
                        onOpenPdf = {},
                        onSharePdf = {},
                    )
                    5 -> ScanScreen(
                        state = ScanUiState(
                            permissionState = CameraPermissionState.GRANTED,
                            isTorchAvailable = true,
                        ),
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
                    6 -> PeopleSpacesRoute(viewModel = fixtures.peopleVm)
                    7 -> PlanRoute(viewModel = fixtures.planVm)
                    8 -> BudgetRoute(viewModel = fixtures.budgetVm)
                    9 -> MoveSettingsRoute(viewModel = fixtures.settingsVm)
                    else -> AccountRoute(viewModel = fixtures.accountVm)
                }
            }
        }

        val screenNames = listOf(
            "Auth",
            "Dashboard",
            "Boxes",
            "BoxDetail",
            "Labels",
            "Scan",
            "PeopleSpaces",
            "Plan",
            "Budget",
            "MoveSettings",
            "Account",
        )

        for (index in screenNames.indices) {
            activeScreen = index
            composeRule.waitForIdle()
            val screenName = screenNames[index]

            val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
            val clickableNodes = composeRule.onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick),
            ).fetchSemanticsNodes()
            assertTrue("Expected clickable controls on $screenName", clickableNodes.isNotEmpty())

            clickableNodes.forEach { node ->
                val bounds = node.boundsInRoot
                val isFullyInsideViewport = bounds.left >= rootBounds.left + 1f &&
                    bounds.top >= rootBounds.top + 1f &&
                    bounds.right <= rootBounds.right - 1f &&
                    bounds.bottom <= rootBounds.bottom - 1f

                if (isFullyInsideViewport) {
                    val touchBounds = node.touchBoundsInRoot
                    val effectiveWidthPx = maxOf(node.size.width.toFloat(), touchBounds.width)
                    val effectiveHeightPx = maxOf(node.size.height.toFloat(), touchBounds.height)
                    val widthDp = with(composeRule.density) { effectiveWidthPx.toDp() }
                    val heightDp = with(composeRule.density) { effectiveHeightPx.toDp() }
                    assertTrue(
                        "[$screenName] Clickable node ${node.config} touch width $widthDp < 48.dp",
                        widthDp >= 47.5.dp,
                    )
                    assertTrue(
                        "[$screenName] Clickable node ${node.config} touch height $heightDp < 48.dp",
                        heightDp >= 47.5.dp,
                    )
                }

                val hasText = node.config.contains(SemanticsProperties.Text) &&
                    node.config[SemanticsProperties.Text].any { it.text.isNotBlank() }
                val hasEditableText = node.config.contains(SemanticsProperties.EditableText)
                val hasContentDesc = node.config.contains(SemanticsProperties.ContentDescription) &&
                    node.config[SemanticsProperties.ContentDescription].any { it.isNotBlank() }
                val isCheckbox = node.config.contains(SemanticsProperties.Role) &&
                    node.config[SemanticsProperties.Role] == androidx.compose.ui.semantics.Role.Checkbox

                assertTrue(
                    "[$screenName] Clickable control must expose text, contentDescription, or Checkbox role: ${node.config}",
                    hasText || hasEditableText || hasContentDesc || isCheckbox,
                )
            }
        }
    }

    @Test
    fun C_NAV_02_openBoxIdAndBoxesFiltersSurviveStateRestoration() {
        val sampleBox = DomainBox(
            id = "box-42",
            shortCode = "K7M2QD4X",
            name = "Fragile Glassware",
            items = listOf("Wine glasses"),
            notes = "",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val boxRepo = FakeBoxRepository(listOf(sampleBox))
        val boxesSavedState = SavedStateHandle()

        val restorationTester = StateRestorationTester(composeRule)
        var navigatedOnce = false

        restorationTester.setContent {
            val navController = rememberNavController()
            val boxesVm = remember {
                BoxesViewModel(
                    moveId = "move-1",
                    currentUid = "uid-owner",
                    boxRepository = boxRepo,
                    personRepository = FakePersonRepository(),
                    spaceRepository = FakeSpaceRepository(),
                    onOpenBox = {},
                    savedStateHandle = boxesSavedState,
                )
            }

            SmoothMovesTheme {
                SmoothMovesNavHost(
                    navController = navController,
                    boxesContent = {
                        BoxesRoute(viewModel = boxesVm, onOpenBox = {}, onOpenLabels = {})
                    },
                    boxDetailContent = { boxId, _ ->
                        val detailVm = remember(boxId) {
                            BoxDetailViewModel(
                                moveId = "move-1",
                                boxId = boxId,
                                currentUid = "uid-owner",
                                boxRepository = boxRepo,
                                personRepository = FakePersonRepository(),
                                spaceRepository = FakeSpaceRepository(),
                                memberRepository = FakeMemberRepository(),
                                onBoxDeletedNavigateBack = {},
                            )
                        }
                        BoxDetailRoute(viewModel = detailVm)
                    },
                )
            }

            LaunchedEffect(Unit) {
                if (!navigatedOnce) {
                    navigatedOnce = true
                    boxesVm.onSearchQueryChange("Glass")
                    boxesVm.onStatusFilterChange(BoxStatus.PACKED)
                    navController.navigate(AppRoutes.boxDetail("box-42"))
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("K7M2-QD4X").assertIsDisplayed()

        // Emulate rotation / process-death state restoration
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        // Open box detail route andSavedStateHandle filters are both preserved
        composeRule.onNodeWithText("K7M2-QD4X").assertIsDisplayed()
        assertEquals("Glass", boxesSavedState.get<String>("boxes_search"))
        assertEquals("PACKED", boxesSavedState.get<String>("boxes_status"))
    }

    @Test
    fun C_FNT_01_narrow320dpWindowAt200PercentFontScaleAcrossCoreScreensInBothThemes() {
        val fixtures = buildPopulatedFixtures()
        var screenIdx by mutableIntStateOf(0)
        var isDark by mutableStateOf(false)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(320.dp)) {
                        when (screenIdx) {
                            0 -> PeopleSpacesRoute(viewModel = fixtures.peopleVm)
                            1 -> MoveSettingsRoute(viewModel = fixtures.settingsVm)
                            else -> AccountRoute(viewModel = fixtures.accountVm)
                        }
                    }
                }
            }
        }

        for (dark in listOf(false, true)) {
            isDark = dark
            screenIdx = 0
            composeRule.waitForIdle()
            composeRule.onNodeWithText("People").assertIsDisplayed()

            screenIdx = 1
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Move details").assertIsDisplayed()

            screenIdx = 2
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Profile").assertIsDisplayed()
        }
    }

    @Test
    fun A_01_02_accountDeletionEnforcesRecentPasswordReauthBeforeCallingFunctionAndClearsCache() = runTest(testDispatcher) {
        val authRepo = FakeAuthRepository(
            AuthState.SignedIn(
                AuthUser("uid-owner", "owner@example.com", "Alex", usesPasswordProvider = true),
            ),
        )
        val functions = FakeFunctionsClient()
        val network = FakeNetworkMonitor(initialOnline = true)
        var cacheCleared = false

        val vm = AccountViewModel(
            authRepository = authRepo,
            functionsClient = functions,
            networkMonitor = network,
            onSignOutCleanup = {},
            onAccountDeletedCleanup = { cacheCleared = true },
        )

        // Blank password must be rejected without deleting the account
        vm.openDeleteAccountDialog()
        assertTrue(vm.uiState.value.showDeleteDialog)
        vm.confirmDeleteAccount()
        assertFalse(cacheCleared)
        assertEquals(R.string.error_auth_reauth_required, vm.uiState.value.messageRes)

        // Wrong password reauth failure blocks deletion and surfaces specific plain-language error
        authRepo.nextReauthResult = AppResult.Failure(AuthError.WRONG_CREDENTIALS)
        vm.onReauthPasswordChange("wrongpass1")
        vm.confirmDeleteAccount()
        assertFalse(cacheCleared)
        assertEquals(R.string.error_auth_wrong_credentials, vm.uiState.value.messageRes)

        // Valid password reauthenticates, deletes account, and clears device cache
        authRepo.nextReauthResult = AppResult.Success(Unit)
        vm.openDeleteAccountDialog()
        vm.onReauthPasswordChange("CorrectPassword123")
        vm.confirmDeleteAccount()
        assertTrue(cacheCleared)
    }

    @Test
    fun G29_G31_G35_G36_G37_G38_manifestAppCheckR8DependencyBudgetAndLoggingAudit() {
        val appDir = locateAppDirectory()

        // 1. Manifest hardening (G24, G36, G38)
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue("Manifest must disable backups (G36)", manifest.contains("""android:allowBackup="false""""))
        assertTrue("Camera hardware must be optional (G24)", manifest.contains("""android:required="false""""))
        assertTrue("FileProvider must not be exported (G38)", manifest.contains("""android:exported="false""""))
        assertEquals(
            "Only MainActivity may be exported",
            1,
            Regex("""android:exported="true"""").findAll(manifest).count(),
        )

        // 2. Per-variant App Check providers (01_ARCHITECTURE.md §4.1)
        val debugAppCheck = File(appDir, "src/debug/java/com/smoothmoves/app/data/firestore/AppCheckInstaller.kt").readText()
        val stagingAppCheck = File(appDir, "src/staging/java/com/smoothmoves/app/data/firestore/AppCheckInstaller.kt").readText()
        val releaseAppCheck = File(appDir, "src/release/java/com/smoothmoves/app/data/firestore/AppCheckInstaller.kt").readText()
        assertTrue(debugAppCheck.contains("DebugAppCheckProviderFactory"))
        assertTrue(stagingAppCheck.contains("PlayIntegrityAppCheckProviderFactory"))
        assertFalse(stagingAppCheck.contains("DebugAppCheckProviderFactory"))
        assertTrue(releaseAppCheck.contains("PlayIntegrityAppCheckProviderFactory"))
        assertFalse(releaseAppCheck.contains("DebugAppCheckProviderFactory"))

        // 3. R8 minification & release log stripping (G35, G36)
        val buildGradle = File(appDir, "build.gradle.kts").readText()
        assertTrue(buildGradle.contains("isMinifyEnabled = true"))
        assertTrue(buildGradle.contains("isShrinkResources = true"))
        val proguard = File(appDir, "proguard-rules.pro").readText()
        assertTrue(proguard.contains("-assumenosideeffects class android.util.Log"))

        // 4. Dependency budget audit (G29, G33, D21)
        val versionCatalog = File(appDir.parentFile!!, "gradle/libs.versions.toml").readText().lowercase()
        val forbiddenDeps = listOf(
            "androidx.room",
            "retrofit",
            "okhttp",
            "gson",
            "moshi",
            "kotlinx-serialization",
            "coil",
            "glide",
            "hilt",
            "dagger",
            "koin",
            "material-icons-extended",
            "firebase-analytics",
            "firebase-crashlytics",
            "play-services-ads",
        )
        forbiddenDeps.forEach { forbidden ->
            assertFalse("Forbidden dependency '$forbidden' violates G29/G33", versionCatalog.contains(forbidden))
        }

        // 5. Code health & privacy logging audit (G31, G35)
        val mainJavaDir = File(appDir, "src/main/java")
        val unstrippedLogViolations = mutableListOf<String>()
        val unexpectedDebugLogViolations = mutableListOf<String>()
        val todoViolations = mutableListOf<String>()
        mainJavaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val rel = file.relativeTo(mainJavaDir).invariantSeparatorsPath
            val text = file.readText()
            if (Regex("""\bLog\.(i|w|e|wtf)\s*\(""").containsMatchIn(text)) {
                unstrippedLogViolations += rel
            }
            if (rel != "com/smoothmoves/app/data/firestore/FirestoreListenerHelpers.kt" &&
                Regex("""\bLog\.(v|d)\s*\(""").containsMatchIn(text)
            ) {
                unexpectedDebugLogViolations += rel
            }
            if (Regex("""//\s*(TODO|FIXME)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                todoViolations += rel
            }
        }
        assertTrue(
            "Production sources must never emit unstripped Log.i/w/e/wtf calls (G35): $unstrippedLogViolations",
            unstrippedLogViolations.isEmpty(),
        )
        assertTrue(
            "Debug Log.d/v is allowed only in FirestoreListenerHelpers (doc id only, G9/G35): $unexpectedDebugLogViolations",
            unexpectedDebugLogViolations.isEmpty(),
        )
        assertTrue("Production sources must not contain untracked TODO/FIXME comments (G31): $todoViolations", todoViolations.isEmpty())
    }

    private data class PopulatedFixtures(
        val authVm: AuthViewModel,
        val dashboardVm: DashboardViewModel,
        val boxesVm: BoxesViewModel,
        val boxDetailVm: BoxDetailViewModel,
        val peopleVm: PeopleSpacesViewModel,
        val planVm: PlanViewModel,
        val budgetVm: BudgetViewModel,
        val settingsVm: MoveSettingsViewModel,
        val accountVm: AccountViewModel,
    )

    private fun buildPopulatedFixtures(): PopulatedFixtures {
        val clock = FakeClock(LocalDate.of(2027, 3, 10))
        val network = FakeNetworkMonitor(true)
        val authRepo = FakeAuthRepository(
            AuthState.SignedIn(AuthUser("uid-owner", "owner@example.com", "Alex", usesPasswordProvider = true)),
        )
        val functions = FakeFunctionsClient()
        val move = Move("move-1", "Spring Move", "uid-owner", "2027-03-15", "USD", 100_000L, 2, 1, 3, sampleProvenance)
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf("move-1" to move)
        }
        val memberRepo = FakeMemberRepository().apply {
            membersByMoveId.value = mapOf(
                "move-1" to listOf(Member("uid-owner", MoveRole.OWNER, "Alex", Instant.EPOCH, null)),
            )
        }
        val person = Person("p-1", "Sam", "S", ColorKey.ORANGE, "uid-owner", null, sampleProvenance)
        val space = Space("spc-kitchen", "Kitchen", SpaceKind.ROOM, ColorKey.BLUE, null, sampleProvenance)
        val box = DomainBox(
            id = "box-1",
            shortCode = "K7M2QD4X",
            name = "Kitchen 1",
            items = listOf("Plates"),
            notes = "",
            status = BoxStatus.PACKED,
            personId = person.id,
            destinationSpaceId = space.id,
            printedAt = null,
            provenance = sampleProvenance,
        )
        val task = Task(
            id = "tpl-1",
            phaseId = PhaseId.PACKING,
            title = "Pack dishes",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.MEDIUM,
            dueOffsetDays = -5,
            dueDate = "2027-03-10",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = person.id,
            subtasks = emptyList(),
            templateKey = "pack_dishes",
            doneAt = null,
            provenance = sampleProvenance,
        )
        val category = Category("cat-packing_supplies", "Packing Supplies", 30_000L, ColorKey.BLUE, "inventory_2", "packing_supplies", sampleProvenance)
        val expense = Expense("exp-1", category.id, 4_500L, "2027-03-10", "Tape Co", "Packing tape", sampleProvenance)

        val personRepo = FakePersonRepository(listOf(person))
        val spaceRepo = FakeSpaceRepository(listOf(space))
        val boxRepo = FakeBoxRepository(listOf(box))
        val taskRepo = FakeTaskRepository(listOf(task))
        val budgetRepo = FakeBudgetRepository(listOf(category), listOf(expense))

        return PopulatedFixtures(
            authVm = AuthViewModel(authRepo, functions, network),
            dashboardVm = DashboardViewModel(
                moveId = "move-1",
                currentUid = "uid-owner",
                clock = clock,
                moveRepository = moveRepo,
                memberRepository = memberRepo,
                boxRepository = boxRepo,
                personRepository = personRepo,
                spaceRepository = spaceRepo,
                taskRepository = taskRepo,
                budgetRepository = budgetRepo,
            ),
            boxesVm = BoxesViewModel("move-1", "uid-owner", boxRepo, personRepo, spaceRepo, {}),
            boxDetailVm = BoxDetailViewModel("move-1", "box-1", "uid-owner", boxRepo, personRepo, spaceRepo, memberRepo, {}),
            peopleVm = PeopleSpacesViewModel("move-1", "uid-owner", personRepo, spaceRepo, boxRepo, taskRepo),
            planVm = PlanViewModel("move-1", "uid-owner", clock, moveRepo, taskRepo, personRepo, network),
            budgetVm = BudgetViewModel("move-1", "uid-owner", clock, moveRepo, budgetRepo, network, { Locale.US }),
            settingsVm = MoveSettingsViewModel(
                moveId = "move-1",
                currentUid = "uid-owner",
                initialRole = MoveRole.OWNER,
                hasMultipleMoves = true,
                moveRepository = moveRepo,
                memberRepository = memberRepo,
                functionsClient = functions,
                networkMonitor = network,
                onSwitchMove = {},
                onMoveExited = {},
                clock = clock,
                taskRepository = taskRepo,
            ),
            accountVm = AccountViewModel(authRepo, functions, network, {}, {}),
        )
    }

    private fun locateAppDirectory(): File {
        val userDir = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(userDir, "src/main/AndroidManifest.xml").exists() -> userDir
            File(userDir, "app/src/main/AndroidManifest.xml").exists() -> File(userDir, "app")
            File(userDir, "android/app/src/main/AndroidManifest.xml").exists() -> File(userDir, "android/app")
            else -> error("Could not locate :app module directory from ${userDir.absolutePath}")
        }
    }
}
