package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import kotlinx.coroutines.flow.Flow

data class CategoryUpdates(
    val name: String? = null,
    val plannedMinor: Long? = null,
    val color: ColorKey? = null,
    val icon: String? = null,
)

data class ExpenseUpdates(
    val categoryId: String? = null,
    val amountMinor: Long? = null,
    val date: String? = null,
    val merchant: String? = null,
    val note: String? = null,
)

interface BudgetRepository {
    fun observeCategories(moveId: String): Flow<List<Category>>

    fun observeExpenses(moveId: String): Flow<List<Expense>>

    fun createCategory(
        moveId: String,
        categoryId: String,
        name: String,
        plannedMinor: Long,
        color: ColorKey,
        icon: String,
        actorUid: String,
    )

    fun updateCategory(
        moveId: String,
        categoryId: String,
        updates: CategoryUpdates,
        actorUid: String,
    )

    fun deleteCategory(
        moveId: String,
        categoryId: String,
    )

    fun deleteCategoryMovingExpensesToMiscBatch(
        moveId: String,
        categoryId: String,
        expenseIds: List<String>,
        actorUid: String,
    )

    fun recreateCategoryAndRestoreExpensesBatch(
        moveId: String,
        category: Category,
        expenseIdsToReassign: List<String>,
        actorUid: String,
    )

    fun createExpense(
        moveId: String,
        expenseId: String,
        categoryId: String,
        amountMinor: Long,
        date: String,
        merchant: String,
        note: String,
        actorUid: String,
    )

    fun updateExpense(
        moveId: String,
        expenseId: String,
        updates: ExpenseUpdates,
        actorUid: String,
    )

    fun deleteExpense(
        moveId: String,
        expenseId: String,
    )

    fun recreateExpense(
        moveId: String,
        expense: Expense,
        actorUid: String,
    )

    fun applyBudgetPresetBatch(
        moveId: String,
        budgetTotalMinor: Long,
        allocations: List<CalculatedCategoryAllocation>,
        existingCategoryIds: Set<String>,
        actorUid: String,
    ) {
        allocations.forEach { alloc ->
            val catId = alloc.spec.categoryId
            if (catId in existingCategoryIds) {
                updateCategory(
                    moveId = moveId,
                    categoryId = catId,
                    updates = CategoryUpdates(plannedMinor = alloc.plannedMinor),
                    actorUid = actorUid,
                )
            } else {
                createCategory(
                    moveId = moveId,
                    categoryId = catId,
                    name = alloc.spec.defaultName,
                    plannedMinor = alloc.plannedMinor,
                    color = alloc.spec.color,
                    icon = alloc.spec.iconKey,
                    actorUid = actorUid,
                )
            }
        }
    }
}
