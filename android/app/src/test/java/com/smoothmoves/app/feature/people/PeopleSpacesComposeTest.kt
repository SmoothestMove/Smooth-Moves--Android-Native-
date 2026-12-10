package com.smoothmoves.app.feature.people

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.ui.components.PersonPicker
import com.smoothmoves.app.ui.theme.SmoothMovesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PeopleSpacesComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-a",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-a",
    )

    @Test
    fun S2_swatchSpokenNamesForTalkBackAndArchivedPersonPickerResolution() {
        var draft by mutableStateOf(PersonFormDraft(color = ColorKey.BLUE))
        var showPickerInstead by mutableStateOf(false)
        var selectedPersonId by mutableStateOf<String?>("p-archived-sam")

        val archivedSam = Person(
            id = "p-archived-sam",
            name = "Sam",
            initials = "S",
            color = ColorKey.ORANGE,
            linkedUid = null,
            archivedAt = Instant.parse("2027-02-01T00:00:00Z"),
            provenance = sampleProvenance,
        )
        val activeRobin = Person(
            id = "p-robin",
            name = "Robin",
            initials = "R",
            color = ColorKey.TEAL,
            linkedUid = null,
            archivedAt = null,
            provenance = sampleProvenance,
        )

        composeRule.setContent {
            SmoothMovesTheme {
                if (!showPickerInstead) {
                    PersonEditorFormDialog(
                        draft = draft,
                        hasDuplicateNameWarning = true,
                        onDraftChange = { draft = it },
                        onDismiss = {},
                        onSave = {},
                    )
                } else {
                    PersonPicker(
                        people = listOf(archivedSam, activeRobin),
                        selectedPersonId = selectedPersonId,
                        onSelectPersonId = { selectedPersonId = it },
                        onCreatePersonInline = { _, _, _, _ -> "p-created-inline" },
                    )
                }
            }
        }

        // S2 Acceptance 4: Every colour swatch is announced by spoken name with RadioButton role
        val expectedSpokenNames = listOf("Orange", "Blue", "Purple", "Slate", "Green", "Red", "Teal", "Pink")
        expectedSpokenNames.forEach { spokenName ->
            composeRule.onNode(
                hasContentDescription(spokenName) and
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
            ).assertIsDisplayed()
        }
        composeRule.onNodeWithContentDescription("Blue").assertIsSelected()
        composeRule.onNodeWithContentDescription("Purple").performClick()
        assertEquals(ColorKey.PURPLE, draft.color)

        // S2 Acceptance 2: Duplicate name warning displayed
        composeRule.onNodeWithText("Another helper already uses this name", substring = true)
            .assertIsDisplayed()

        // S2 Acceptance 1: Archived person selected in picker still resolves as "Sam (archived)"
        showPickerInstead = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sam (archived)").assertIsDisplayed()
    }

    @Test
    fun C_FRM_01_and_C_FNT_01_singleSharedFormForAddAndEditAnd200FontScaleInLightAndDark() {
        var isDark by mutableStateOf(false)
        val activeSam = Person(
            id = "p-sam",
            name = "Sam",
            initials = "S",
            color = ColorKey.ORANGE,
            linkedUid = "uid-me",
            archivedAt = null,
            provenance = sampleProvenance,
        )
        val state = PeopleSpacesUiState(
            selectedTab = PeopleSpacesTab.PEOPLE,
            visiblePeople = listOf(
                PersonRowItem(
                    person = activeSam,
                    assignedBoxCount = 5,
                    assignedTaskCount = 2,
                    isLinkedToCurrentUser = true,
                ),
            ),
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
            ) {
                SmoothMovesTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(320.dp)) {
                        PeopleSpacesScreen(
                            state = state,
                            onSelectTab = {},
                            onToggleShowArchived = {},
                            onOpenAddPerson = {},
                            onOpenEditPerson = {},
                            onArchivePerson = {},
                            onRestorePerson = {},
                            onUpdatePersonDraft = {},
                            onDismissPersonForm = {},
                            onSavePersonForm = {},
                            onOpenAddSpace = {},
                            onOpenEditSpace = {},
                            onArchiveSpace = {},
                            onRestoreSpace = {},
                            onUpdateSpaceDraft = {},
                            onDismissSpaceForm = {},
                            onSaveSpaceForm = {},
                            onUndoArchive = {},
                            onArchiveSnackbarDismissed = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Sam (me)").assertIsDisplayed()
        composeRule.onNodeWithText("5 boxes · 2 tasks").assertIsDisplayed()
        composeRule.onNodeWithText("Add helper").assertIsDisplayed()

        isDark = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sam (me)").assertIsDisplayed()
        composeRule.onNodeWithText("Add helper").assertIsDisplayed()

        // S2 Acceptance 5 / C-FRM-01: Verify exactly one composable definition per form concept
        val formsFile = locateFormsFile()
        val formsCode = formsFile.readText()
        assertEquals(1, Regex("""fun\s+PersonEditorFormDialog\s*\(""").findAll(formsCode).count())
        assertEquals(1, Regex("""fun\s+SpaceEditorFormDialog\s*\(""").findAll(formsCode).count())
    }

    private fun locateFormsFile(): File {
        val userDir = File(System.getProperty("user.dir") ?: ".")
        val appDir = when {
            File(userDir, "src/main/AndroidManifest.xml").exists() -> userDir
            File(userDir, "app/src/main/AndroidManifest.xml").exists() -> File(userDir, "app")
            else -> File(userDir, "android/app")
        }
        return File(appDir, "src/main/java/com/smoothmoves/app/feature/people/PersonAndSpaceForms.kt")
    }
}
