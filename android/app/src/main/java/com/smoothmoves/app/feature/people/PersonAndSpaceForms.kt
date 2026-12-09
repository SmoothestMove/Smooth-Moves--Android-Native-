package com.smoothmoves.app.feature.people

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.selection.toggleable
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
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
    val roleKind: PersonRoleKind = PersonRoleKind.HELPER,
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
            roleKind = if (person.roleKind.isStorable) person.roleKind else PersonRoleKind.HELPER,
            isLinkedToMe = person.linkedUid != null && person.linkedUid == currentUid,
        )
    }
}

data class SpaceFormDraft(
    val editingSpaceId: String? = null,
    val name: String = "",
    val kind: SpaceKind = SpaceKind.ROOM,
    val color: ColorKey = ColorKey.BLUE,
    val icon: SpaceIcon = SpaceIcon.OTHER_ROOM,
    val iconManuallySelected: Boolean = false,
    @param:StringRes val nameErrorRes: Int? = null,
    @param:StringRes val iconErrorRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = editingSpaceId != null

    fun withUpdatedName(
        newName: String,
        takenSpaceIcons: Set<String> = emptySet(),
    ): SpaceFormDraft {
        val nextIcon = if (iconManuallySelected) {
            icon
        } else {
            SpaceIcon.suggestForSpace(newName, takenSpaceIcons)
        }
        return copy(
            name = newName,
            icon = nextIcon,
            nameErrorRes = null,
            iconErrorRes = null,
        )
    }

    fun withSelectedIcon(newIcon: SpaceIcon): SpaceFormDraft = copy(
        icon = newIcon,
        iconManuallySelected = true,
        iconErrorRes = null,
    )

    fun validated(takenSpaceIcons: Set<String> = emptySet()): SpaceFormDraft {
        val trimmedName = name.trim()
        val nameErr = if (trimmedName.length !in 1..Space.MAX_NAME_LENGTH) {
            R.string.error_name_required
        } else {
            null
        }
        val iconErr = if (icon.storageKey in takenSpaceIcons) {
            R.string.error_space_icon_taken
        } else {
            null
        }
        return copy(nameErrorRes = nameErr, iconErrorRes = iconErr)
    }

    val hasValidationErrors: Boolean
        get() = nameErrorRes != null || iconErrorRes != null

    companion object {
        fun forNewSpace(existingSpaces: List<Space>): SpaceFormDraft {
            val activeSpaces = existingSpaces.filterNot { it.isArchived }
            val activeColors = activeSpaces.map { it.color }
            val takenIcons = activeSpaces.map { it.icon }.toSet()
            return SpaceFormDraft(
                editingSpaceId = null,
                kind = SpaceKind.ROOM,
                color = ColorKey.nextPersonColor(activeColors),
                icon = SpaceIcon.suggestForSpace("", takenIcons),
                iconManuallySelected = false,
            )
        }

        fun forExistingSpace(space: Space): SpaceFormDraft = SpaceFormDraft(
            editingSpaceId = space.id,
            name = space.name,
            kind = if (space.kind.isStorable) space.kind else SpaceKind.ROOM,
            color = if (space.color.isStorable) space.color else ColorKey.SLATE,
            icon = SpaceIcon.fromStorage(space.icon),
            iconManuallySelected = true,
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

        Text(
            text = stringResource(R.string.form_field_person_role),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            listOf(
                PersonRoleKind.HELPER to R.string.role_helper,
                PersonRoleKind.MEMBER to R.string.role_member,
            ).forEach { (roleOption, labelRes) ->
                FilterChip(
                    selected = draft.roleKind == roleOption,
                    onClick = { onDraftChange(draft.copy(roleKind = roleOption)) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }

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
    takenSpaceIcons: Set<String> = emptySet(),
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
                iconRes = SmoothMovesIcons.forSpaceIcon(draft.icon.storageKey),
                colorKey = draft.color,
            )
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onDraftChange(draft.withUpdatedName(it, takenSpaceIcons)) },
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
            text = stringResource(R.string.form_field_space_icon),
            style = MaterialTheme.typography.titleSmall,
        )
        draft.iconErrorRes?.let { iconErr ->
            SemanticBanner(
                iconRes = SmoothMovesIcons.Error,
                messageRes = iconErr,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            SpaceIcon.entries.forEach { candidate ->
                val isSelected = draft.icon == candidate
                val isTaken = candidate.storageKey in takenSpaceIcons && !isSelected
                Surface(
                    onClick = { onDraftChange(draft.withSelectedIcon(candidate)) },
                    enabled = !isTaken,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        isTaken -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        isTaken -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    border = BorderStroke(
                        width = if (isSelected) SmoothMovesSpacing.swatchDarkRingWidth else SmoothMovesSpacing.borderWidth,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Box(
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(SmoothMovesIcons.forSpaceIcon(candidate.storageKey)),
                            contentDescription = stringResource(spaceIconLabelRes(candidate)),
                        )
                    }
                }
            }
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
fun spaceIconLabelRes(icon: SpaceIcon): Int = when (icon) {
    SpaceIcon.KITCHEN -> R.string.space_icon_kitchen
    SpaceIcon.LIVING_ROOM -> R.string.space_icon_living
    SpaceIcon.BEDROOM -> R.string.space_icon_bedroom
    SpaceIcon.BATHROOM -> R.string.space_icon_bathroom
    SpaceIcon.GARAGE -> R.string.space_icon_garage
    SpaceIcon.BASEMENT -> R.string.space_icon_basement
    SpaceIcon.DINING_ROOM -> R.string.space_icon_dining
    SpaceIcon.OFFICE -> R.string.space_icon_office
    SpaceIcon.LAUNDRY -> R.string.space_icon_laundry
    SpaceIcon.CLOSET -> R.string.space_icon_closet
    SpaceIcon.ATTIC -> R.string.space_icon_attic
    SpaceIcon.PATIO -> R.string.space_icon_patio
    SpaceIcon.NURSERY -> R.string.space_icon_nursery
    SpaceIcon.GYM -> R.string.space_icon_gym
    SpaceIcon.STORAGE -> R.string.space_icon_storage
    SpaceIcon.OTHER_ROOM -> R.string.space_icon_other_room
}

@StringRes
fun spaceKindLabelRes(kind: SpaceKind): Int = when (kind) {
    SpaceKind.ROOM -> R.string.space_kind_room
    SpaceKind.STORAGE -> R.string.space_kind_storage
    SpaceKind.UTILITY -> R.string.space_kind_utility
    SpaceKind.OTHER -> R.string.space_kind_other
    SpaceKind.UNKNOWN -> R.string.status_unknown
}
