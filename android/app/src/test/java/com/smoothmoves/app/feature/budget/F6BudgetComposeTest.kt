package com.smoothmoves.app.feature.budget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.smoothmoves.app.data.session.SyncState
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.ui.navigation.AppRoutes
import com.smoothmoves.app.ui.navigation.SmoothMovesNavHost
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class F6BudgetComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-me",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-me",
    )

    @Test
    fun S6_03_S6_04_S6_08_thresholdBannersDismissibleSetBudgetCardAndScreenReaderCategorySemantics() {
        val packingCategory = Category(
            id = "cat-packing_supplies",
            name = "Packing Supplies",
            plannedMinor = 50_000L,
            color = ColorKey.BLUE,
            icon = "inventory_2",
            systemKey = "packing_supplies",
            provenance = sampleProvenance,
        )
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", null, 1, 1, 3, sampleProvenance),
            )
        }
        val budgetRepo = FakeBudgetRepository(
            initialCategories = listOf(packingCategory),
            initialExpenses = listOf(
                Expense(
                    id = "e-1",
                    categoryId = packingCategory.id,
                    amountMinor = 79_000L,
                    date = "2027-03-10",
                    merchant = "Box Depot",
                    note = "Cartons",
                    provenance = sampleProvenance,
                ),
            ),
        )
        val budgetVm = BudgetViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            budgetRepository = budgetRepo,
            networkMonitor = FakeNetworkMonitor(true),
            localeProvider = { Locale.US },
        )

        composeRule.setContent {
            SmoothMovesTheme {
                BudgetRoute(viewModel = budgetVm)
            }
        }

        // S6.4: Dismissible "Set your total budget" card can be dismissed without affecting categories/expenses
        composeRule.onNodeWithText("Set your total budget").assertIsDisplayed()
        composeRule.onNodeWithText("Not now").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Not now").fetchSemanticsNodes().size)
        assertEquals(1, budgetRepo.categoriesFlow.value.size)
        assertEquals(1, budgetRepo.expensesFlow.value.size)

        // S6.8: Screen reader semantics announce category spent and planned values as text
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("cat_cat-packing_supplies")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(
            "Packing Supplies: spent $790.00 of $500.00 planned (158%)",
        ).assertIsDisplayed()

        // S6.3: Total $1,000.00 (100_000) with spent $790.00 -> OK (no warning or over banner)
        moveRepo.updateBudgetTotal("move-1", 100_000L, "uid-me")
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("budget_summary_card")
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("You've used", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("You're over budget", substring = true).fetchSemanticsNodes().size)

        // Spent $800.00 (80_000) -> WARNING ("You've used 80% of your budget")
        budgetRepo.expensesFlow.value = listOf(
            budgetRepo.expensesFlow.value.single().copy(amountMinor = 80_000L),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("You've used 80% of your budget").assertIsDisplayed()

        // Spent $1,000.00 (100_000) -> OVER ("You're over budget by $0.00")
        budgetRepo.expensesFlow.value = listOf(
            budgetRepo.expensesFlow.value.single().copy(amountMinor = 100_000L),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("You're over budget by $0.00").assertIsDisplayed()
    }

    @Test
    fun C_STA_01_C_FRM_01_C_FNT_01_budgetStatesSingleSharedFormsAnd200PercentFontScaleInBothThemes() {
        // C-FRM-01: Verify single shared form implementation per concept (Category & Expense)
        val userDir = File(System.getProperty("user.dir") ?: ".")
        val appDir = when {
            File(userDir, "src/main/AndroidManifest.xml").exists() -> userDir
            File(userDir, "app/src/main/AndroidManifest.xml").exists() -> File(userDir, "app")
            else -> File(userDir, "android/app")
        }
        val budgetDir = File(appDir, "src/main/java/com/smoothmoves/app/feature/budget")
        val catFormDefs = budgetDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sumOf { f -> Regex("""fun\s+CategoryEditorFormDialog\s*\(""").findAll(f.readText()).count() }
        val expFormDefs = budgetDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sumOf { f -> Regex("""fun\s+ExpenseEditorFormDialog\s*\(""").findAll(f.readText()).count() }
        assertEquals("Expected single shared CategoryEditorFormDialog (G27)", 1, catFormDefs)
        assertEquals("Expected single shared ExpenseEditorFormDialog (G27)", 1, expFormDefs)

        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", 150_000L, 1, 1, 3, sampleProvenance),
            )
        }
        val budgetRepo = FakeBudgetRepository(
            initialCategories = listOf(
                Category("cat-packing_supplies", "Packing Supplies", 30_000L, ColorKey.BLUE, "inventory_2", "packing_supplies", sampleProvenance),
            ),
        )
        val budgetVm = BudgetViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            budgetRepository = budgetRepo,
            networkMonitor = FakeNetworkMonitor(false),
            localeProvider = { Locale.US },
        )

        var syncState by mutableStateOf<SyncState>(SyncState.InitialLoad)
        var isDark by mutableStateOf(false)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(360.dp)) {
                        SmoothMovesNavHost(
                            startDestination = AppRoutes.BUDGET,
                            syncState = syncState,
                            showSyncChip = true,
                            budgetContent = { BudgetRoute(viewModel = budgetVm) },
                        )
                    }
                }
            }
        }

        // C-STA-01: Loading -> Offline + Empty expenses at 200% font scale in light & dark themes (C-FNT-01)
        composeRule.onAllNodesWithText("Downloading your move…")[0].assertIsDisplayed()

        syncState = SyncState.Offline
        for (dark in listOf(false, true)) {
            isDark = dark
            composeRule.waitForIdle()
            composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("budget_summary_card")
            composeRule.onNodeWithText("Budget overview").assertIsDisplayed()
            composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("expenses_empty")
            composeRule.onNodeWithText("No expenses yet").assertIsDisplayed()
        }
    }
}
