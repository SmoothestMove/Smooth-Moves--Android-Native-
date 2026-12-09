package com.smoothmoves.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.feature.people.PersonEditorFormDialog
import com.smoothmoves.app.feature.people.PersonFormDraft
import com.smoothmoves.app.feature.people.SpaceEditorFormDialog
import com.smoothmoves.app.feature.people.SpaceFormDraft
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun personDisplayName(person: Person): String =
    if (person.isArchived) {
        stringResource(R.string.person_archived_format, person.name)
    } else {
        person.name
    }

@Composable
fun spaceDisplayName(space: Space): String =
    if (space.isArchived) {
        stringResource(R.string.person_archived_format, space.name)
    } else {
        space.name
    }

/**
 * Shared Person picker used across Box form, Label creation, and Task form (S2, 04_DESIGN_SYSTEM.md §8).
 * Hides archived people unless already selected (where they show "Name (archived)"), and supports inline Add New.
 */
@Composable
fun PersonPicker(
    people: List<Person>,
    selectedPersonId: String?,
    onSelectPersonId: (String?) -> Unit,
    onCreatePersonInline: (name: String, initials: String, color: ColorKey, linkToMe: Boolean) -> String,
    modifier: Modifier = Modifier,
    @StringRes labelRes: Int = R.string.picker_person_label,
    allowUnassigned: Boolean = true,
) {
    var showChooser by rememberSaveable { mutableStateOf(false) }
    var inlineFormDraft by remember { mutableStateOf<PersonFormDraft?>(null) }

    val selectedPerson = people.firstOrNull { it.id == selectedPersonId }
    val selectablePeople = remember(people, selectedPersonId) {
        people.filter { !it.isArchived || it.id == selectedPersonId }
            .sortedWith(compareByDescending<Person> { it.isMemberRole }.thenBy { it.name.lowercase() })
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.titleSmall,
        )
        OutlinedButton(
            onClick = { showChooser = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedPerson != null) {
                    PersonColorAvatar(
                        initials = selectedPerson.initials,
                        colorKey = selectedPerson.color,
                    )
                    Text(
                        text = personDisplayName(selectedPerson),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.picker_person_unassigned),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }

    if (showChooser) {
        AlertDialog(
            onDismissRequest = { showChooser = false },
            title = { Text(text = stringResource(labelRes)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                ) {
                    if (allowUnassigned) {
                        PickerOptionRow(
                            label = stringResource(R.string.picker_person_unassigned),
                            isSelected = selectedPersonId == null,
                            onClick = {
                                onSelectPersonId(null)
                                showChooser = false
                            },
                        )
                    }
                    selectablePeople.forEach { person ->
                        val label = personDisplayName(person)
                        PickerOptionRow(
                            label = label,
                            isSelected = person.id == selectedPersonId,
                            leading = {
                                PersonColorAvatar(
                                    initials = person.initials,
                                    colorKey = person.color,
                                )
                            },
                            onClick = {
                                onSelectPersonId(person.id)
                                showChooser = false
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showChooser = false
                            inlineFormDraft = PersonFormDraft.forNewPerson(people)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.picker_person_add_new))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showChooser = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_close))
                }
            },
        )
    }

    inlineFormDraft?.let { draft ->
        val duplicateWarning = draft.name.trim().isNotEmpty() && people.any {
            it.name.equals(draft.name.trim(), ignoreCase = true)
        }
        PersonEditorFormDialog(
            draft = draft,
            hasDuplicateNameWarning = duplicateWarning,
            onDraftChange = { inlineFormDraft = it },
            onDismiss = { inlineFormDraft = null },
            onSave = {
                val checked = draft.validated()
                if (checked.hasValidationErrors) {
                    inlineFormDraft = checked
                } else {
                    val createdId = onCreatePersonInline(
                        checked.name.trim(),
                        checked.initials.trim(),
                        checked.color,
                        checked.isLinkedToMe,
                    )
                    onSelectPersonId(createdId)
                    inlineFormDraft = null
                }
            },
        )
    }
}

