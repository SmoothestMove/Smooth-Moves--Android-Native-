package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.domain.model.ColorKey
import java.math.BigInteger

enum class BudgetPresetMode {
    BLANK,
    CALCULATED,
}

enum class MoveDistancePreset {
    SHORT_DISTANCE,
    LONG_DISTANCE,
}

data class DefaultBudgetCategorySpec(
    val systemKey: String,
    val defaultName: String,
    val iconKey: String,
    val color: ColorKey,
    val shortDistanceMinPercent: Int,
    val shortDistanceMaxPercent: Int,
    val shortDistanceMidpointHalfPct: Int,
    val longDistanceMinPercent: Int,
    val longDistanceMaxPercent: Int,
    val longDistanceMidpointHalfPct: Int,
) {
    val categoryId: String
        get() = Ids.systemCategoryId(systemKey)
}

data class CalculatedCategoryAllocation(
    val spec: DefaultBudgetCategorySpec,
    val minPercent: Int,
    val maxPercent: Int,
    val plannedMinor: Long,
)

/**
 * Pure integer minor-unit budget allocation calculator derived from
 * `docs/shared/budgetDesign/BudgetFormulas.png`.
 *
 * Uses exact integer arithmetic only (Guardrail G7: never floating point).
 * Normalizes statistical range midpoints so planned category amounts sum to
 * 100% of `budgetTotalMinor` while keeping every category inside its published range.
 */
object BudgetPresetCalculator {

    const val SHORT_DISTANCE_WEIGHT_SUM: Int = 215 // 107.5% * 2 in half-percent units
    const val LONG_DISTANCE_WEIGHT_SUM: Int = 210 // 105.0% * 2 in half-percent units

    val DEFAULT_SPECS: List<DefaultBudgetCategorySpec> = listOf(
        DefaultBudgetCategorySpec(
            systemKey = "transportation",
            defaultName = "Transportation",
            iconKey = "local_shipping",
            color = ColorKey.PURPLE,
            shortDistanceMinPercent = 40,
            shortDistanceMaxPercent = 60,
            shortDistanceMidpointHalfPct = 100, // 50.0%
            longDistanceMinPercent = 65,
            longDistanceMaxPercent = 85,
            longDistanceMidpointHalfPct = 150, // 75.0%
        ),
        DefaultBudgetCategorySpec(
            systemKey = "packing_supplies",
            defaultName = "Packing Supplies",
            iconKey = "inventory_2",
            color = ColorKey.BLUE,
            shortDistanceMinPercent = 15,
            shortDistanceMaxPercent = 25,
            shortDistanceMidpointHalfPct = 40, // 20.0%
            longDistanceMinPercent = 3,
            longDistanceMaxPercent = 7,
            longDistanceMidpointHalfPct = 10, // 5.0%
        ),
        DefaultBudgetCategorySpec(
            systemKey = "professional_services",
            defaultName = "Professional Services",
            iconKey = "work",
            color = ColorKey.PINK,
            shortDistanceMinPercent = 0,
            shortDistanceMaxPercent = 10,
            shortDistanceMidpointHalfPct = 10, // 5.0%
            longDistanceMinPercent = 5,
            longDistanceMaxPercent = 10,
            longDistanceMidpointHalfPct = 15, // 7.5%
        ),
        DefaultBudgetCategorySpec(
            systemKey = "new_home_essentials",
            defaultName = "New Home Essentials",
            iconKey = "home",
            color = ColorKey.ORANGE,
            shortDistanceMinPercent = 5,
            shortDistanceMaxPercent = 15,
            shortDistanceMidpointHalfPct = 20, // 10.0%
            longDistanceMinPercent = 3,
            longDistanceMaxPercent = 7,
            longDistanceMidpointHalfPct = 10, // 5.0%
        ),
        DefaultBudgetCategorySpec(
            systemKey = "food_refreshments",
            defaultName = "Food & Refreshments",
            iconKey = "restaurant",
            color = ColorKey.GREEN,
            shortDistanceMinPercent = 5,
            shortDistanceMaxPercent = 10,
            shortDistanceMidpointHalfPct = 15, // 7.5%
            longDistanceMinPercent = 3,
            longDistanceMaxPercent = 7,
            longDistanceMidpointHalfPct = 10, // 5.0%
        ),
        DefaultBudgetCategorySpec(
            systemKey = "miscellaneous",
            defaultName = "Miscellaneous",
            iconKey = "more_horiz",
            color = ColorKey.SLATE,
            shortDistanceMinPercent = 10,
            shortDistanceMaxPercent = 20,
            shortDistanceMidpointHalfPct = 30, // 15.0%
            longDistanceMinPercent = 5,
            longDistanceMaxPercent = 10,
            longDistanceMidpointHalfPct = 15, // 7.5%
        ),
    )

    fun calculateAllocations(
        budgetTotalMinor: Long,
        presetMode: BudgetPresetMode,
        distancePreset: MoveDistancePreset = MoveDistancePreset.SHORT_DISTANCE,
    ): List<CalculatedCategoryAllocation> {
        require(budgetTotalMinor >= 0L) { "budgetTotalMinor must be >= 0" }

        if (presetMode == BudgetPresetMode.BLANK || budgetTotalMinor == 0L) {
            return DEFAULT_SPECS.map { spec ->
                val (minPct, maxPct) = rangeFor(spec, distancePreset)
                CalculatedCategoryAllocation(
                    spec = spec,
                    minPercent = minPct,
                    maxPercent = maxPct,
                    plannedMinor = 0L,
                )
            }
        }

        val weightSum = BigInteger.valueOf(
            when (distancePreset) {
                MoveDistancePreset.SHORT_DISTANCE -> SHORT_DISTANCE_WEIGHT_SUM.toLong()
                MoveDistancePreset.LONG_DISTANCE -> LONG_DISTANCE_WEIGHT_SUM.toLong()
            },
        )
        val totalBig = BigInteger.valueOf(budgetTotalMinor)
        var allocatedSoFar = 0L

        return DEFAULT_SPECS.mapIndexed { index, spec ->
            val (minPct, maxPct) = rangeFor(spec, distancePreset)
            val planned = if (index == DEFAULT_SPECS.lastIndex) {
                // Assign exact remainder to Miscellaneous/Contingency so sum == budgetTotalMinor
                (budgetTotalMinor - allocatedSoFar).coerceAtLeast(0L)
            } else {
                val weight = BigInteger.valueOf(weightFor(spec, distancePreset).toLong())
                val share = totalBig.multiply(weight).divide(weightSum).toLong()
                allocatedSoFar += share
                share
            }
            CalculatedCategoryAllocation(
                spec = spec,
                minPercent = minPct,
                maxPercent = maxPct,
                plannedMinor = planned,
            )
        }
    }

    private fun rangeFor(
        spec: DefaultBudgetCategorySpec,
        distance: MoveDistancePreset,
    ): Pair<Int, Int> = when (distance) {
        MoveDistancePreset.SHORT_DISTANCE -> spec.shortDistanceMinPercent to spec.shortDistanceMaxPercent
        MoveDistancePreset.LONG_DISTANCE -> spec.longDistanceMinPercent to spec.longDistanceMaxPercent
    }

    private fun weightFor(
        spec: DefaultBudgetCategorySpec,
        distance: MoveDistancePreset,
    ): Int = when (distance) {
        MoveDistancePreset.SHORT_DISTANCE -> spec.shortDistanceMidpointHalfPct
        MoveDistancePreset.LONG_DISTANCE -> spec.longDistanceMidpointHalfPct
    }
}
