package com.smoothmoves.app.feature

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.smoothmoves.app.data.session.MoveSummaryItem
import com.smoothmoves.app.data.session.SyncState
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.feature.account.AccountScreen
import com.smoothmoves.app.feature.account.AccountUiState
import com.smoothmoves.app.feature.auth.AuthMode
import com.smoothmoves.app.feature.auth.AuthScreen
import com.smoothmoves.app.feature.auth.AuthUiState
import com.smoothmoves.app.feature.moves.ChooseMoveScreen
import com.smoothmoves.app.feature.moves.ChooseMoveUiState
import com.smoothmoves.app.ui.navigation.SmoothMovesNavHost
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class F2ScreensComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun S3_authAndChooseMoveOfflineAndCachedMoveStatesRenderAt200PercentFontScale() {
        var isDark by mutableStateOf(false)
        var showChooseMove by mutableStateOf(false)
        var openedMoveId: String? = null

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(320.dp)) {
                        if (!showChooseMove) {
                            AuthScreen(
                                state = AuthUiState(
                                    mode = AuthMode.CREATE_ACCOUNT,
                                    isOnline = false,
                                ),
                                onModeChange = {},
                                onDisplayNameChange = {},
                                onEmailChange = {},
                                onPasswordChange = {},
                                onSubmit = {},
                                onGoogleSignIn = {},
                                onOpenForgotPassword = {},
                                onDismissForgotPassword = {},
                                onConfirmForgotPassword = {},
                                onOpenPrivacyPolicy = {},
                            )
                        } else {
                            ChooseMoveScreen(
                                state = ChooseMoveUiState(
                                    moves = listOf(
                                        MoveSummaryItem(
                                            moveId = "cached-move-1",
                                            name = "Apartment Move",
                                            role = MoveRole.OWNER,
                                            moveDate = "2027-03-15",
                                        ),
                                    ),
                                    isOnline = false,
                                ),
                                onOpenMove = { openedMoveId = it },
                                onCreateNameChange = {},
                                onCreateDateChange = {},
                                onSubmitCreate = {},
                                onJoinCodeChange = {},
                                onSubmitJoin = {},
                                onSignOut = {},
                            )
                        }
                    }
                }
            }
        }

        // Auth offline state in light & dark at 200% font scale
        composeRule.onNodeWithText("You need a connection to sign in.").assertIsDisplayed()
        isDark = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("You need a connection to sign in.").assertIsDisplayed()

        // Choose a move offline: Create/Join disabled, but cached move still opens (E-E2E-07 / S3)
        showChooseMove = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Connect to the internet to create or join a move.").assertIsDisplayed()
        composeRule.onNode(hasText("Create move") and hasClickAction()).assertIsNotEnabled()
        composeRule.onNode(hasText("Join move") and hasClickAction()).assertIsNotEnabled()

        composeRule.onNodeWithText("Apartment Move", substring = true).performClick()
        assertEquals("cached-move-1", openedMoveId)
    }

    @Test
    fun S3_syncChipStatesMoveSwitcherAndAccountD14RenderProperly() {
        var syncState by mutableStateOf<SyncState>(SyncState.InitialLoad)
        var hasMultipleMoves by mutableStateOf(false)
        var showAccount by mutableStateOf(false)

        composeRule.setContent {
            SmoothMovesTheme {
                if (!showAccount) {
                    SmoothMovesNavHost(
                        moveTitle = "City Move",
                        syncState = syncState,
                        showSyncChip = true,
                        hasMultipleMoves = hasMultipleMoves,
                        onSwitchMove = {},
                    )
                } else {
                    AccountScreen(
                        state = AccountUiState(
                            email = "sam@example.com",
                            editedDisplayName = "Sam",
                            isOnline = true,
                        ),
                        onDisplayNameChange = {},
                        onSaveDisplayName = {},
                        onSignOut = {},
                        onOpenDeleteAccount = {},
                        onDismissDeleteAccount = {},
                        onReauthPasswordChange = {},
                        onConfirmDeleteAccount = {},
                        onOpenPrivacyPolicy = {},
                    )
                }
            }
        }

        // InitialLoad shows "Downloading your move…" instead of false empty state (G17, S3.9)
        composeRule.onAllNodes(hasText("Downloading your move…"))[0].assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasContentDescription("Switch move")).fetchSemanticsNodes().size)

        // Transition to Syncing(2) and enable multi-move switcher (D07, F-GLB-5)
        syncState = SyncState.Syncing(pendingCount = 2)
        hasMultipleMoves = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Syncing (2 changes)").assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Switch move")).assertIsDisplayed()

        // Account screen displays D14 ownership-passing explanation
        showAccount = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("pass ownership to the earliest-joined member", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