/**
 * Shared Space picker used across Box form and Label creation (S2, 04_DESIGN_SYSTEM.md §8).
 * Hides archived spaces unless already selected (where they show "Name (archived)"), and supports inline Add New.
 */
@Composable
fun SpacePicker(
    spaces: List<Space>,
    selectedSpaceId: String?,
    onSelectSpaceId: (String?) -> Unit,
    onCreateSpaceInline: (name: String, kind: SpaceKind, color: ColorKey, icon: String) -> String,
    modifier: Modifier = Modifier,
) {
    var showChooser by rememberSaveable { mutableStateOf(false) }
    var inlineFormDraft by remember { mutableStateOf<SpaceFormDraft?>(null) }

    val selectedSpace = spaces.firstOrNull { it.id == selectedSpaceId }
    val selectableSpaces = remember(spaces, selectedSpaceId) {
        spaces.filter { !it.isArchived || it.id == selectedSpaceId }
            .sortedBy { it.name.lowercase() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
    ) {
        Text(
            text = stringResource(R.string.picker_space_label),
            style = MaterialTheme.typography.titleSmall,
        )
        OutlinedButton(
            onClick = { showChooser = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedSpace != null) {
                    SpaceColorBadge(
                        iconRes = SmoothMovesIcons.forSpaceIcon(selectedSpace.icon),
                        colorKey = selectedSpace.color,
                    )
                    Text(
                        text = spaceDisplayName(selectedSpace),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.picker_space_unassigned),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }

    if (showChooser) {
        AlertDialog(
            onDismissRequest = { showChooser = false },
            title = { Text(text = stringResource(R.string.picker_space_label)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                ) {
                    PickerOptionRow(
                        label = stringResource(R.string.picker_space_unassigned),
                        isSelected = selectedSpaceId == null,
                        onClick = {
                            onSelectSpaceId(null)
                            showChooser = false
                        },
                    )
                    selectableSpaces.forEach { space ->
                        val label = spaceDisplayName(space)
                        PickerOptionRow(
                            label = label,
                            isSelected = space.id == selectedSpaceId,
                            leading = {
                                SpaceColorBadge(
                                    iconRes = SmoothMovesIcons.forSpaceIcon(space.icon),
                                    colorKey = space.color,
                                )
                            },
                            onClick = {
                                onSelectSpaceId(space.id)
                                showChooser = false
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showChooser = false
                            inlineFormDraft = SpaceFormDraft.forNewSpace(spaces)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SmoothMovesTargets.tier2),
                    ) {
                        Text(text = stringResource(R.string.picker_space_add_new))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showChooser = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_close))
                }
            },
        )
    }

    inlineFormDraft?.let { draft ->
        val duplicateWarning = draft.name.trim().isNotEmpty() && spaces.any {
            it.name.equals(draft.name.trim(), ignoreCase = true)
        }
        val takenIcons = remember(spaces, draft.editingSpaceId) {
            spaces.filter { !it.isArchived && it.id != draft.editingSpaceId }.map { it.icon }.toSet()
        }
        SpaceEditorFormDialog(
            draft = draft,
            hasDuplicateNameWarning = duplicateWarning,
            takenSpaceIcons = takenIcons,
            onDraftChange = { inlineFormDraft = it },
            onDismiss = { inlineFormDraft = null },
            onSave = {
                val checked = draft.validated(takenIcons)
                if (checked.hasValidationErrors) {
                    inlineFormDraft = checked
                } else {
                    val createdId = onCreateSpaceInline(
                        checked.name.trim(),
                        checked.kind,
                        checked.color,
                        checked.icon.storageKey,
                    )
                    onSelectSpaceId(createdId)
                    inlineFormDraft = null
                }
            },
        )
    }
}

@Composable
private fun PickerOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2)
            .semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(SmoothMovesSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
