package com.smoothmoves.app.feature.people

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.selection.toggleable
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.ui.components.FormScaffoldDialog
import com.smoothmoves.app.ui.components.PaletteColorSelector
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

data class PersonFormDraft(
    val editingPersonId: String? = null,
    val name: String = "",
    val initials: String = "",
    val initialsManuallyEdited: Boolean = false,
    val color: ColorKey = ColorKey.ORANGE,
    val isLinkedToMe: Boolean = false,
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val initialsErrorRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = editingPersonId != null

    fun withUpdatedName(newName: String): PersonFormDraft {
        val capped = newName.take(Person.MAX_NAME_LENGTH + 5)
        val updatedInitials = if (initialsManuallyEdited) {
            initials
        } else {
            Person.deriveInitials(capped)
        }
        return copy(
            name = capped,
            initials = updatedInitials,
            nameErrorRes = null,
        )
    }

    fun withUpdatedInitials(newInitials: String): PersonFormDraft = copy(
        initials = newInitials.uppercase().take(Person.MAX_INITIALS_LENGTH + 2),
        initialsManuallyEdited = true,
        initialsErrorRes = null,
    )

    fun validated(): PersonFormDraft {
        val trimmedName = name.trim()
        val trimmedInitials = initials.trim().ifEmpty { Person.deriveInitials(trimmedName) }
        val nameErr = if (trimmedName.length !in 1..Person.MAX_NAME_LENGTH) {
            R.string.error_name_required
        } else {
            null
        }
        val initialsErr = if (trimmedInitials.length !in 1..Person.MAX_INITIALS_LENGTH) {
            R.string.error_initials_invalid
        } else {
            null
        }
        return copy(
            initials = trimmedInitials,
            nameErrorRes = nameErr,
            initialsErrorRes = initialsErr,
        )
    }

    val hasValidationErrors: Boolean
        get() = nameErrorRes != null || initialsErrorRes != null

    companion object {
        fun forNewPerson(existingPeople: List<Person>): PersonFormDraft {
            val activeColors = existingPeople.filterNot { it.isArchived }.map { it.color }
            return PersonFormDraft(
                editingPersonId = null,
                color = ColorKey.nextPersonColor(activeColors),
            )
        }

        fun forExistingPerson(person: Person, currentUid: String): PersonFormDraft = PersonFormDraft(
            editingPersonId = person.id,
            name = person.name,
            initials = person.initials,
            initialsManuallyEdited = true,
            color = if (person.color.isStorable) person.color else ColorKey.SLATE,
            isLinkedToMe = person.linkedUid != null && person.linkedUid == currentUid,
        )
    }
}

data class SpaceFormDraft(
    val editingSpaceId: String? = null,
    val name: String = "",
    val kind: SpaceKind = SpaceKind.ROOM,
    val color: ColorKey = ColorKey.BLUE,
    @param:StringRes val nameErrorRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = editingSpaceId != null

    fun validated(): SpaceFormDraft {
        val trimmedName = name.trim()
        val nameErr = if (trimmedName.length !in 1..Space.MAX_NAME_LENGTH) {
            R.string.error_name_required
        } else {
            null
        }
        return copy(nameErrorRes = nameErr)
    }

    val hasValidationErrors: Boolean
        get() = nameErrorRes != null

    companion object {
        fun forNewSpace(existingSpaces: List<Space>): SpaceFormDraft {
            val activeColors = existingSpaces.filterNot { it.isArchived }.map { it.color }
            return SpaceFormDraft(
                editingSpaceId = null,
                kind = SpaceKind.ROOM,
                color = ColorKey.nextPersonColor(activeColors),
            )
        }

        fun forExistingSpace(space: Space): SpaceFormDraft = SpaceFormDraft(
            editingSpaceId = space.id,
            name = space.name,
            kind = if (space.kind.isStorable) space.kind else SpaceKind.ROOM,
            color = if (space.color.isStorable) space.color else ColorKey.SLATE,
        )
    }
}

/**
 * Single shared form composable for both adding and editing a Person (G27, C-FRM-01).
 */
