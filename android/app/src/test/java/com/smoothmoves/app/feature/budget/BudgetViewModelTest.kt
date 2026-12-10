package com.smoothmoves.app.feature.budget

import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.MoneyParseError
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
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
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BudgetViewModelTest {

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
    fun V_BDG_01_deletingCategoryWithExpensesRequiresMoveToMiscConfirmationAndUndoRestoresBoth() = runTest(testDispatcher) {
        val miscCategory = Category(
            id = Ids.CATEGORY_MISCELLANEOUS_ID,
            name = "Miscellaneous",
            plannedMinor = 0L,
            color = ColorKey.SLATE,
            icon = "more_horiz",
            systemKey = "miscellaneous",
            provenance = sampleProvenance,
        )
        val cleaningCategory = Category(
            id = "cat-cleaning",
            name = "Cleaning",
            plannedMinor = 15_000L,
            color = ColorKey.TEAL,
            icon = "home",
            systemKey = null,
            provenance = sampleProvenance,
        )
        val threeExpenses = (1..3).map { idx ->
            Expense(
                id = "exp-$idx",
                categoryId = cleaningCategory.id,
                amountMinor = 2_500L * idx,
                date = "2027-03-0$idx",
                merchant = "Cleaner $idx",
                note = "",
                provenance = sampleProvenance,
            )
        }

        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", 100_000L, 1, 1, 3, sampleProvenance),
            )
        }
        val budgetRepo = FakeBudgetRepository(
            initialCategories = listOf(cleaningCategory, miscCategory),
            initialExpenses = threeExpenses,
        )
        val vm = BudgetViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = FakeClock(LocalDate.of(2027, 3, 10)),
            moveRepository = moveRepo,
            budgetRepository = budgetRepo,
            networkMonitor = FakeNetworkMonitor(true),
            localeProvider = { Locale.US },
        )

        // Open Edit Category on Cleaning and request delete -> must require confirmation naming the 3 expenses
        vm.openEditCategoryForm(cleaningCategory)
        vm.requestDeleteOpenCategory()

        assertNotNull(vm.uiState.value.pendingCategoryDelete)
        assertEquals(3, vm.uiState.value.pendingCategoryDelete?.expenseCount)
        assertEquals(2, budgetRepo.categoriesFlow.value.size)

        // Confirm "Move 3 expenses to Miscellaneous and delete"
        vm.confirmDeleteCategoryMovingExpenses()
        assertNull(vm.uiState.value.pendingCategoryDelete)
        assertEquals(listOf(Ids.CATEGORY_MISCELLANEOUS_ID), budgetRepo.categoriesFlow.value.map { it.id })
        assertTrue(budgetRepo.expensesFlow.value.all { it.categoryId == Ids.CATEGORY_MISCELLANEOUS_ID })

        // Undo restores both the Cleaning category and all 3 expenses' categoryId (S6.5)
        vm.undoPendingAction()
        assertEquals(2, budgetRepo.categoriesFlow.value.size)
        assertTrue(budgetRepo.categoriesFlow.value.any { it.id == "cat-cleaning" })
        assertTrue(budgetRepo.expensesFlow.value.all { it.categoryId == "cat-cleaning" })
    }

    @Test
    fun S6_01_S6_02_S6_06_S6_07_localeParsingInlineRejectionsDocumentIdPreservationAndClockDefaultDate() = runTest(testDispatcher) {
        val packingCategory = Category(
            id = "cat-packing_supplies",
            name = "Packing Supplies",
            plannedMinor = 20_000L,
            color = ColorKey.BLUE,
            icon = "inventory_2",
            systemKey = "packing_supplies",
            provenance = sampleProvenance,
        )
        val transportCategory = Category(
            id = "cat-transportation",
            name = "Transportation",
            plannedMinor = 50_000L,
            color = ColorKey.PURPLE,
            icon = "local_shipping",
            systemKey = "transportation",
            provenance = sampleProvenance,
        )
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "move-1" to Move("move-1", "Spring Move", "uid-me", "2027-03-15", "USD", 200_000L, 1, 1, 3, sampleProvenance),
            )
        }
        val budgetRepo = FakeBudgetRepository(
            initialCategories = listOf(packingCategory, transportCategory),
        )
        var activeLocale = Locale.GERMANY
        val clock = FakeClock(LocalDate.of(2027, 3, 10))
        val vm = BudgetViewModel(
            moveId = "move-1",
            currentUid = "uid-me",
            clock = clock,
            moveRepository = moveRepo,
            budgetRepository = budgetRepo,
            networkMonitor = FakeNetworkMonitor(true),
            localeProvider = { activeLocale },
        )

        // S6.7: New expense defaults date to clock.today() ("2027-03-10")
        vm.openAddExpenseForm()
        assertEquals("2027-03-10", vm.uiState.value.openExpenseDraft?.date)

        // S6.2: Reject 0, -5, 12.345 (USD), and abc with specific inline errors
        activeLocale = Locale.US
        val invalidCases = listOf(
            "0" to MoneyParseError.ZERO_NOT_ALLOWED,
            "-5" to MoneyParseError.NEGATIVE,
            "12.345" to MoneyParseError.TOO_MANY_DECIMALS,
            "abc" to MoneyParseError.NOT_A_NUMBER,
        )
        for ((badInput, expectedErr) in invalidCases) {
            vm.updateExpenseFormDraft(vm.uiState.value.openExpenseDraft!!.copy(amountInput = badInput, amountError = null))
            vm.saveExpenseForm()
            assertEquals("Input '$badInput' should fail with $expectedErr", expectedErr, vm.uiState.value.openExpenseDraft?.amountError)
            assertTrue(budgetRepo.expensesFlow.value.isEmpty())
        }

        // S6.1 (German locale): "1.234,50" -> 123450 minor units; choose Transportation to verify last-used category
        activeLocale = Locale.GERMANY
        vm.updateExpenseFormDraft(
            vm.uiState.value.openExpenseDraft!!.copy(
                amountInput = "1.234,50",
                categoryId = transportCategory.id,
                merchant = "Van Rental DE",
                amountError = null,
            ),
        )
        vm.saveExpenseForm()
        assertNull(vm.uiState.value.openExpenseDraft)
        assertEquals(1, budgetRepo.expensesFlow.value.size)
        val germanSaved = budgetRepo.expensesFlow.value.single()
        assertEquals(123_450L, germanSaved.amountMinor)

        // S6.1 (US locale): "1,234.50" -> 123450 minor units, and default category is last-used (Transportation)
        activeLocale = Locale.US
        vm.openAddExpenseForm()
        assertEquals(transportCategory.id, vm.uiState.value.openExpenseDraft?.categoryId)
        vm.updateExpenseFormDraft(
            vm.uiState.value.openExpenseDraft!!.copy(
                amountInput = "1,234.50",
                merchant = "Van Rental US",
            ),
        )
        vm.saveExpenseForm()
        assertEquals(2, budgetRepo.expensesFlow.value.size)
        val usSaved = budgetRepo.expensesFlow.value.first { it.merchant == "Van Rental US" }
        assertEquals(123_450L, usSaved.amountMinor)

        // S6.6: Editing an expense's amount keeps its exact document id unchanged
        val originalId = usSaved.id
        vm.openEditExpenseForm(usSaved)
        vm.updateExpenseFormDraft(vm.uiState.value.openExpenseDraft!!.copy(amountInput = "500.00"))
        vm.saveExpenseForm()

        assertEquals(2, budgetRepo.expensesFlow.value.size)
        val edited = budgetRepo.expensesFlow.value.first { it.merchant == "Van Rental US" }
        assertEquals(originalId, edited.id)
        assertEquals(50_000L, edited.amountMinor)
    }
}
