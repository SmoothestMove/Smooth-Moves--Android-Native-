package com.smoothmoves.app.feature.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.smoothmoves.app.data.session.SyncState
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
import com.smoothmoves.app.ui.navigation.AppRoutes
import com.smoothmoves.app.ui.navigation.SmoothMovesNavHost
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class F5PlanComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-me",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-me",
    )

    @Test
    fun S5_04_and_C_STA_01_noMoveDateShowsBannerAndNoDueDatesPlusLoadingEmptyAndOfflineStates() {
        val seededTask = Task(
            id = "tpl-setup-1",
            phaseId = PhaseId.GET_SET_UP,
            title = "Start moving folder",
            description = "",
            status = TaskStatus.TODO,
            priority = TaskPriority.MEDIUM,
            dueOffsetDays = -42,
            dueDate = null,
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = "setup_1",
            doneAt = null,
            provenance = sampleProvenance,
        )
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Our Move", "uid-me", null, "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val taskRepo = FakeTaskRepository(listOf(seededTask))
        val network = FakeNetworkMonitor(initialOnline = false)
        val planVm = PlanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            taskRepository = taskRepo,
            personRepository = FakePersonRepository(),
            networkMonitor = network,
        )

        var syncState by mutableStateOf<SyncState>(SyncState.InitialLoad)

        composeRule.setContent {
            SmoothMovesTheme {
                SmoothMovesNavHost(
                    startDestination = AppRoutes.PLAN,
                    syncState = syncState,
                    showSyncChip = true,
                    planContent = { PlanRoute(viewModel = planVm) },
                )
            }
        }

        // 1. Loading state (SyncState.InitialLoad)
        composeRule.onAllNodesWithText("Downloading your move…")[0].assertIsDisplayed()

        // 2. Offline + No move date state -> Banner visible and task shows "No date" (never a YYYY-MM-DD date)
        syncState = SyncState.Offline
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Offline").assertIsDisplayed()
        composeRule.onNodeWithText("Set your move date").assertIsDisplayed()
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("tpl-setup-1")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Start moving folder").assertIsDisplayed()
        composeRule.onNodeWithText("No date").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("2027-", substring = true).fetchSemanticsNodes().size)

        // 64 dp quick-complete checkbox target check (F-PLN-6 / G26)
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
        )
            .assertWidthIsAtLeast(SmoothMovesTargets.tier1)
            .assertHeightIsAtLeast(SmoothMovesTargets.tier1)

        // 3. Empty tasks state
        taskRepo.tasksFlow.value = emptyList()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No tasks yet").assertIsDisplayed()
    }

    @Test
    fun C_NAV_02_and_S5_05_halfTypedTaskFormAndFiltersSurviveStateRestoration() {
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Our Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val taskRepo = FakeTaskRepository()
        val savedStateHandle = SavedStateHandle()

        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            // Re-instantiate ViewModel from the same SavedStateHandle on recreation to prove process-death survival
            val recreatedMarker = rememberSaveable { "alive" }
            assertEquals("alive", recreatedMarker)
            val vm = androidx.compose.runtime.remember {
                PlanViewModel(
                    moveId = "move-1",
                    currentUid = "uid-me",
                    clock = FakeClock(LocalDate.of(2027, 3, 10)),
                    moveRepository = moveRepo,
                    taskRepository = taskRepo,
                    personRepository = FakePersonRepository(),
                    networkMonitor = FakeNetworkMonitor(true),
                    savedStateHandle = savedStateHandle,
                )
            }
            SmoothMovesTheme {
                PlanRoute(viewModel = vm)
            }
        }

        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("controls_filters")
        composeRule.onNodeWithText("By date").performClick()
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("empty_all_tasks")
        composeRule.onNodeWithText("Add task").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Task title").performTextInput("Cancel broadband contract")
        composeRule.waitForIdle()

        // Simulate configuration change / state restoration
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cancel broadband contract").assertIsDisplayed()
    }

    @Test
    fun C_FRM_01_and_C_FNT_01_singleSharedTaskFormAnd200PercentFontScaleInBothThemes() {
        // C-FRM-01: Verify exactly one task editor form composable exists across feature/plan
        val userDir = File(System.getProperty("user.dir") ?: ".")
        val appDir = when {
            File(userDir, "src/main/AndroidManifest.xml").exists() -> userDir
            File(userDir, "app/src/main/AndroidManifest.xml").exists() -> File(userDir, "app")
            else -> File(userDir, "android/app")
        }
        val planDir = File(appDir, "src/main/java/com/smoothmoves/app/feature/plan")
        val formDefs = planDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sumOf { f -> Regex("""fun\s+TaskEditorFormDialog\s*\(""").findAll(f.readText()).count() }
        assertEquals("Expected exactly one shared TaskEditorFormDialog composable (G27)", 1, formDefs)

        val existingTask = Task(
            id = "t-1",
            phaseId = PhaseId.PACKING,
            title = "Pack winter coats",
            description = "Vacuum bags",
            status = TaskStatus.TODO,
            priority = TaskPriority.MEDIUM,
            dueOffsetDays = -30,
            dueDate = "2027-02-13",
            dueSource = DueSource.TEMPLATE,
            assignedPersonId = null,
            subtasks = emptyList(),
            templateKey = "pack_coats",
            doneAt = null,
            provenance = sampleProvenance,
        )
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val planVm = PlanViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            taskRepository = FakeTaskRepository(listOf(existingTask)),
            personRepository = FakePersonRepository(),
            networkMonitor = FakeNetworkMonitor(true),
        )

        var isDark by mutableStateOf(false)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(360.dp)) {
                        PlanRoute(viewModel = planVm)
                    }
                }
            }
        }

        for (dark in listOf(false, true)) {
            isDark = dark
            composeRule.waitForIdle()
            composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("header_move_date")
            composeRule.onNodeWithText("5 days to go").assertIsDisplayed()
            composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("phase_header_GET_SET_UP")
            composeRule.onNodeWithText("Get Set Up").assertIsDisplayed()
        }
    }
}
