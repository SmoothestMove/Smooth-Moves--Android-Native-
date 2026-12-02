package com.smoothmoves.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationAndScaffoldTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun C_NAV_01_backFromDetailReturnsToPreviousAndFromTabReturnsToHomeFirst() {
        lateinit var navController: NavHostController
        composeRule.setContent {
            SmoothMovesTheme {
                navController = rememberNavController()
                SmoothMovesNavHost(navController = navController)
            }
        }

        assertEquals(AppRoutes.HOME, navController.currentDestination?.route)

        composeRule.onNodeWithText("Boxes").performClick()
        composeRule.waitForIdle()
        assertEquals(AppRoutes.BOXES, navController.currentDestination?.route)

        composeRule.runOnUiThread {
            navController.navigate(AppRoutes.boxDetail("00000000-0000-4000-8000-000000000001"))
        }
        composeRule.waitForIdle()
        assertEquals(AppRoutes.BOX_DETAIL, navController.currentDestination?.route)

        var popped = false
        composeRule.runOnUiThread {
            popped = navController.popBackStack()
        }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(AppRoutes.BOXES, navController.currentDestination?.route)

        composeRule.onNodeWithText("Budget").performClick()
        composeRule.waitForIdle()
        assertEquals(AppRoutes.BUDGET, navController.currentDestination?.route)

        composeRule.runOnUiThread {
            popped = navController.popBackStack()
        }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(AppRoutes.HOME, navController.currentDestination?.route)

        composeRule.runOnUiThread {
            popped = navController.popBackStack()
        }
        composeRule.waitForIdle()
        assertFalse("Back on Home must have nothing left to pop so the activity exits", popped)
    }

    @Test
    fun C_NAV_02_selectedTabSurvivesStateRestoration() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            SmoothMovesTheme {
                SmoothMovesNavHost()
            }
        }

        composeRule.onNode(
            hasText("Plan") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected),
        ).performClick()
        composeRule.waitForIdle()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNode(
            hasText("Plan") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected),
        ).assertIsSelected()
    }

    @Test
    fun C_A11Y_01_scaffoldSemanticsAndTargetTiers() {
        composeRule.setContent {
            SmoothMovesTheme {
                SmoothMovesNavHost()
            }
        }

        val selectableTabMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        composeRule.onNode(hasText("Home") and selectableTabMatcher).assertIsSelected()
        composeRule.onNode(hasText("Boxes") and selectableTabMatcher).assertIsNotSelected()

        composeRule.onNodeWithContentDescription("People and spaces")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(SmoothMovesTargets.floor)
            .assertHeightIsAtLeast(SmoothMovesTargets.floor)
        composeRule.onNodeWithContentDescription("Move settings")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(SmoothMovesTargets.floor)
            .assertHeightIsAtLeast(SmoothMovesTargets.floor)
        composeRule.onNodeWithContentDescription("Account")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(SmoothMovesTargets.floor)
            .assertHeightIsAtLeast(SmoothMovesTargets.floor)

        composeRule.onNode(hasText("Make labels") and hasClickAction())
            .assertIsDisplayed()
            .assertHeightIsAtLeast(SmoothMovesTargets.tier1)

        val clickableNodes = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick),
        ).fetchSemanticsNodes()
        assertTrue(clickableNodes.isNotEmpty())
        clickableNodes.forEach { node ->
            val widthDp = with(composeRule.density) { node.boundsInRoot.width.toDp() }
            val heightDp = with(composeRule.density) { node.boundsInRoot.height.toDp() }
            assertTrue(
                "Clickable node ${node.config} width $widthDp must be >= 48.dp",
                widthDp >= 47.5.dp,
            )
            assertTrue(
                "Clickable node ${node.config} height $heightDp must be >= 48.dp",
                heightDp >= 47.5.dp,
            )
        }
    }

    @Test
    fun C_FNT_01_scaffoldRendersAt200PercentFontScaleOnNarrowWindowInBothThemes() {
        var isDark by mutableStateOf(false)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = 2.0f,
                ),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SmoothMovesNavHost()
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("No boxes yet").assertIsDisplayed()
        composeRule.onNodeWithText("Make labels").assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Account")).assertIsDisplayed()

        isDark = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No boxes yet").assertIsDisplayed()
        composeRule.onNodeWithText("Make labels").assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Account")).assertIsDisplayed()
    }
}
