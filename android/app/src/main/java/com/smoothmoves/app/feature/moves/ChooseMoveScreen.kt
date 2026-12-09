package com.smoothmoves.app.feature.moves

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.data.session.MoveSummaryItem
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SemanticBanner
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun ChooseMoveRoute(
    moves: List<MoveSummaryItem>,
    viewModel: ChooseMoveViewModel,
    modifier: Modifier = Modifier,
    onDevPass: (() -> Unit)? = null,
) {
    LaunchedEffect(moves) {
        viewModel.updateAvailableMoves(moves)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ChooseMoveScreen(
        state = state,
        onOpenMove = viewModel::openExistingMove,
        onCreateNameChange = viewModel::onCreateNameChange,
        onCreateDateChange = viewModel::onCreateDateSelected,
        onRosterNameChange = viewModel::onRosterNameChange,
        onRosterInitialsChange = viewModel::onRosterInitialsChange,
        onAddRosterMember = { viewModel.addRosterDraftMember() },
        onRemoveRosterMember = viewModel::removeRosterDraftMember,
        onSubmitCreate = viewModel::submitCreateMove,
        onJoinCodeChange = viewModel::onJoinCodeChange,
        onSubmitJoin = viewModel::submitJoinMove,
        onClaimRosterMember = viewModel::claimRosterMember,
        onDismissRosterClaim = viewModel::dismissRosterClaimDialog,
        onSignOut = viewModel::signOut,
        onDevPass = onDevPass,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseMoveScreen(
    state: ChooseMoveUiState,
    onOpenMove: (String) -> Unit,
    onCreateNameChange: (String) -> Unit,
    onCreateDateChange: (String?) -> Unit,
    onSubmitCreate: () -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onSubmitJoin: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onRosterNameChange: (String) -> Unit = {},
    onRosterInitialsChange: (String) -> Unit = {},
    onAddRosterMember: () -> Unit = {},
    onRemoveRosterMember: (String) -> Unit = {},
    onClaimRosterMember: (String) -> Unit = {},
    onDismissRosterClaim: () -> Unit = {},
    onDevPass: (() -> Unit)? = null,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val extended = SmoothMovesThemeTokens.extendedColors

    CenteredScreenPane(modifier = modifier) {
        if (!state.isOnline) {
            SemanticBanner(
                iconRes = SmoothMovesIcons.CloudOff,
                messageRes = R.string.moves_offline_banner,
                containerColor = extended.warningContainer,
                contentColor = extended.onWarningContainer,
            )
        }

        state.bannerErrorRes?.let { errorRes ->
            SemanticBanner(
                iconRes = SmoothMovesIcons.Error,
                messageRes = errorRes,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        if (state.moves.isNotEmpty()) {
            ExistingMovesCard(
                moves = state.moves,
                enabled = !state.isSubmitting,
                onOpenMove = onOpenMove,
            )
        }

        CreateMoveCard(
            state = state,
            onCreateNameChange = onCreateNameChange,
            onOpenDatePicker = { showDatePicker = true },
            onClearDate = { onCreateDateChange(null) },
            onRosterNameChange = onRosterNameChange,
            onRosterInitialsChange = onRosterInitialsChange,
            onAddRosterMember = onAddRosterMember,
            onRemoveRosterMember = onRemoveRosterMember,
            onSubmitCreate = onSubmitCreate,
        )

        JoinMoveCard(
            state = state,
            onJoinCodeChange = onJoinCodeChange,
            onSubmitJoin = onSubmitJoin,
        )

        if (onDevPass != null) {
            OutlinedButton(
                onClick = onDevPass,
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    text = stringResource(R.string.action_dev_pass),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            enabled = !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(text = stringResource(R.string.moves_sign_out))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val localDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            onCreateDateChange(localDate)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    state.pendingRosterClaim?.let { claim ->
        AlertDialog(
            onDismissRequest = onDismissRosterClaim,
            title = { Text(text = stringResource(R.string.moves_claim_roster_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.moves_claim_roster_body, claim.moveName),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    claim.options.forEach { option ->
                        val colorKey = if (option.color.isStorable) option.color else ColorKey.BLUE
                        Surface(
                            onClick = { onClaimRosterMember(option.rosterId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = SmoothMovesTargets.tier2)
                                .semantics(mergeDescendants = true) {},
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(SmoothMovesSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PersonColorAvatar(
                                    initials = option.initials,
                                    colorKey = colorKey,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.moves_roster_option_format,
                                        option.name,
                                        option.initials,
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onDismissRosterClaim,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ExistingMovesCard(
    moves: List<MoveSummaryItem>,
    enabled: Boolean,
    onOpenMove: (String) -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_your_moves_heading),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        moves.forEach { item ->
            val roleLabel = stringResource(
                when (item.role) {
                    MoveRole.OWNER -> R.string.role_owner
                    MoveRole.HELPER -> R.string.role_helper
                    MoveRole.MEMBER, MoveRole.UNKNOWN -> R.string.role_member
                },
            )
            val subtitle = if (!item.moveDate.isNullOrBlank()) {
                stringResource(R.string.moves_role_and_date_format, roleLabel, item.moveDate)
            } else {
                stringResource(R.string.moves_role_no_date_format, roleLabel)
            }
            val displayName = item.name?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.moves_unnamed_fallback)

            Surface(
                onClick = { onOpenMove(item.moveId) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2)
                    .semantics(mergeDescendants = true) {},
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier.padding(SmoothMovesSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateMoveCard(
    state: ChooseMoveUiState,
    onCreateNameChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onClearDate: () -> Unit,
    onRosterNameChange: (String) -> Unit,
    onRosterInitialsChange: (String) -> Unit,
    onAddRosterMember: () -> Unit,
    onRemoveRosterMember: (String) -> Unit,
    onSubmitCreate: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_create_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = state.createName,
            onValueChange = onCreateNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.moves_field_move_name)) },
            singleLine = true,
            isError = state.createNameErrorRes != null,
            supportingText = state.createNameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onOpenDatePicker,
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                val label = if (state.createMoveDate != null) {
                    stringResource(R.string.moves_selected_date_format, state.createMoveDate)
                } else {
                    stringResource(R.string.moves_pick_date_optional)
                }
                Text(text = label)
            }
            if (state.createMoveDate != null) {
                TextButton(
                    onClick = onClearDate,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Text(text = stringResource(R.string.moves_clear_date))
                }
            }
        }

        Text(
            text = stringResource(R.string.moves_roster_heading),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.moves_roster_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.rosterErrorRes?.let { errRes ->
            SemanticBanner(
                iconRes = SmoothMovesIcons.Error,
                messageRes = errRes,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        state.rosterDraftItems.forEach { slot ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.floor),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonColorAvatar(initials = slot.initials, colorKey = slot.color)
                    Text(
                        text = stringResource(R.string.moves_roster_option_format, slot.name, slot.initials),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                IconButton(
                    onClick = { onRemoveRosterMember(slot.id) },
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Icon(
                        painter = painterResource(SmoothMovesIcons.Delete),
                        contentDescription = stringResource(R.string.action_remove_roster_slot, slot.name),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = state.rosterNameInput,
                onValueChange = onRosterNameChange,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.moves_roster_member_name)) },
                singleLine = true,
            )
            OutlinedTextField(
                value = state.rosterInitialsInput,
                onValueChange = onRosterInitialsChange,
                modifier = Modifier
                    .weight(0.55f)
                    .heightIn(min = SmoothMovesTargets.tier2),
                label = { Text(text = stringResource(R.string.moves_roster_member_initials)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
        }
        OutlinedButton(
            onClick = onAddRosterMember,
            enabled = !state.isSubmitting && state.rosterNameInput.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
        ) {
            Text(text = stringResource(R.string.moves_roster_add_slot))
        }

        Button(
            onClick = onSubmitCreate,
            enabled = state.isOnline && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.moves_submit_create),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun JoinMoveCard(
    state: ChooseMoveUiState,
    onJoinCodeChange: (String) -> Unit,
    onSubmitJoin: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.moves_join_heading),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = state.joinCodeInput,
            onValueChange = onJoinCodeChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.moves_field_join_code)) },
            singleLine = true,
            isError = state.joinCodeErrorRes != null,
            supportingText = {
                val err = state.joinCodeErrorRes
                if (err != null) {
                    Text(text = stringResource(err))
                } else {
                    Text(text = stringResource(R.string.moves_join_code_helper))
                }
            },
        )
        Button(
            onClick = onSubmitJoin,
            enabled = state.isOnline && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier1),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.moves_submit_join),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
