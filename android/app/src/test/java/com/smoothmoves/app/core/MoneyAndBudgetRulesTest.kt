package com.smoothmoves.app.core

import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.rules.BudgetState
import com.smoothmoves.app.domain.rules.BudgetThresholdState
import com.smoothmoves.app.testutil.TestJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class MoneyAndBudgetRulesTest {

    private val vectors: Map<String, Any?> = TestJson.loadResourceObject("test-vectors.json")
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-a",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-a",
    )

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_MON_01_moneyParsePassesAllParseAndRejectVectorsAndFormattingRoundTrips() {
        val moneySection = vectors["money"] as Map<String, Any?>
        val parseCases = moneySection["parse"] as List<Map<String, Any?>>
        val rejectCases = moneySection["reject"] as List<Map<String, Any?>>

        parseCases.forEach { entry ->
            val locale = Locale.forLanguageTag(entry["locale"] as String)
            val input = entry["input"] as String
            val expectedMinor = entry["minor"] as Long
            val result = Money.parse(input = input, locale = locale, currencyCode = "USD")
            assertTrue("Expected success for '$input' in $locale, got $result", result.isSuccess)
            assertEquals(expectedMinor, result.getOrNull())
        }

        rejectCases.forEach { entry ->
            val locale = Locale.forLanguageTag(entry["locale"] as String)
            val input = entry["input"] as String
            val result = Money.parse(input = input, locale = locale, currencyCode = "USD")
            assertTrue("Expected failure for '$input' in $locale, got $result", result.isFailure)
        }

        // Additional S6 cases: single decimal "1234.5" -> 123450, allowZero for category planned amounts
        assertEquals(123450L, Money.parse("1234.5", Locale.US, "USD").getOrNull())
        assertEquals(0L, Money.parse("0", Locale.US, "USD", allowZero = true).getOrNull())

        // Zero-decimal currency (JPY) and 3-decimal currency (KWD)
        assertEquals(1500L, Money.parse("1,500", Locale.US, "JPY").getOrNull())
        assertEquals(MoneyParseError.TOO_MANY_DECIMALS, Money.parse("1500.5", Locale.US, "JPY").errorOrNull())
        assertEquals(12345L, Money.parse("12.345", Locale.US, "KWD").getOrNull())

        // Contract invariant 6: exact round-trip in en-US (1,234.50) and de-DE (1.234,50)
        val usFormatted = Money.formatAmount(123450L, Locale.US, "USD")
        val deFormatted = Money.formatAmount(123450L, Locale.GERMANY, "EUR")
        assertEquals("1,234.50", usFormatted)
        assertEquals("1.234,50", deFormatted)
        assertEquals(123450L, Money.parse(usFormatted, Locale.US, "USD").getOrNull())
        assertEquals(123450L, Money.parse(deFormatted, Locale.GERMANY, "EUR").getOrNull())

        val usCurrencyString = Money.formatCurrency(123450L, Locale.US, "USD")
        assertEquals(123450L, Money.parse(usCurrencyString, Locale.US, "USD").getOrNull())
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun U_MON_02_budgetStatePassesAllThresholdVectorsWithIntegerMaths() {
        val section = vectors["budgetThresholds"] as Map<String, Any?>
        val totalMinor = section["totalMinor"] as Long
        val cases = section["cases"] as List<Map<String, Any?>>

        cases.forEach { entry ->
            val spentMinor = entry["spentMinor"] as Long
            val expectedState = BudgetThresholdState.valueOf(entry["state"] as String)
            val actualState = BudgetState.evaluateThreshold(spentMinor, totalMinor)
            assertEquals("spent=$spentMinor total=$totalMinor", expectedState, actualState)
        }

        // Unset total yields UNSET
        assertEquals(BudgetThresholdState.UNSET, BudgetState.evaluateThreshold(50_00L, null))
        assertEquals(BudgetThresholdState.UNSET, BudgetState.evaluateThreshold(50_00L, 0L))

        // Summary & per-category threshold evaluation
        val catTruck = Category(
            id = "cat-truck_rental",
            name = "Truck Rental",
            plannedMinor = 500_00L,
            color = ColorKey.BLUE,
            icon = "truck",
            systemKey = "truck_rental",
            provenance = sampleProvenance,
        )
        val catSupplies = Category(
            id = "cat-packing_supplies",
            name = "Packing Supplies",
            plannedMinor = 0L,
            color = ColorKey.ORANGE,
            icon = "box",
            systemKey = "packing_supplies",
            provenance = sampleProvenance,
        )
        val expenses = listOf(
            Expense("e1", catTruck.id, 400_00L, "2027-03-10", "U-Haul", "", sampleProvenance),
            Expense("e2", catSupplies.id, 450_00L, "2027-03-11", "Hardware Store", "", sampleProvenance),
        )

        val summary = BudgetState.summarize(
            budgetTotalMinor = 1000_00L,
            categories = listOf(catTruck, catSupplies),
            expenses = expenses,
        )
        assertEquals(850_00L, summary.spentMinor)
        assertEquals(150_00L, summary.remainingMinor)
        assertEquals(500_00L, summary.plannedTotalMinor)
        assertEquals(BudgetThresholdState.WARNING, summary.state)
        assertEquals(85, summary.usedPercent)
        assertEquals(0L, summary.overByMinor)

        val catSummaries = BudgetState.summarizeByCategory(listOf(catTruck, catSupplies), expenses)
            .associateBy { it.category.id }
        assertEquals(BudgetThresholdState.WARNING, catSummaries.getValue(catTruck.id).state) // 400 / 500 = 80%
        assertEquals(BudgetThresholdState.UNSET, catSummaries.getValue(catSupplies.id).state) // planned == 0

        // Large values near MAX_MINOR_UNITS without Long overflow
        val largeTotal = 500_000_000_00L
        val largeSpent = 400_000_000_00L
        assertEquals(BudgetThresholdState.WARNING, BudgetState.evaluateThreshold(largeSpent, largeTotal))
    }
}
