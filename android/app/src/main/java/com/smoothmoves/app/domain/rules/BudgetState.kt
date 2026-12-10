package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.Expense
import java.math.BigInteger

enum class BudgetThresholdState {
    UNSET,
    OK,
    WARNING,
    OVER,
}

data class BudgetSummary(
    val budgetTotalMinor: Long?,
    val spentMinor: Long,
    val remainingMinor: Long?,
    val plannedTotalMinor: Long,
    val state: BudgetThresholdState,
    val usedPercent: Int?,
    val overByMinor: Long,
)

data class CategorySpendSummary(
    val category: Category,
    val spentMinor: Long,
    val state: BudgetThresholdState,
    val usedPercent: Int?,
)

object BudgetState {
    private val EIGHTY = BigInteger.valueOf(80L)
    private val HUNDRED = BigInteger.valueOf(100L)

    fun evaluateThreshold(
        spentMinor: Long,
        totalMinor: Long?,
    ): BudgetThresholdState {
        if (totalMinor == null || totalMinor <= 0L) {
            return BudgetThresholdState.UNSET
        }
        if (spentMinor >= totalMinor) {
            return BudgetThresholdState.OVER
        }
        val lhs = BigInteger.valueOf(spentMinor).multiply(HUNDRED)
        val rhs = BigInteger.valueOf(totalMinor).multiply(EIGHTY)
        return if (lhs >= rhs) {
            BudgetThresholdState.WARNING
        } else {
            BudgetThresholdState.OK
        }
    }

    fun summarize(
        budgetTotalMinor: Long?,
        categories: List<Category>,
        expenses: List<Expense>,
    ): BudgetSummary {
        val spentMinor = expenses.sumOf { it.amountMinor }
        val plannedTotalMinor = categories.sumOf { it.plannedMinor }
        val state = evaluateThreshold(spentMinor, budgetTotalMinor)
        val hasBudget = budgetTotalMinor != null && budgetTotalMinor > 0L

        val remainingMinor = if (hasBudget) budgetTotalMinor - spentMinor else null
        val usedPercent = if (hasBudget) {
            BigInteger.valueOf(spentMinor)
                .multiply(HUNDRED)
                .divide(BigInteger.valueOf(budgetTotalMinor))
                .toInt()
        } else {
            null
        }
        val overByMinor = if (hasBudget && spentMinor > budgetTotalMinor) {
            spentMinor - budgetTotalMinor
        } else {
            0L
        }

        return BudgetSummary(
            budgetTotalMinor = budgetTotalMinor,
            spentMinor = spentMinor,
            remainingMinor = remainingMinor,
            plannedTotalMinor = plannedTotalMinor,
            state = state,
            usedPercent = usedPercent,
            overByMinor = overByMinor,
        )
    }

    fun summarizeByCategory(
        categories: List<Category>,
        expenses: List<Expense>,
    ): List<CategorySpendSummary> {
        val spentByCategory = expenses.groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

        return categories.map { category ->
            val spent = spentByCategory[category.id] ?: 0L
            val hasPlan = category.plannedMinor > 0L
            val state = evaluateThreshold(
                spentMinor = spent,
                totalMinor = if (hasPlan) category.plannedMinor else null,
            )
            val pct = if (hasPlan) {
                BigInteger.valueOf(spent)
                    .multiply(HUNDRED)
                    .divide(BigInteger.valueOf(category.plannedMinor))
                    .toInt()
            } else {
                null
            }
            CategorySpendSummary(
                category = category,
                spentMinor = spent,
                state = state,
                usedPercent = pct,
            )
        }
    }
}