@Composable
fun PersonEditorFormDialog(
    draft: PersonFormDraft,
    hasDuplicateNameWarning: Boolean,
    onDraftChange: (PersonFormDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val extended = SmoothMovesThemeTokens.extendedColors
    val previewInitials = draft.initials.trim()
        .ifEmpty { Person.deriveInitials(draft.name) }
        .ifEmpty { "?" }

    FormScaffoldDialog(
        titleRes = if (draft.isEditMode) R.string.action_edit_person else R.string.action_add_person,
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonColorAvatar(
                initials = previewInitials,
                colorKey = draft.color,
            )
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onDraftChange(draft.withUpdatedName(it)) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.form_field_person_name)) },
                singleLine = true,
                isError = draft.nameErrorRes != null,
                supportingText = draft.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            )
        }

        if (hasDuplicateNameWarning) {
            SemanticBanner(
                iconRes = SmoothMovesIcons.Warning,
                messageRes = R.string.warning_duplicate_person_name,
                containerColor = extended.warningContainer,
                contentColor = extended.onWarningContainer,
            )
        }

        OutlinedTextField(
            value = draft.initials,
            onValueChange = { onDraftChange(draft.withUpdatedInitials(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.form_field_initials)) },
            singleLine = true,
            isError = draft.initialsErrorRes != null,
            supportingText = draft.initialsErrorRes?.let { err -> { Text(text = stringResource(err)) } },
        )

        PaletteColorSelector(
            selectedColor = draft.color,
            onSelectColor = { onDraftChange(draft.copy(color = it)) },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2)
                .toggleable(
                    value = draft.isLinkedToMe,
                    role = Role.Switch,
                    onValueChange = { onDraftChange(draft.copy(isLinkedToMe = it)) },
                )
                .semantics(mergeDescendants = true) {
                    toggleableState = if (draft.isLinkedToMe) ToggleableState.On else ToggleableState.Off
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.form_field_this_is_me),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(
                checked = draft.isLinkedToMe,
                onCheckedChange = null,
            )
        }
    }
}

/**
 * Single shared form composable for both adding and editing a Space (G27, C-FRM-01).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceEditorFormDialog(
    draft: SpaceFormDraft,
    hasDuplicateNameWarning: Boolean,
    onDraftChange: (SpaceFormDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val extended = SmoothMovesThemeTokens.extendedColors
    val storableKinds = listOf(
        SpaceKind.ROOM,
        SpaceKind.STORAGE,
        SpaceKind.UTILITY,
        SpaceKind.OTHER,
    )

    FormScaffoldDialog(
        titleRes = if (draft.isEditMode) R.string.action_edit_space else R.string.action_add_space,
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpaceColorBadge(
                iconRes = SmoothMovesIcons.Room,
                colorKey = draft.color,
            )
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onDraftChange(draft.copy(name = it, nameErrorRes = null)) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.form_field_space_name)) },
                singleLine = true,
                isError = draft.nameErrorRes != null,
                supportingText = draft.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
            )
        }

        if (hasDuplicateNameWarning) {
            SemanticBanner(
                iconRes = SmoothMovesIcons.Warning,
                messageRes = R.string.warning_duplicate_space_name,
                containerColor = extended.warningContainer,
                contentColor = extended.onWarningContainer,
            )
        }

        Text(
            text = stringResource(R.string.form_field_space_kind),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            storableKinds.forEach { kind ->
                FilterChip(
                    selected = draft.kind == kind,
                    onClick = { onDraftChange(draft.copy(kind = kind)) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(spaceKindLabelRes(kind))) },
                )
            }
        }

        PaletteColorSelector(
            selectedColor = draft.color,
            onSelectColor = { onDraftChange(draft.copy(color = it)) },
        )
    }
}

@StringRes
fun spaceKindLabelRes(kind: SpaceKind): Int = when (kind) {
    SpaceKind.ROOM -> R.string.space_kind_room
    SpaceKind.STORAGE -> R.string.space_kind_storage
    SpaceKind.UTILITY -> R.string.space_kind_utility
    SpaceKind.OTHER -> R.string.space_kind_other
    SpaceKind.UNKNOWN -> R.string.status_unknown
}
